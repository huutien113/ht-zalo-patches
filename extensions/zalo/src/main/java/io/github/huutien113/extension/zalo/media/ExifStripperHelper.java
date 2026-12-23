package io.github.huutien113.extension.zalo.media;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class ExifStripperHelper
{
    private static final String[] TAGS_TO_REMOVE = new String[]
    {
        "Make",
        "Model",
        "Software",
        "Artist",
        "Copyright",
        "UserComment",
        "ImageDescription",
        "BodySerialNumber",
        "LensMake",
        "LensModel",
        "LensSerialNumber",
        "CameraOwnerName",
        "ImageUniqueID",
        "DateTime",
        "DateTimeOriginal",
        "DateTimeDigitized",
        "SubSecTime",
        "SubSecTimeOriginal",
        "SubSecTimeDigitized",
        "GPSVersionID",
        "GPSLatitudeRef",
        "GPSLatitude",
        "GPSLongitudeRef",
        "GPSLongitude",
        "GPSAltitudeRef",
        "GPSAltitude",
        "GPSTimeStamp",
        "GPSSatellites",
        "GPSStatus",
        "GPSMeasureMode",
        "GPSDOP",
        "GPSSpeedRef",
        "GPSSpeed",
        "GPSTrackRef",
        "GPSTrack",
        "GPSImgDirectionRef",
        "GPSImgDirection",
        "GPSMapDatum",
        "GPSDestLatitudeRef",
        "GPSDestLatitude",
        "GPSDestLongitudeRef",
        "GPSDestLongitude",
        "GPSDestBearingRef",
        "GPSDestBearing",
        "GPSDestDistanceRef",
        "GPSDestDistance",
        "GPSProcessingMethod",
        "GPSAreaInformation",
        "GPSDateStamp",
        "GPSDifferential"
    };

    private static final byte[] XMP_HEADER = "http://ns.adobe.com/xap/1.0/\u0000".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] XMP_EXT_HEADER = "http://ns.adobe.com/xmp/extension/\u0000".getBytes(StandardCharsets.US_ASCII);

    private ExifStripperHelper()
    {
    }

    public static void stripExifInterface(Object exifInterface)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_STRIP_EXIF_LOSSLESS, false) == false)
        {
            return;
        }
        if (exifInterface == null)
        {
            return;
        }
        try
        {
            Class<?> cls = exifInterface.getClass();
            Method getAttr = cls.getMethod("c", String.class);
            Method setAttr = cls.getMethod("J", String.class, String.class);
            Method saveAttr = cls.getMethod("F");
            boolean changed = false;
            for (int i = 0; i < TAGS_TO_REMOVE.length; i = i + 1)
            {
                String tag = TAGS_TO_REMOVE[i];
                Object val = getAttr.invoke(exifInterface, tag);
                if (val != null)
                {
                    setAttr.invoke(exifInterface, tag, null);
                    changed = true;
                }
            }
            if (changed == true)
            {
                saveAttr.invoke(exifInterface);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void stripUploadItemFile(Object uploadItem)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_STRIP_EXIF_LOSSLESS, false) == false)
        {
            return;
        }
        if (uploadItem == null)
        {
            return;
        }
        try
        {
            Field pathField = uploadItem.getClass().getField("g");
            Object val = pathField.get(uploadItem);
            if ((val instanceof String) == false)
            {
                return;
            }
            String path = (String) val;
            if (path.isEmpty() == true)
            {
                return;
            }
            stripJpegMetadataLossless(path);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void stripJpegMetadataLossless(String path)
    {
        File file = new File(path);
        if (file.exists() == false || file.isFile() == false)
        {
            return;
        }
        long len = file.length();
        if (len < 4L || len > 50L * 1024L * 1024L)
        {
            return;
        }
        byte[] data = readFileBytes(file);
        if (data == null || data.length < 4)
        {
            return;
        }
        if ((data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8)
        {
            return;
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
        out.write(0xFF);
        out.write(0xD8);
        boolean modified = false;
        int pos = 2;

        while (pos + 1 < data.length)
        {
            int ff = data[pos] & 0xFF;
            if (ff != 0xFF)
            {
                out.write(data, pos, data.length - pos);
                break;
            }
            while (pos < data.length && (data[pos] & 0xFF) == 0xFF)
            {
                pos = pos + 1;
            }
            if (pos >= data.length)
            {
                break;
            }
            int marker = data[pos] & 0xFF;
            pos = pos + 1;

            if (marker == 0xD9)
            {
                out.write(0xFF);
                out.write(0xD9);
                if (pos < data.length)
                {
                    modified = true;
                }
                break;
            }

            if (marker == 0xDA)
            {
                out.write(0xFF);
                out.write(0xDA);
                int eoiPos = findJpegEoiFromBack(data, pos);
                if (eoiPos > pos && eoiPos + 2 < data.length)
                {
                    out.write(data, pos, (eoiPos + 2) - pos);
                    modified = true;
                }
                else
                {
                    out.write(data, pos, data.length - pos);
                }
                break;
            }

            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7))
            {
                out.write(0xFF);
                out.write(marker);
                continue;
            }

            if (pos + 1 >= data.length)
            {
                return;
            }
            int segLen = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
            if (segLen < 2 || pos + segLen > data.length)
            {
                return;
            }
            int payloadStart = pos + 2;
            int payloadLen = segLen - 2;

            boolean dropSegment = false;
            if (marker == 0xED)
            {
                dropSegment = true;
            }
            else if (marker == 0xE1)
            {
                if (startsWithBytes(data, payloadStart, payloadLen, XMP_HEADER) == true
                    || startsWithBytes(data, payloadStart, payloadLen, XMP_EXT_HEADER) == true)
                {
                    dropSegment = true;
                }
            }

            if (dropSegment == true)
            {
                modified = true;
            }
            else
            {
                out.write(0xFF);
                out.write(marker);
                out.write(data, pos, segLen);
            }
            pos = pos + segLen;
        }

        if (modified == true)
        {
            writeFileBytes(file, out.toByteArray());
        }
    }

    private static int findJpegEoiFromBack(byte[] data, int minPos)
    {
        for (int i = data.length - 2; i >= minPos; i = i - 1)
        {
            if ((data[i] & 0xFF) == 0xFF && (data[i + 1] & 0xFF) == 0xD9)
            {
                return i;
            }
        }
        return -1;
    }

    private static boolean startsWithBytes(byte[] data, int offset, int length, byte[] prefix)
    {
        if (length < prefix.length)
        {
            return false;
        }
        for (int i = 0; i < prefix.length; i = i + 1)
        {
            if (data[offset + i] != prefix[i])
            {
                return false;
            }
        }
        return true;
    }

    private static byte[] readFileBytes(File file)
    {
        FileInputStream fis = null;
        try
        {
            int size = (int) file.length();
            byte[] buffer = new byte[size];
            fis = new FileInputStream(file);
            int total = 0;
            while (total < size)
            {
                int read = fis.read(buffer, total, size - total);
                if (read < 0)
                {
                    break;
                }
                total = total + read;
            }
            if (total != size)
            {
                return null;
            }
            return buffer;
        }
        catch (Throwable ignored)
        {
            return null;
        }
        finally
        {
            if (fis != null)
            {
                try
                {
                    fis.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static void writeFileBytes(File file, byte[] data)
    {
        FileOutputStream fos = null;
        try
        {
            fos = new FileOutputStream(file, false);
            fos.write(data);
            fos.flush();
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (fos != null)
            {
                try
                {
                    fos.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }
}
