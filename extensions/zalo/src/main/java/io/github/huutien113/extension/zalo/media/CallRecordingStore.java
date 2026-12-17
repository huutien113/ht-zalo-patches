package io.github.huutien113.extension.zalo.media;

import android.content.Context;

import java.io.File;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.huutien113.extension.zalo.ZaloStrings;

public final class CallRecordingStore
{
    private static final String FOLDER = "HTZaloPatches/CallRecordings";
    private static final String EXTENSION = ".wav";
    private static final Pattern NEW_NAME_PATTERN = Pattern.compile("^Zalo_(.+)_(\\d{6})_(\\d{6})\\.wav$", Pattern.CASE_INSENSITIVE);
    private static final Pattern OLD_NAME_PATTERN = Pattern.compile("^zalo-call-(\\d+)-(incoming|outgoing|unknown)-([0-9a-fA-F]+)\\.wav$");

    private CallRecordingStore()
    {
    }

    public static File directory(Context context)
    {
        File root = context.getFilesDir();
        File directory = new File(root, FOLDER);
        if (directory.exists() == false)
        {
            directory.mkdirs();
        }
        return directory;
    }

    public static String formatDate(long timestamp)
    {
        SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd_HHmmss", Locale.US);
        Date date = new Date(timestamp);
        return sdf.format(date);
    }

    public static String safeName(String value)
    {
        if (value == null || value.isEmpty() == true)
        {
            return "Unknown";
        }
        String clean = value.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").trim();
        if (clean.isEmpty() == true)
        {
            return "Unknown";
        }
        return clean;
    }

    public static File newRecordingFile(Context context, String partnerName, long timestamp)
    {
        String safePartner = safeName(partnerName);
        String dateStr = formatDate(timestamp);
        String name = "Zalo_" + safePartner + "_" + dateStr + EXTENSION;
        File dir = directory(context);
        return new File(dir, name);
    }

    private static void scanDirectory(File dir, List<File> list)
    {
        if (dir == null || dir.exists() == false)
        {
            return;
        }
        File[] allFiles = dir.listFiles();
        if (allFiles == null || allFiles.length == 0)
        {
            return;
        }
        for (int i = 0; i < allFiles.length; i = i + 1)
        {
            File file = allFiles[i];
            if (file != null && file.isFile() == true)
            {
                String name = file.getName().toLowerCase(Locale.US);
                if (name.endsWith(EXTENSION) == true)
                {
                    list.add(file);
                }
            }
        }
    }

    public static List<File> list(Context context)
    {
        List<File> result = new ArrayList<File>();
        File internalDir = directory(context);
        scanDirectory(internalDir, result);

        File extRoot = context.getExternalFilesDir(null);
        if (extRoot != null)
        {
            File extDir = new File(extRoot, FOLDER);
            scanDirectory(extDir, result);
        }

        if (result.isEmpty() == true)
        {
            return Collections.emptyList();
        }

        for (int i = 0; i < result.size() - 1; i = i + 1)
        {
            for (int j = i + 1; j < result.size(); j = j + 1)
            {
                File f1 = result.get(i);
                File f2 = result.get(j);
                if (f1.lastModified() < f2.lastModified())
                {
                    result.set(i, f2);
                    result.set(j, f1);
                }
            }
        }
        return result;
    }

    public static String partnerOf(File file)
    {
        if (file == null)
        {
            return "";
        }
        Matcher matcher = NEW_NAME_PATTERN.matcher(file.getName());
        if (matcher.matches() == true)
        {
            String partner = matcher.group(1);
            if (partner != null)
            {
                return partner.trim();
            }
        }
        return "";
    }

    public static String displayTime(File file)
    {
        long time = timestampOf(file);
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);
        Date date = new Date(time);
        return sdf.format(date);
    }

    public static String displayDirection(File file)
    {
        String direction = directionOf(file);
        boolean english = ZaloStrings.isEnglish(null);
        if ("incoming".equals(direction) == true)
        {
            if (english == true)
            {
                return "Incoming";
            }
            return "Gọi đến";
        }
        if ("outgoing".equals(direction) == true)
        {
            if (english == true)
            {
                return "Outgoing";
            }
            return "Gọi đi";
        }
        if (english == true)
        {
            return "Call";
        }
        return "Cuộc gọi";
    }

    public static String displayTitle(File file)
    {
        String partner = partnerOf(file);
        if (partner.isEmpty() == false && "unknown".equalsIgnoreCase(partner) == false)
        {
            return partner;
        }
        return displayTime(file);
    }

    public static String displayDetails(File file)
    {
        String duration = formatDuration(file);
        String size = formatSize(file.length());
        if (duration.isEmpty() == true)
        {
            return size;
        }
        return duration + " · " + size;
    }

    public static String displayMeta(File file)
    {
        String time = displayTime(file);
        String duration = formatDuration(file);
        String size = formatSize(file.length());
        if (duration.isEmpty() == true)
        {
            return time + " · " + size;
        }
        return time + " · " + duration + " · " + size;
    }

    private static String directionOf(File file)
    {
        Matcher matcher = OLD_NAME_PATTERN.matcher(file.getName());
        if (matcher.matches() == true)
        {
            return matcher.group(2);
        }
        return "unknown";
    }

    private static long timestampOf(File file)
    {
        if (file == null)
        {
            return 0L;
        }
        String fileName = file.getName();
        Matcher newMatcher = NEW_NAME_PATTERN.matcher(fileName);
        if (newMatcher.matches() == true)
        {
            String datePart = newMatcher.group(2);
            String timePart = newMatcher.group(3);
            try
            {
                SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd_HHmmss", Locale.US);
                Date parsed = sdf.parse(datePart + "_" + timePart);
                if (parsed != null)
                {
                    return parsed.getTime();
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        Matcher oldMatcher = OLD_NAME_PATTERN.matcher(fileName);
        if (oldMatcher.matches() == true)
        {
            try
            {
                return Long.parseLong(oldMatcher.group(1));
            }
            catch (NumberFormatException ignored)
            {
            }
        }
        return file.lastModified();
    }

    public static String formatSize(long bytes)
    {
        if (bytes < 1024L)
        {
            return bytes + " B";
        }
        double kilobytes = bytes / 1024.0d;
        if (kilobytes < 1024.0d)
        {
            return String.format(Locale.US, "%.0f KB", Double.valueOf(kilobytes));
        }
        double megabytes = kilobytes / 1024.0d;
        return String.format(Locale.US, "%.1f MB", Double.valueOf(megabytes));
    }

    public static String formatDuration(File file)
    {
        RandomAccessFile raf = null;
        try
        {
            raf = new RandomAccessFile(file, "r");
            if (raf.length() < 44L)
            {
                return "";
            }
            byte[] header = new byte[44];
            raf.readFully(header);
            if (header[0] != 82 || header[1] != 73 || header[2] != 70 || header[3] != 70 || header[8] != 87 || header[9] != 65 || header[10] != 86 || header[11] != 69)
            {
                return "";
            }
            int byteRate = littleEndianInt(header, 28);
            int dataSize = littleEndianInt(header, 40);
            if (byteRate <= 0 || dataSize <= 0)
            {
                return "";
            }
            long totalMilliseconds = (((long) dataSize) * 1000L) / ((long) byteRate);
            long seconds = totalMilliseconds / 1000L;
            long minutes = seconds / 60L;
            long remainder = seconds % 60L;
            return String.format(Locale.US, "%d:%02d", Long.valueOf(minutes), Long.valueOf(remainder));
        }
        catch (Throwable ignored)
        {
            return "";
        }
        finally
        {
            if (raf != null)
            {
                try
                {
                    raf.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static int littleEndianInt(byte[] bytes, int offset)
    {
        int b0 = bytes[offset] & 255;
        int b1 = (bytes[offset + 1] & 255) << 8;
        int b2 = (bytes[offset + 2] & 255) << 16;
        int b3 = (bytes[offset + 3] & 255) << 24;
        return b0 | b1 | b2 | b3;
    }
}
