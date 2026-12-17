package io.github.huutien113.extension.zalo.media;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;

public final class MediaSaver
{
    private static final String LOG_TAG = "HTZaloPatches";
    private static final String FOLDER = "Zalo";
    private static final String JXL = "image/jxl";
    private static final int MAX_IN_FLIGHT = 3;
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36";

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, new ThreadFactory()
    {
        @Override
        public Thread newThread(Runnable runnable)
        {
            Thread thread = new Thread(runnable, "HTZalo-Download");
            thread.setDaemon(true);
            return thread;
        }
    });
    private static final AtomicInteger IN_FLIGHT = new AtomicInteger();
    private static final ThreadLocal<Boolean> IN_BATCH = new ThreadLocal<Boolean>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private MediaSaver()
    {
    }

    public static String text(boolean english, String en, String vi)
    {
        if (english == true)
        {
            return en;
        }
        return vi;
    }

    public static void toast(Context context, final String text)
    {
        if (context == null || text == null || text.isEmpty() == true)
        {
            return;
        }
        Context app = context.getApplicationContext();
        if (app == null)
        {
            app = context;
        }
        final Context target = app;
        MAIN.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    Toast.makeText(target, text, Toast.LENGTH_SHORT).show();
                }
                catch (Throwable ignored)
                {
                }
            }
        });
    }

    public static void save(Context context, final String url, final String name)
    {
        if (context == null || url == null || url.isEmpty() == true)
        {
            return;
        }
        Context app = context.getApplicationContext();
        if (app == null)
        {
            app = context;
        }
        final Context target = app;
        final boolean english = ZaloStrings.isEnglish(target);
        if (IN_FLIGHT.incrementAndGet() > MAX_IN_FLIGHT)
        {
            IN_FLIGHT.decrementAndGet();
            toast(target, text(english, "Too many downloads are running.", "Đang có quá nhiều lượt tải xuống."));
            return;
        }
        toast(target, text(english, "Saving media...", "Đang lưu media..."));
        EXECUTOR.execute(new Runnable()
        {
            @Override
            public void run()
            {
                File temp = null;
                try
                {
                    temp = File.createTempFile("htzalo_", ".bin", target.getCacheDir());
                    String[] result = fetch(target, url, temp);
                    boolean video = result[0].startsWith("video/");
                    publish(target, temp, name + "." + result[1], result[0], video);
                    if (video == true)
                    {
                        toast(target, text(english, "Video saved to Movies/Zalo.", "Đã lưu video vào Movies/Zalo."));
                    }
                    else
                    {
                        toast(target, text(english, "Photo saved to Pictures/Zalo.", "Đã lưu ảnh vào Pictures/Zalo."));
                    }
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "Download failed", t);
                    String reason = t.getMessage();
                    if (reason == null || reason.isEmpty() == true)
                    {
                        reason = t.getClass().getSimpleName();
                    }
                    toast(target, text(english, "Download failed: ", "Tải xuống thất bại: ") + reason);
                }
                finally
                {
                    if (temp != null && temp.exists() == true)
                    {
                        temp.delete();
                    }
                    IN_FLIGHT.decrementAndGet();
                }
            }
        });
    }

    public static void saveHls(Context context, String playlistUrl, String name) throws Exception
    {
        saveHlsInternal(context, playlistUrl, name, true);
    }

    public static void saveHlsForce(Context context, String playlistUrl, String name) throws Exception
    {
        saveHlsInternal(context, playlistUrl, name, false);
    }

    private static void saveHlsInternal(Context context, final String playlistUrl, final String name, boolean requireConfigEnabled) throws Exception
    {
        Context app = null;
        if (context != null)
        {
            app = context.getApplicationContext();
        }
        if (app == null)
        {
            app = context;
        }
        final Context target = app;
        final boolean english = ZaloStrings.isEnglish(target);
        if (requireConfigEnabled == true && ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_HLS_DOWNLOAD, false) == false)
        {
            if (Boolean.TRUE.equals(IN_BATCH.get()) == true)
            {
                throw new IOException("HLS downloads are disabled");
            }
            toast(target, text(english, "HLS downloads are disabled.", "Tải luồng HLS đã bị tắt."));
            return;
        }
        if (Boolean.TRUE.equals(IN_BATCH.get()) == true)
        {
            persistHls(target, playlistUrl, name);
            return;
        }
        if (target == null || playlistUrl == null || playlistUrl.isEmpty() == true)
        {
            return;
        }
        if (IN_FLIGHT.incrementAndGet() > MAX_IN_FLIGHT)
        {
            IN_FLIGHT.decrementAndGet();
            toast(target, text(english, "Too many downloads are running.", "Đang có quá nhiều lượt tải xuống."));
            return;
        }
        toast(target, text(english, "Saving HLS stream...", "Đang tải luồng HLS..."));
        EXECUTOR.execute(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    persistHls(target, playlistUrl, name);
                    toast(target, text(english, "Video saved to Movies/Zalo.", "Đã lưu video vào Movies/Zalo."));
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "HLS download failed", t);
                    String reason = t.getMessage();
                    if (reason == null || reason.isEmpty() == true)
                    {
                        reason = t.getClass().getSimpleName();
                    }
                    toast(target, text(english, "Download failed: ", "Tải xuống thất bại: ") + reason);
                }
                finally
                {
                    IN_FLIGHT.decrementAndGet();
                }
            }
        });
    }

    private static void persistHls(Context context, String playlistUrl, String name) throws Exception
    {
        File temp = File.createTempFile("htzalo_hls_", ".mp4", context.getCacheDir());
        try
        {
            OutputStream output = null;
            try
            {
                output = new FileOutputStream(temp);
                HlsDownloader.download(playlistUrl, context.getCacheDir(), output);
            }
            finally
            {
                if (output != null)
                {
                    try
                    {
                        output.close();
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            }
            publish(context, temp, name + ".mp4", "video/mp4", true);
        }
        finally
        {
            if (temp.exists() == true)
            {
                temp.delete();
            }
        }
    }

    public static boolean isHlsUrl(String url)
    {
        return isHls(url);
    }

    private static boolean isHls(String url)
    {
        if (url == null)
        {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains(".m3u8") == true || lower.contains("m3u8?") == true)
        {
            return true;
        }
        return false;
    }

    public static void saveAll(Context context, final List<String> urls, final String name, final int missing, final int streams)
    {
        if (context == null || urls == null || urls.isEmpty() == true)
        {
            return;
        }
        Context app = context.getApplicationContext();
        if (app == null)
        {
            app = context;
        }
        final Context target = app;
        final boolean english = ZaloStrings.isEnglish(target);
        if (IN_FLIGHT.incrementAndGet() > MAX_IN_FLIGHT)
        {
            IN_FLIGHT.decrementAndGet();
            toast(target, text(english, "Too many downloads are running.", "Đang có quá nhiều lượt tải xuống."));
            return;
        }
        toast(target, text(english,
            "Saving " + urls.size() + " media item(s)...",
            "Đang lưu " + urls.size() + " media..."));
        EXECUTOR.execute(new Runnable()
        {
            @Override
            public void run()
            {
                int saved = 0;
                boolean sawHls = false;
                IN_BATCH.set(Boolean.TRUE);
                try
                {
                    for (int i = 0; i < urls.size(); i = i + 1)
                    {
                        String url = urls.get(i);
                        if (isHls(url) == true)
                        {
                            try
                            {
                                saveHls(target, url, name + "_" + (i + 1));
                                saved = saved + 1;
                                sawHls = true;
                            }
                            catch (Throwable t)
                            {
                                Log.e(LOG_TAG, "HLS download failed " + (i + 1) + "/" + urls.size(), t);
                            }
                            continue;
                        }
                        File temp = null;
                        try
                        {
                            temp = File.createTempFile("htzalo_", ".bin", target.getCacheDir());
                            String[] result = fetch(target, url, temp);
                            boolean video = result[0].startsWith("video/");
                            publish(target, temp, name + "_" + (i + 1) + "." + result[1], result[0], video);
                            saved = saved + 1;
                        }
                        catch (Throwable t)
                        {
                            Log.e(LOG_TAG, "Download failed " + (i + 1) + "/" + urls.size(), t);
                        }
                        finally
                        {
                            if (temp != null && temp.exists() == true)
                            {
                                temp.delete();
                            }
                        }
                    }
                }
                finally
                {
                    IN_BATCH.remove();
                    IN_FLIGHT.decrementAndGet();
                    StringBuilder message = new StringBuilder(text(english,
                        "Saved " + saved + "/" + urls.size() + " media item(s).",
                        "Đã lưu " + saved + "/" + urls.size() + " media."));
                    if (missing > 0)
                    {
                        message.append('\n').append(text(english,
                            missing + " more photo(s) are not in the feed payload.",
                            missing + " ảnh khác không có trong dữ liệu bài viết."));
                    }
                    if (streams > 0 && sawHls == false)
                    {
                        message.append('\n').append(text(english,
                            streams + " HLS stream(s) were skipped.",
                            streams + " luồng HLS đã được bỏ qua."));
                    }
                    toast(target, message.toString());
                }
            }
        });
    }

    private static String[] fetch(Context context, String url, File temp) throws Exception
    {
        String mime = mimeOf(download(url, temp), url);
        if (JXL.equals(mime) == true || isJxl(temp) == true)
        {
            File jpeg = new File(temp.getPath() + ".jpg");
            try
            {
                if (convertJxl(context.getClassLoader(), temp, jpeg) == true)
                {
                    copyFile(jpeg, temp);
                    mime = "image/jpeg";
                }
                else
                {
                    mime = JXL;
                }
            }
            finally
            {
                if (jpeg.exists() == true)
                {
                    jpeg.delete();
                }
            }
        }
        String extension;
        if (JXL.equals(mime) == true)
        {
            extension = "jxl";
        }
        else
        {
            extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            if (extension == null || extension.isEmpty() == true)
            {
                if (mime.startsWith("video/") == true)
                {
                    extension = "mp4";
                }
                else
                {
                    extension = "jpg";
                }
            }
        }
        return new String[] { mime, extension };
    }

    private static String mimeOf(String header, String url)
    {
        if (header != null)
        {
            int separator = header.indexOf(';');
            String raw = header;
            if (separator >= 0)
            {
                raw = header.substring(0, separator);
            }
            String clean = raw.trim().toLowerCase(Locale.ROOT);
            if (clean.startsWith("video/") == true || clean.startsWith("image/") == true)
            {
                return clean;
            }
        }
        String path = Uri.parse(url).getPath();
        if (path == null)
        {
            path = url;
        }
        String extension = MimeTypeMap.getFileExtensionFromUrl(path).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        if (mime != null)
        {
            return mime;
        }
        return "image/jpeg";
    }

    private static String download(String url, File destination) throws IOException
    {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        InputStream input = null;
        OutputStream output = null;
        try
        {
            int code = connection.getResponseCode();
            if (code < 200 || code > 299)
            {
                throw new IOException("HTTP " + code);
            }
            input = connection.getInputStream();
            output = new FileOutputStream(destination);
            byte[] buffer = new byte[64 * 1024];
            int read = input.read(buffer);
            while (read != -1)
            {
                output.write(buffer, 0, read);
                read = input.read(buffer);
            }
            output.flush();
            return connection.getContentType();
        }
        finally
        {
            if (input != null)
            {
                try
                {
                    input.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (output != null)
            {
                try
                {
                    output.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            connection.disconnect();
        }
    }

    private static void publish(Context context, File file, String name, String mime, boolean video) throws Exception
    {
        String root = Environment.DIRECTORY_PICTURES;
        if (video == true)
        {
            root = Environment.DIRECTORY_MOVIES;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, root + "/" + FOLDER);
            values.put(MediaStore.MediaColumns.IS_PENDING, Integer.valueOf(1));
            ContentResolver resolver = context.getContentResolver();
            Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            if (video == true)
            {
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
            }
            Uri uri = resolver.insert(collection, values);
            if (uri == null)
            {
                throw new IllegalStateException("MediaStore insert failed");
            }
            try
            {
                OutputStream output = null;
                try
                {
                    output = resolver.openOutputStream(uri);
                    if (output == null)
                    {
                        throw new IOException("Cannot open MediaStore output");
                    }
                    copyFile(file, output);
                }
                finally
                {
                    if (output != null)
                    {
                        try
                        {
                            output.close();
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, Integer.valueOf(0));
                resolver.update(uri, done, null, null);
            }
            catch (Throwable t)
            {
                try
                {
                    resolver.delete(uri, null, null);
                }
                catch (Throwable ignored)
                {
                }
                throw t;
            }
        }
        else
        {
            File directory = new File(Environment.getExternalStoragePublicDirectory(root), FOLDER);
            if (directory.exists() == false && directory.mkdirs() == false)
            {
                throw new IllegalStateException("Cannot create " + directory.getAbsolutePath());
            }
            File destination = new File(directory, name);
            try
            {
                copyFile(file, destination);
            }
            catch (IOException e)
            {
                throw new IllegalStateException(e);
            }
            MediaScannerConnection.scanFile(context, new String[] { destination.getPath() }, new String[] { mime }, null);
        }
    }

    private static void copyFile(File source, File destination) throws IOException
    {
        InputStream input = null;
        OutputStream output = null;
        try
        {
            input = new FileInputStream(source);
            output = new FileOutputStream(destination);
            byte[] buffer = new byte[64 * 1024];
            int read = input.read(buffer);
            while (read != -1)
            {
                output.write(buffer, 0, read);
                read = input.read(buffer);
            }
            output.flush();
        }
        finally
        {
            if (input != null)
            {
                try
                {
                    input.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (output != null)
            {
                try
                {
                    output.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static void copyFile(File source, OutputStream output) throws IOException
    {
        InputStream input = null;
        try
        {
            input = new FileInputStream(source);
            byte[] buffer = new byte[64 * 1024];
            int read = input.read(buffer);
            while (read != -1)
            {
                output.write(buffer, 0, read);
                read = input.read(buffer);
            }
            output.flush();
        }
        finally
        {
            if (input != null)
            {
                try
                {
                    input.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static boolean isJxl(File file)
    {
        byte[] head = new byte[8];
        int read;
        InputStream input = null;
        try
        {
            input = new FileInputStream(file);
            read = input.read(head);
        }
        catch (Throwable t)
        {
            return false;
        }
        finally
        {
            if (input != null)
            {
                try
                {
                    input.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        if (read >= 2 && (head[0] & 0xff) == 0xff && (head[1] & 0xff) == 0x0a)
        {
            return true;
        }
        if (read < 8)
        {
            return false;
        }
        byte[] container = new byte[] { 0, 0, 0, 0x0c, 0x4a, 0x58, 0x4c, 0x20 };
        for (int i = 0; i < container.length; i = i + 1)
        {
            if (head[i] != container[i])
            {
                return false;
            }
        }
        return true;
    }

    private static boolean convertJxl(ClassLoader loader, File source, File destination)
    {
        try
        {
            String[] candidates = new String[]
            {
                SettingsBridge.getMeta("dmJxlDecoderClass"),
                "com.zing.zalo.zimage.ZJXLDecoder",
                "com.zing.zalo.zmedia.zjxl.ZJXLDecoder"
            };
            Class<?> decoder = null;
            Class<?> options = null;
            for (int c = 0; c < candidates.length; c = c + 1)
            {
                String name = candidates[c];
                if (name == null || name.isEmpty() == true)
                {
                    continue;
                }
                try
                {
                    decoder = Class.forName(name, false, loader);
                    options = Class.forName(name + "$Options", false, loader);
                    break;
                }
                catch (Throwable ignored)
                {
                    decoder = null;
                    options = null;
                }
            }
            if (decoder == null || options == null)
            {
                Log.e(LOG_TAG, "JXL conversion failed: ZJXLDecoder not found");
                return false;
            }
            Method info = null;
            Method decode = null;
            Method[] methods = decoder.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method method = methods[i];
                if (Modifier.isStatic(method.getModifiers()) == false
                    || Modifier.isNative(method.getModifiers()) == true
                    || method.getReturnType() != double.class)
                {
                    continue;
                }
                Class<?>[] parameters = method.getParameterTypes();
                if (parameters.length == 2
                    && parameters[0] == String.class
                    && parameters[1] == options)
                {
                    info = method;
                }
                else if (parameters.length == 3
                    && parameters[0] == String.class
                    && parameters[1] == int.class
                    && parameters[2] == Bitmap.class)
                {
                    decode = method;
                }
            }
            if (info == null || decode == null)
            {
                return false;
            }
            Method error = decoder.getDeclaredMethod("jxlGetErrorCode", double.class);
            error.setAccessible(true);
            info.setAccessible(true);
            decode.setAccessible(true);

            Object optionValues = options.getDeclaredConstructor().newInstance();
            Object infoResult = info.invoke(null, source.getPath(), optionValues);
            if (isJxlOk(error, infoResult) == false)
            {
                return false;
            }

            Field widthField = options.getDeclaredField("bmPreviewWidth");
            Field heightField = options.getDeclaredField("bmPreviewHeight");
            widthField.setAccessible(true);
            heightField.setAccessible(true);
            int width = widthField.getInt(optionValues);
            int height = heightField.getInt(optionValues);
            if (width <= 0 || height <= 0)
            {
                return false;
            }

            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            try
            {
                Object decodeResult = decode.invoke(null, source.getPath(), Integer.valueOf(1), bitmap);
                if (isJxlOk(error, decodeResult) == false)
                {
                    return false;
                }
                OutputStream output = null;
                try
                {
                    output = new FileOutputStream(destination);
                    return bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output);
                }
                finally
                {
                    if (output != null)
                    {
                        try
                        {
                            output.close();
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                }
            }
            finally
            {
                bitmap.recycle();
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "JXL conversion failed", t);
            return false;
        }
    }

    private static boolean isJxlOk(Method errorMethod, Object result) throws Exception
    {
        Object code = errorMethod.invoke(null, result);
        if ((code instanceof Number) == true && ((Number) code).intValue() == 0)
        {
            return true;
        }
        return false;
    }
}
