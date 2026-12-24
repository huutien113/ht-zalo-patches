package io.github.huutien113.extension.zalo.chat;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class VideoToGifConverter
{
    private static final String LOG_TAG = "HTZaloVideoSticker";
    private static final int MAX_FILE_BYTES = 15000000;
    private static final int MAX_DURATION_MS = 10000;
    private static final int MAX_SOURCE_HEIGHT = 720;
    private static final int MAX_FRAMES = 150;
    private static final int TRANSPARENT_INDEX = 255;
    private static final int LZW_MAX_CODE = 4096;
    private static final int LZW_HASH_SIZE = 5003;

    public interface ProgressCallback
    {
        void onProgress(int current, int total, String message);
    }

    private VideoToGifConverter()
    {
    }

    public static long getVideoDurationMs(Context context, String sourcePathOrUri)
    {
        if (context == null || sourcePathOrUri == null || sourcePathOrUri.trim().isEmpty() == true)
        {
            return 0L;
        }
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try
        {
            setRetrieverDataSource(retriever, context, sourcePathOrUri);
            String durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (durStr != null && durStr.isEmpty() == false)
            {
                long parsed = Long.parseLong(durStr);
                if (parsed > 0L)
                {
                    return parsed;
                }
            }
            return 0L;
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "Failed to read video duration", t);
            return 0L;
        }
        finally
        {
            try
            {
                retriever.release();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public static List<Bitmap> extractPreviewThumbnails(Context context, String sourcePathOrUri, int count, int thumbHeightPx)
    {
        List<Bitmap> result = new ArrayList<Bitmap>();
        if (context == null || sourcePathOrUri == null || sourcePathOrUri.trim().isEmpty() == true)
        {
            return result;
        }
        if (count <= 0 || thumbHeightPx <= 0)
        {
            return result;
        }
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try
        {
            setRetrieverDataSource(retriever, context, sourcePathOrUri);
            long durationMs = 1000L;
            String durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (durStr != null && durStr.isEmpty() == false)
            {
                try
                {
                    long parsed = Long.parseLong(durStr);
                    if (parsed > 0L)
                    {
                        durationMs = parsed;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            for (int i = 0; i < count; i = i + 1)
            {
                long timeMs = 0L;
                if (count > 1)
                {
                    timeMs = (durationMs * (long) i) / (long) (count - 1);
                }
                if (timeMs >= durationMs && durationMs > 50L)
                {
                    timeMs = durationMs - 50L;
                }
                long timeUs = timeMs * 1000L;
                Bitmap raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (raw == null)
                {
                    continue;
                }
                int srcW = raw.getWidth();
                int srcH = raw.getHeight();
                if (srcW <= 0 || srcH <= 0)
                {
                    raw.recycle();
                    continue;
                }
                int targetH = thumbHeightPx;
                int targetW = Math.max(1, (srcW * targetH) / srcH);
                Bitmap scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true);
                if (scaled != raw)
                {
                    raw.recycle();
                }
                result.add(scaled);
            }
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "Failed to extract preview thumbnails", t);
        }
        finally
        {
            try
            {
                retriever.release();
            }
            catch (Throwable ignored)
            {
            }
        }
        return result;
    }

    public static String convertVideoToGif(Context context, String sourcePathOrUri)
    {
        return convertVideoToGif(context, sourcePathOrUri, 0L, -1L, false, null);
    }

    public static String convertVideoToGif(Context context, String sourcePathOrUri, ProgressCallback callback)
    {
        return convertVideoToGif(context, sourcePathOrUri, 0L, -1L, false, callback);
    }

    public static String convertVideoToGif(
        Context context,
        String sourcePathOrUri,
        long startMs,
        long endMs,
        boolean useTransparency,
        ProgressCallback callback
    )
    {
        return convertVideoToGif(context, sourcePathOrUri, startMs, endMs, useTransparency, callback, null);
    }

    public static String convertVideoToGif(
        Context context,
        String sourcePathOrUri,
        long startMs,
        long endMs,
        boolean useTransparency,
        ProgressCallback callback,
        AtomicBoolean cancelled
    )
    {
        if (context == null || sourcePathOrUri == null || sourcePathOrUri.trim().isEmpty() == true)
        {
            return null;
        }
        int[] maxSizes = new int[] { 480, 360, 280 };
        int[] fpsList = new int[] { 15, 12, 10 };

        for (int attempt = 0; attempt < maxSizes.length; attempt = attempt + 1)
        {
            if (isCancelled(cancelled) == true)
            {
                return null;
            }
            File outFile = buildGifAttempt(
                context,
                sourcePathOrUri,
                startMs,
                endMs,
                useTransparency,
                maxSizes[attempt],
                fpsList[attempt],
                callback,
                cancelled
            );
            if (isCancelled(cancelled) == true)
            {
                if (outFile != null && outFile.exists() == true)
                {
                    outFile.delete();
                }
                return null;
            }
            if (outFile != null && outFile.exists() == true)
            {
                if (outFile.length() > 0L && outFile.length() <= (long) MAX_FILE_BYTES)
                {
                    notifyProgress(callback, 100, 100, "Đang hoàn tất GIF...");
                    Log.i(LOG_TAG, "GIF created: " + outFile.length() + " bytes");
                    return outFile.getAbsolutePath();
                }
                outFile.delete();
            }
        }
        return null;
    }

    private static boolean isCancelled(AtomicBoolean cancelled)
    {
        if (cancelled != null && cancelled.get() == true)
        {
            return true;
        }
        return false;
    }

    private static void setRetrieverDataSource(MediaMetadataRetriever retriever, Context context, String source)
    {
        String resolvedSource = unwrapZaloMediaUri(source);
        if (resolvedSource.startsWith("content://") == true || resolvedSource.startsWith("file://") == true)
        {
            retriever.setDataSource(context, Uri.parse(resolvedSource));
        }
        else
        {
            retriever.setDataSource(resolvedSource);
        }
    }

    private static void notifyProgress(ProgressCallback callback, int current, int total, String message)
    {
        if (callback == null)
        {
            return;
        }
        callback.onProgress(current, total, message);
    }

    private static File buildGifAttempt(
        Context context,
        String source,
        long startMs,
        long endMs,
        boolean useTransparency,
        int maxSide,
        int fps,
        ProgressCallback callback,
        AtomicBoolean cancelled
    )
    {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        List<Bitmap> frames = new ArrayList<Bitmap>();
        try
        {
            setRetrieverDataSource(retriever, context, source);
            String durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long videoDurationMs = 2000L;
            if (durStr != null)
            {
                try
                {
                    long parsed = Long.parseLong(durStr);
                    if (parsed > 0L)
                    {
                        videoDurationMs = parsed;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }

            long clipStartMs = startMs;
            if (clipStartMs < 0L)
            {
                clipStartMs = 0L;
            }
            if (clipStartMs >= videoDurationMs)
            {
                clipStartMs = 0L;
            }

            long clipEndMs = endMs;
            if (clipEndMs <= 0L || clipEndMs > videoDurationMs)
            {
                clipEndMs = videoDurationMs;
            }
            if (clipEndMs <= clipStartMs)
            {
                clipEndMs = clipStartMs + (long) MAX_DURATION_MS;
                if (clipEndMs > videoDurationMs)
                {
                    clipEndMs = videoDurationMs;
                }
            }

            long clipDurationMs = clipEndMs - clipStartMs;
            if (clipDurationMs > (long) MAX_DURATION_MS)
            {
                clipDurationMs = (long) MAX_DURATION_MS;
            }
            if (clipDurationMs < 1L)
            {
                clipDurationMs = 1L;
            }

            long stepMs = 1000L / (long) fps;
            if (stepMs < 50L)
            {
                stepMs = 50L;
            }
            int totalFrames = (int) ((clipDurationMs + stepMs - 1L) / stepMs);
            if (totalFrames > MAX_FRAMES)
            {
                totalFrames = MAX_FRAMES;
            }
            if (totalFrames < 1)
            {
                totalFrames = 1;
            }

            notifyProgress(callback, 0, 100, "Đang trích xuất khung hình...");

            int width = 0;
            int height = 0;
            for (int i = 0; i < totalFrames; i = i + 1)
            {
                if (isCancelled(cancelled) == true)
                {
                    return null;
                }
                long frameTimeMs = clipStartMs + ((long) i * stepMs);
                long timeUs = frameTimeMs * 1000L;
                Bitmap raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST);
                if (raw == null)
                {
                    raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                }
                int extractPercent = ((i + 1) * 50) / totalFrames;
                notifyProgress(callback, extractPercent, 100, "Đang trích xuất khung hình...");
                if (raw == null)
                {
                    continue;
                }
                Bitmap scaled = scaleDownBitmap(raw, maxSide);
                if (scaled != raw)
                {
                    raw.recycle();
                }
                if (width == 0 || height == 0)
                {
                    width = scaled.getWidth();
                    height = scaled.getHeight();
                }
                if (scaled.getWidth() != width || scaled.getHeight() != height)
                {
                    Bitmap resized = Bitmap.createScaledBitmap(scaled, width, height, true);
                    scaled.recycle();
                    scaled = resized;
                }
                frames.add(scaled);
            }

            if (frames.isEmpty() == true)
            {
                return null;
            }
            File cacheDir = context.getCacheDir();
            if (cacheDir == null)
            {
                return null;
            }
            File outFile = new File(cacheDir, "ht_video_sticker_" + System.currentTimeMillis() + ".gif");
            int delayCs = (int) Math.round((double) stepMs / 10.0);
            if (delayCs < 2)
            {
                delayCs = 2;
            }
            if (isCancelled(cancelled) == true)
            {
                return null;
            }
            writeAnimatedGif(outFile, width, height, frames, delayCs, useTransparency, callback, cancelled);
            if (isCancelled(cancelled) == true)
            {
                if (outFile.exists() == true)
                {
                    outFile.delete();
                }
                return null;
            }
            return outFile;
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "GIF conversion failed", t);
            return null;
        }
        finally
        {
            for (int i = 0; i < frames.size(); i = i + 1)
            {
                Bitmap b = frames.get(i);
                if (b != null && b.isRecycled() == false)
                {
                    b.recycle();
                }
            }
            try
            {
                retriever.release();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public static String unwrapZaloMediaUri(String raw)
    {
        if (raw == null)
        {
            return "";
        }
        String trimmed = raw.trim();
        int dataIdx = trimmed.indexOf("data=");
        if (trimmed.startsWith("content://") == true && dataIdx > 0)
        {
            int start = dataIdx + 5;
            int end = trimmed.indexOf('&', start);
            String encoded;
            if (end > start)
            {
                encoded = trimmed.substring(start, end);
            }
            else
            {
                encoded = trimmed.substring(start);
            }
            try
            {
                String decoded = URLDecoder.decode(encoded, "UTF-8");
                if (decoded != null && decoded.isEmpty() == false)
                {
                    return decoded;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return trimmed;
    }

    private static Bitmap scaleDownBitmap(Bitmap src, int maxSide)
    {
        int w = src.getWidth();
        int h = src.getHeight();
        if (h > MAX_SOURCE_HEIGHT)
        {
            int cappedH = MAX_SOURCE_HEIGHT;
            int cappedW = Math.max(1, (w * cappedH) / h);
            w = cappedW;
            h = cappedH;
        }
        if (w > maxSide || h > maxSide)
        {
            int newW;
            int newH;
            if (w >= h)
            {
                newW = maxSide;
                newH = Math.max(1, (h * maxSide) / w);
            }
            else
            {
                newH = maxSide;
                newW = Math.max(1, (w * maxSide) / h);
            }
            w = newW;
            h = newH;
        }
        if (w == src.getWidth() && h == src.getHeight())
        {
            return src;
        }
        return Bitmap.createScaledBitmap(src, w, h, true);
    }

    private static void buildPalette(int[] palR, int[] palG, int[] palB)
    {
        int idx = 0;
        for (int rIdx = 0; rIdx < 6; rIdx = rIdx + 1)
        {
            int r = (rIdx * 255) / 5;
            for (int gIdx = 0; gIdx < 8; gIdx = gIdx + 1)
            {
                int g = (gIdx * 255) / 7;
                for (int bIdx = 0; bIdx < 5; bIdx = bIdx + 1)
                {
                    int b = (bIdx * 255) / 4;
                    palR[idx] = r;
                    palG[idx] = g;
                    palB[idx] = b;
                    idx = idx + 1;
                }
            }
        }
        for (int gSlot = 0; gSlot < 16; gSlot = gSlot + 1)
        {
            int gray = (gSlot * 255) / 15;
            palR[idx] = gray;
            palG[idx] = gray;
            palB[idx] = gray;
            idx = idx + 1;
        }
    }

    private static int findNearestPaletteIndex(
        int r,
        int g,
        int b,
        int[] palR,
        int[] palG,
        int[] palB,
        boolean useTransparency
    )
    {
        int rIdx = (r * 5 + 127) / 255;
        int gIdx = (g * 7 + 127) / 255;
        int bIdx = (b * 4 + 127) / 255;
        int cubeIdx = (rIdx * 40) + (gIdx * 5) + bIdx;

        int drCube = r - palR[cubeIdx];
        int dgCube = g - palG[cubeIdx];
        int dbCube = b - palB[cubeIdx];
        int distCube = (drCube * drCube) + (dgCube * dgCube) + (dbCube * dbCube);

        int grayVal = (r * 30 + g * 59 + b * 11) / 100;
        int graySlot = (grayVal * 15 + 127) / 255;
        int grayIdx = 240 + graySlot;
        if (useTransparency == true && grayIdx == TRANSPARENT_INDEX)
        {
            grayIdx = TRANSPARENT_INDEX - 1;
        }

        int drGray = r - palR[grayIdx];
        int dgGray = g - palG[grayIdx];
        int dbGray = b - palB[grayIdx];
        int distGray = (drGray * drGray) + (dgGray * dgGray) + (dbGray * dbGray);

        if (distGray < distCube)
        {
            return grayIdx;
        }
        return cubeIdx;
    }

    private static int clampByte(int value)
    {
        if (value < 0)
        {
            return 0;
        }
        if (value > 255)
        {
            return 255;
        }
        return value;
    }

    private static void quantizeWithFloydSteinberg(
        int[] pixels,
        int width,
        int height,
        int[] rBuf,
        int[] gBuf,
        int[] bBuf,
        int[] palR,
        int[] palG,
        int[] palB,
        byte[] indexed,
        boolean useTransparency
    )
    {
        int total = width * height;
        for (int i = 0; i < total; i = i + 1)
        {
            int color = pixels[i];
            rBuf[i] = Color.red(color);
            gBuf[i] = Color.green(color);
            bBuf[i] = Color.blue(color);
        }

        for (int y = 0; y < height; y = y + 1)
        {
            int rowStart = y * width;
            for (int x = 0; x < width; x = x + 1)
            {
                int pos = rowStart + x;
                if (useTransparency == true && Color.alpha(pixels[pos]) < 128)
                {
                    indexed[pos] = (byte) TRANSPARENT_INDEX;
                    continue;
                }
                int oldR = clampByte(rBuf[pos]);
                int oldG = clampByte(gBuf[pos]);
                int oldB = clampByte(bBuf[pos]);

                int palIdx = findNearestPaletteIndex(oldR, oldG, oldB, palR, palG, palB, useTransparency);
                indexed[pos] = (byte) palIdx;

                int errR = oldR - palR[palIdx];
                int errG = oldG - palG[palIdx];
                int errB = oldB - palB[palIdx];

                if (x + 1 < width)
                {
                    int right = pos + 1;
                    rBuf[right] = rBuf[right] + ((errR * 7) / 16);
                    gBuf[right] = gBuf[right] + ((errG * 7) / 16);
                    bBuf[right] = bBuf[right] + ((errB * 7) / 16);
                }
                if (y + 1 < height)
                {
                    int nextRow = rowStart + width;
                    if (x - 1 >= 0)
                    {
                        int bottomLeft = nextRow + x - 1;
                        rBuf[bottomLeft] = rBuf[bottomLeft] + ((errR * 3) / 16);
                        gBuf[bottomLeft] = gBuf[bottomLeft] + ((errG * 3) / 16);
                        bBuf[bottomLeft] = bBuf[bottomLeft] + ((errB * 3) / 16);
                    }
                    int bottom = nextRow + x;
                    rBuf[bottom] = rBuf[bottom] + ((errR * 5) / 16);
                    gBuf[bottom] = gBuf[bottom] + ((errG * 5) / 16);
                    bBuf[bottom] = bBuf[bottom] + ((errB * 5) / 16);
                    if (x + 1 < width)
                    {
                        int bottomRight = nextRow + x + 1;
                        rBuf[bottomRight] = rBuf[bottomRight] + (errR / 16);
                        gBuf[bottomRight] = gBuf[bottomRight] + (errG / 16);
                        bBuf[bottomRight] = bBuf[bottomRight] + (errB / 16);
                    }
                }
            }
        }
    }

    private static void writeAnimatedGif(
        File outFile,
        int width,
        int height,
        List<Bitmap> frames,
        int delayCs,
        boolean useTransparency,
        ProgressCallback callback,
        AtomicBoolean cancelled
    ) throws IOException
    {
        FileOutputStream fos = null;
        try
        {
            int[] palR = new int[256];
            int[] palG = new int[256];
            int[] palB = new int[256];
            buildPalette(palR, palG, palB);

            fos = new FileOutputStream(outFile, false);
            fos.write(new byte[] { 'G', 'I', 'F', '8', '9', 'a' });
            writeShortLE(fos, width);
            writeShortLE(fos, height);
            fos.write(0xF7);
            fos.write(0);
            fos.write(0);

            for (int i = 0; i < 256; i = i + 1)
            {
                fos.write(palR[i]);
                fos.write(palG[i]);
                fos.write(palB[i]);
            }

            fos.write(0x21);
            fos.write(0xFF);
            fos.write(11);
            fos.write(new byte[] { 'N', 'E', 'T', 'S', 'C', 'A', 'P', 'E', '2', '.', '0' });
            fos.write(3);
            fos.write(1);
            writeShortLE(fos, 0);
            fos.write(0);

            int totalPixels = width * height;
            int[] pixels = new int[totalPixels];
            int[] rBuf = new int[totalPixels];
            int[] gBuf = new int[totalPixels];
            int[] bBuf = new int[totalPixels];
            byte[] indexed = new byte[totalPixels];
            int[] hashKey = new int[LZW_HASH_SIZE];
            int[] hashVal = new int[LZW_HASH_SIZE];
            int encodeTotal = frames.size();

            notifyProgress(callback, 50, 100, "Đang nén GIF...");

            int gceFlags;
            int transparentColorIndex;
            if (useTransparency == true)
            {
                gceFlags = 0x09;
                transparentColorIndex = TRANSPARENT_INDEX;
            }
            else
            {
                gceFlags = 0x04;
                transparentColorIndex = 0;
            }

            for (int f = 0; f < encodeTotal; f = f + 1)
            {
                if (isCancelled(cancelled) == true)
                {
                    return;
                }
                Bitmap frame = frames.get(f);
                frame.getPixels(pixels, 0, width, 0, 0, width, height);
                quantizeWithFloydSteinberg(
                    pixels,
                    width,
                    height,
                    rBuf,
                    gBuf,
                    bBuf,
                    palR,
                    palG,
                    palB,
                    indexed,
                    useTransparency
                );

                fos.write(0x21);
                fos.write(0xF9);
                fos.write(4);
                fos.write(gceFlags);
                writeShortLE(fos, delayCs);
                fos.write(transparentColorIndex);
                fos.write(0);

                fos.write(0x2C);
                writeShortLE(fos, 0);
                writeShortLE(fos, 0);
                writeShortLE(fos, width);
                writeShortLE(fos, height);
                fos.write(0);

                writeLzwPixels(fos, indexed, 8, hashKey, hashVal);

                int encodePercent = 50 + (((f + 1) * 50) / encodeTotal);
                notifyProgress(callback, encodePercent, 100, "Đang nén GIF...");
            }

            fos.write(0x3B);
            fos.flush();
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

    private static void writeShortLE(OutputStream out, int value) throws IOException
    {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
    }

    private static void resetHashTable(int[] hashKey, int[] hashVal)
    {
        for (int i = 0; i < hashKey.length; i = i + 1)
        {
            hashKey[i] = -1;
            hashVal[i] = -1;
        }
    }

    private static void writeLzwPixels(
        OutputStream out,
        byte[] indexed,
        int minCodeSize,
        int[] hashKey,
        int[] hashVal
    ) throws IOException
    {
        int clearCode = 1 << minCodeSize;
        int endCode = clearCode + 1;
        int codeSize = minCodeSize + 1;
        int maxCode = 1 << codeSize;
        int nextCode = endCode + 1;

        out.write(minCodeSize);
        BitWriter writer = new BitWriter(out);
        resetHashTable(hashKey, hashVal);
        writer.writeBits(clearCode, codeSize);

        if (indexed.length > 0)
        {
            int prefix = indexed[0] & 0xFF;
            for (int i = 1; i < indexed.length; i = i + 1)
            {
                int current = indexed[i] & 0xFF;
                int key = (prefix << 8) | current;
                int slot = (key & 0x7FFFFFFF) % LZW_HASH_SIZE;
                boolean found = false;
                while (hashKey[slot] != -1)
                {
                    if (hashKey[slot] == key)
                    {
                        prefix = hashVal[slot];
                        found = true;
                        break;
                    }
                    slot = slot + 1;
                    if (slot >= LZW_HASH_SIZE)
                    {
                        slot = 0;
                    }
                }
                if (found == false)
                {
                    writer.writeBits(prefix, codeSize);
                    if (nextCode < LZW_MAX_CODE)
                    {
                        if (nextCode == maxCode && codeSize < 12)
                        {
                            codeSize = codeSize + 1;
                            maxCode = 1 << codeSize;
                        }
                        hashKey[slot] = key;
                        hashVal[slot] = nextCode;
                        nextCode = nextCode + 1;
                    }
                    else
                    {
                        writer.writeBits(clearCode, codeSize);
                        codeSize = minCodeSize + 1;
                        maxCode = 1 << codeSize;
                        nextCode = endCode + 1;
                        resetHashTable(hashKey, hashVal);
                    }
                    prefix = current;
                }
            }
            writer.writeBits(prefix, codeSize);
        }

        writer.writeBits(endCode, codeSize);
        writer.flush();
        out.write(0);
    }

    private static final class BitWriter
    {
        private final OutputStream out;
        private final ByteArrayOutputStream block = new ByteArrayOutputStream(256);
        private int bitBuffer = 0;
        private int bitCount = 0;

        BitWriter(OutputStream out)
        {
            this.out = out;
        }

        void writeBits(int value, int numBits) throws IOException
        {
            this.bitBuffer = this.bitBuffer | (value << this.bitCount);
            this.bitCount = this.bitCount + numBits;
            while (this.bitCount >= 8)
            {
                writeBlockByte(this.bitBuffer & 0xFF);
                this.bitBuffer = this.bitBuffer >> 8;
                this.bitCount = this.bitCount - 8;
            }
        }

        void flush() throws IOException
        {
            if (this.bitCount > 0)
            {
                writeBlockByte(this.bitBuffer & 0xFF);
                this.bitBuffer = 0;
                this.bitCount = 0;
            }
            flushBlock();
        }

        private void writeBlockByte(int b) throws IOException
        {
            this.block.write(b);
            if (this.block.size() >= 254)
            {
                flushBlock();
            }
        }

        private void flushBlock() throws IOException
        {
            int size = this.block.size();
            if (size <= 0)
            {
                return;
            }
            this.out.write(size);
            this.out.write(this.block.toByteArray());
            this.block.reset();
        }
    }
}
