package io.github.huutien113.extension.zalo.media;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.widget.Toast;

import java.io.File;
import java.io.FilenameFilter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.ActivityResultBridge;
import io.github.huutien113.extension.zalo.ui.ChecksumFileHelper;
import io.github.huutien113.extension.zalo.ui.RingtoneManagerDialog;

public final class CustomRingtoneHelper
{
    private static final int REQUEST_CODE_PICK_RINGTONE = 1109;
    private static final String[] EXT = new String[] { "mp3", "wav", "ogg", "m4a", "aac", "flac" };
    private static final Random RANDOM = new Random();
    private static volatile boolean sInitialized = false;

    static
    {
        ensureInitialized();
    }

    private CustomRingtoneHelper()
    {
    }

    public static synchronized void ensureInitialized()
    {
        if (sInitialized == true)
        {
            return;
        }
        sInitialized = true;
        ActivityResultBridge.registerActivityResultHandler(new ActivityResultBridge.ActivityResultHandler()
        {
            @Override
            public boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data)
            {
                if (requestCode != REQUEST_CODE_PICK_RINGTONE)
                {
                    return false;
                }
                if (resultCode == Activity.RESULT_OK && data != null && activity != null)
                {
                    handlePickedFiles(activity, data);
                }
                return true;
            }
        });
    }

    public static String resolveRingtoneUri(String originalUri)
    {
        ensureInitialized();
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOM_RINGTONE, false) == false)
        {
            return originalUri;
        }
        File ringtone = randomRingtone();
        if (ringtone == null)
        {
            return originalUri;
        }
        return Uri.fromFile(ringtone).toString();
    }

    public static File getCustomRingtoneDir()
    {
        return getCustomRingtoneDir(null);
    }

    public static File getCustomRingtoneDir(Context context)
    {
        Context target = context;
        if (target == null)
        {
            target = ZaloSignatureBypass.getAppContext();
        }
        if (target == null)
        {
            return null;
        }
        File base = new File(target.getFilesDir(), "HTZaloPatches");
        File dir = new File(base, "ringtone");
        if (dir.exists() == false)
        {
            dir.mkdirs();
        }
        if (dir.isDirectory() == true)
        {
            return dir;
        }
        return null;
    }

    private static File randomRingtone()
    {
        File dir = getCustomRingtoneDir(null);
        if (dir == null)
        {
            return null;
        }
        String selectedName = ZaloConfig.getString(ZaloConfig.KEY_SELECTED_RINGTONE, "");
        if (selectedName != null && selectedName.isEmpty() == false)
        {
            File fixedFile = new File(dir, selectedName);
            if (fixedFile.isFile() == true && isAudioFile(fixedFile.getName()) == true)
            {
                return fixedFile;
            }
        }
        File[] files = dir.listFiles(new FilenameFilter()
        {
            @Override
            public boolean accept(File d, String name)
            {
                return isAudioFile(name);
            }
        });
        if (files == null || files.length == 0)
        {
            return null;
        }
        List<File> candidates = new ArrayList<File>();
        Collections.addAll(candidates, files);
        Collections.shuffle(candidates, RANDOM);
        return candidates.get(0);
    }

    public static List<File> listCustomRingtoneFiles()
    {
        List<File> result = new ArrayList<File>();
        File dir = getCustomRingtoneDir(null);
        if (dir == null)
        {
            return result;
        }
        File[] files = dir.listFiles(new FilenameFilter()
        {
            @Override
            public boolean accept(File d, String name)
            {
                return isAudioFile(name);
            }
        });
        if (files == null || files.length == 0)
        {
            return result;
        }
        for (int i = 0; i < files.length; i = i + 1)
        {
            File file = files[i];
            if (file != null && file.isFile() == true)
            {
                result.add(file);
            }
        }
        Collections.sort(result, new Comparator<File>()
        {
            @Override
            public int compare(File a, File b)
            {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        return result;
    }

    public static boolean deleteCustomRingtone(File file)
    {
        if (file == null || file.isFile() == false)
        {
            return false;
        }
        String fileName = file.getName();
        boolean deleted = file.delete();
        if (deleted == true)
        {
            if (fileName.equals(ZaloConfig.getString(ZaloConfig.KEY_SELECTED_RINGTONE, "")) == true)
            {
                ZaloConfig.setString(ZaloConfig.KEY_SELECTED_RINGTONE, "");
            }
        }
        return deleted;
    }

    public static void openRingtonePicker(Activity activity)
    {
        openRingtonePicker((Context) activity);
    }

    public static void openRingtonePicker(Context context)
    {
        ensureInitialized();
        Activity activity = findActivity(context);
        if (activity == null)
        {
            activity = ActivityResultBridge.getCurrentActivity();
        }
        if (activity == null)
        {
            toast(context, ZaloStrings.tr(context, "openFilePickerFailed"));
            return;
        }
        try
        {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_RINGTONE);
        }
        catch (Throwable ignored)
        {
            try
            {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("audio/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.startActivityForResult(intent, REQUEST_CODE_PICK_RINGTONE);
            }
            catch (Throwable ignored2)
            {
            }
        }
    }

    public static void openManagerDialog(Activity activity)
    {
        openManagerDialog((Context) activity);
    }

    public static void openManagerDialog(Context context)
    {
        ensureInitialized();
        Context target = context;
        if (target == null)
        {
            target = ActivityResultBridge.getCurrentActivity();
        }
        RingtoneManagerDialog.show(target);
    }

    public static int getCustomFileCount()
    {
        File dir = getCustomRingtoneDir(null);
        File[] files = null;
        if (dir != null)
        {
            files = dir.listFiles(new FilenameFilter()
            {
                @Override
                public boolean accept(File d, String name)
                {
                    return isAudioFile(name);
                }
            });
        }
        if (files == null)
        {
            return 0;
        }
        return files.length;
    }

    public static void clearAllRingtones(Activity activity)
    {
        clearAllRingtones((Context) activity);
    }

    public static void clearAllRingtones(Context context)
    {
        ensureInitialized();
        int deleted = 0;
        try
        {
            File dir = getCustomRingtoneDir(context);
            File[] files = null;
            if (dir != null)
            {
                files = dir.listFiles();
            }
            if (files != null)
            {
                for (int i = 0; i < files.length; i = i + 1)
                {
                    File file = files[i];
                    if (file != null && file.isFile() == true && file.delete() == true)
                    {
                        deleted = deleted + 1;
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_RINGTONE, "");
        RingtoneManagerDialog.refreshIfShowing();
        toast(context, ZaloStrings.trFormat(context, "ringtoneFilesCleared", Integer.valueOf(deleted)));
    }

    private static void handlePickedFiles(Context context, Intent data)
    {
        List<Uri> uris = new ArrayList<Uri>();
        try
        {
            ClipData clip = data.getClipData();
            if (clip != null)
            {
                for (int i = 0; i < clip.getItemCount(); i = i + 1)
                {
                    uris.add(clip.getItemAt(i).getUri());
                }
            }
            else if (data.getData() != null)
            {
                uris.add(data.getData());
            }
        }
        catch (Throwable ignored)
        {
        }
        ContentResolver resolver = context.getContentResolver();
        int added = 0;
        int skipped = 0;
        File dir = getCustomRingtoneDir(context);
        if (dir != null)
        {
            for (int i = 0; i < uris.size(); i = i + 1)
            {
                Uri uri = uris.get(i);
                String displayName = getDisplayName(resolver, uri);
                String ext = getExtension(resolver, uri, displayName);
                ChecksumFileHelper.Result result = ChecksumFileHelper.CopyWithOriginalNameAndChecksumChecks(resolver, uri, dir, displayName, ext);
                if (result == null)
                {
                    continue;
                }
                if (result.isDuplicate() == true)
                {
                    skipped = skipped + 1;
                }
                else
                {
                    added = added + 1;
                }
            }
        }
        if (uris.isEmpty() == true)
        {
            toast(context, ZaloStrings.tr(context, "ringtoneFilesFailed"));
        }
        else
        {
            RingtoneManagerDialog.refreshIfShowing();
            toast(context, ZaloStrings.trFormat(context, "ringtoneFilesAdded", Integer.valueOf(added), Integer.valueOf(skipped)));
        }
    }

    private static String getDisplayName(ContentResolver resolver, Uri uri)
    {
        String name = null;
        try
        {
            Cursor cursor = resolver.query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null)
            {
                try
                {
                    if (cursor.moveToFirst() == true)
                    {
                        name = cursor.getString(0);
                    }
                }
                finally
                {
                    cursor.close();
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return name;
    }

    private static String getExtension(ContentResolver resolver, Uri uri, String name)
    {
        if (name != null)
        {
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot < name.length() - 1)
            {
                String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                for (int i = 0; i < EXT.length; i = i + 1)
                {
                    if (EXT[i].equals(ext) == true)
                    {
                        return ext;
                    }
                }
            }
        }
        String mime = resolver.getType(uri);
        if (mime != null)
        {
            mime = mime.toLowerCase(Locale.ROOT);
            if (mime.contains("mpeg") == true || mime.contains("mp3") == true)
            {
                return "mp3";
            }
            if (mime.contains("wav") == true)
            {
                return "wav";
            }
            if (mime.contains("ogg") == true)
            {
                return "ogg";
            }
            if (mime.contains("mp4") == true || mime.contains("m4a") == true)
            {
                return "m4a";
            }
            if (mime.contains("aac") == true)
            {
                return "aac";
            }
            if (mime.contains("flac") == true)
            {
                return "flac";
            }
        }
        return "mp3";
    }

    private static boolean isAudioFile(String name)
    {
        if (name == null)
        {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < EXT.length; i = i + 1)
        {
            if (lower.endsWith("." + EXT[i]) == true)
            {
                return true;
            }
        }
        return false;
    }

    private static Activity findActivity(Context context)
    {
        Context ctx = context;
        int depth = 0;
        while (ctx != null && depth < 16)
        {
            if ((ctx instanceof Activity) == true)
            {
                return (Activity) ctx;
            }
            if ((ctx instanceof ContextWrapper) == true)
            {
                Context base = ((ContextWrapper) ctx).getBaseContext();
                if (base != ctx)
                {
                    ctx = base;
                }
                else
                {
                    return null;
                }
            }
            else
            {
                return null;
            }
            depth = depth + 1;
        }
        return null;
    }

    private static void toast(final Context context, final String message)
    {
        final Context target;
        if (context != null)
        {
            target = context;
        }
        else
        {
            target = ZaloSignatureBypass.getAppContext();
        }
        if (target == null)
        {
            return;
        }
        try
        {
            new Handler(Looper.getMainLooper()).post(new Runnable()
            {
                @Override
                public void run()
                {
                    Toast.makeText(target, message, Toast.LENGTH_LONG).show();
                }
            });
        }
        catch (Throwable ignored)
        {
        }
    }
}
