package io.github.huutien113.extension.zalo.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;

import java.io.File;
import java.io.FilenameFilter;
import java.lang.ref.WeakReference;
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

public final class CustomBackgroundHelper
{
    private static final String BG_TAG = "zalo_bg_msg_root";
    private static final int REQUEST_CODE_PICK_BACKGROUND = 6767;
    private static final int MAX_BG_SIZE = 1080;

    private static final Random RANDOM = new Random();
    private static volatile WeakReference<FrameLayout> activeRootRef = null;
    private static volatile WeakReference<ImageView> activeBgViewRef = null;
    private static volatile boolean sInitialized = false;

    static
    {
        ensureInitialized();
    }

    private CustomBackgroundHelper()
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
                if (requestCode != REQUEST_CODE_PICK_BACKGROUND)
                {
                    return false;
                }
                if (resultCode == Activity.RESULT_OK && data != null && activity != null)
                {
                    handlePickedImages(activity, data);
                }
                return true;
            }
        });
        ZaloConfig.addListener(new ZaloConfig.OnConfigChangedListener()
        {
            @Override
            public void onConfigChanged(String key)
            {
                if (key == null ||
                    ZaloConfig.KEY_ENABLE_BACKGROUND.equals(key) == true ||
                    ZaloConfig.KEY_SELECTED_BACKGROUND.equals(key) == true ||
                    ZaloConfig.KEY_BACKGROUND_OPACITY.equals(key) == true ||
                    ZaloConfig.KEY_BACKGROUND_BLUR.equals(key) == true)
                {
                    refreshBackground();
                }
            }
        });
    }

    public static void onMainTabViewCreated(View view)
    {
        ensureInitialized();
        if ((view instanceof FrameLayout) == false)
        {
            return;
        }
        FrameLayout root = (FrameLayout) view;
        activeRootRef = new WeakReference<FrameLayout>(root);
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_BACKGROUND, false) == false)
        {
            return;
        }
        View existingView = root.findViewWithTag(BG_TAG);
        if (existingView != null)
        {
            if ((existingView instanceof ImageView) == true)
            {
                activeBgViewRef = new WeakReference<ImageView>((ImageView) existingView);
            }
            return;
        }
        Bitmap bg = loadBgStatic(root.getContext());
        if (bg == null)
        {
            return;
        }
        int blurRadius = ZaloConfig.getBackgroundBlur();
        if (blurRadius > 0)
        {
            try
            {
                Bitmap blurred = BlurUtils.blur(bg, blurRadius);
                if (blurred != null)
                {
                    bg = blurred;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        ImageView bgView = new ImageView(root.getContext());
        bgView.setTag(BG_TAG);
        bgView.setImageDrawable(new BitmapDrawable(root.getContext().getResources(), bg));
        bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgView.setAlpha(ZaloConfig.getBackgroundOpacity() / 100.0f);
        root.addView(bgView, 1, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        activeBgViewRef = new WeakReference<ImageView>(bgView);
    }

    public static void openImagePicker(Activity activity)
    {
        openImagePicker((Context) activity);
    }

    public static void openImagePicker(Context context)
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
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_BACKGROUND);
        }
        catch (Throwable ignored)
        {
            try
            {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.startActivityForResult(intent, REQUEST_CODE_PICK_BACKGROUND);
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
        BackgroundManagerDialog.show(target);
    }

    public static void clearAllImages(Activity activity)
    {
        clearAllImages((Context) activity);
    }

    public static void clearAllImages(Context context)
    {
        ensureInitialized();
        int deleted = 0;
        try
        {
            File dir = getCustomBgDir(context);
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
        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_BACKGROUND, "");
        refreshBackground();
        toast(context, ZaloStrings.trFormat(context, "bgImagesCleared", Integer.valueOf(deleted)));
    }

    public static void refreshBackground()
    {
        try
        {
            new Handler(Looper.getMainLooper()).post(new Runnable()
            {
                @Override
                public void run()
                {
                    if (activeRootRef == null)
                    {
                        return;
                    }
                    FrameLayout root = activeRootRef.get();
                    if (root == null)
                    {
                        return;
                    }
                    ImageView bgView = null;
                    View tagged = root.findViewWithTag(BG_TAG);
                    if ((tagged instanceof ImageView) == true)
                    {
                        bgView = (ImageView) tagged;
                    }
                    else if (activeBgViewRef != null)
                    {
                        bgView = activeBgViewRef.get();
                    }
                    if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_BACKGROUND, false) == false)
                    {
                        if (bgView != null && (bgView.getParent() instanceof ViewGroup) == true)
                        {
                            ((ViewGroup) bgView.getParent()).removeView(bgView);
                        }
                        activeBgViewRef = null;
                        return;
                    }
                    Bitmap bg = loadBgStatic(root.getContext());
                    if (bg == null)
                    {
                        if (bgView != null && (bgView.getParent() instanceof ViewGroup) == true)
                        {
                            ((ViewGroup) bgView.getParent()).removeView(bgView);
                        }
                        activeBgViewRef = null;
                        return;
                    }
                    int blurRadius = ZaloConfig.getBackgroundBlur();
                    if (blurRadius > 0)
                    {
                        try
                        {
                            Bitmap blurred = BlurUtils.blur(bg, blurRadius);
                            if (blurred != null)
                            {
                                bg = blurred;
                            }
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                    if (bgView == null)
                    {
                        bgView = new ImageView(root.getContext());
                        bgView.setTag(BG_TAG);
                        bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        root.addView(bgView, 1, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                        activeBgViewRef = new WeakReference<ImageView>(bgView);
                    }
                    bgView.setAlpha(ZaloConfig.getBackgroundOpacity() / 100.0f);
                    bgView.setImageDrawable(new BitmapDrawable(root.getContext().getResources(), bg));
                }
            });
        }
        catch (Throwable ignored)
        {
        }
    }

    public static int getCustomImageCount()
    {
        File dir = getCustomBgDir(null);
        File[] files = null;
        if (dir != null)
        {
            files = dir.listFiles(new FilenameFilter()
            {
                @Override
                public boolean accept(File d, String name)
                {
                    return isImageFile(name);
                }
            });
        }
        if (files == null)
        {
            return 0;
        }
        return files.length;
    }

    public static List<File> listCustomImageFiles()
    {
        List<File> result = new ArrayList<File>();
        File dir = getCustomBgDir(null);
        if (dir == null)
        {
            return result;
        }
        File[] files = dir.listFiles(new FilenameFilter()
        {
            @Override
            public boolean accept(File d, String name)
            {
                return isImageFile(name);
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

    public static boolean deleteCustomImage(File file)
    {
        if (file == null || file.isFile() == false)
        {
            return false;
        }
        String fileName = file.getName();
        boolean deleted = file.delete();
        if (deleted == true)
        {
            if (fileName.equals(ZaloConfig.getString(ZaloConfig.KEY_SELECTED_BACKGROUND, "")) == true)
            {
                ZaloConfig.setString(ZaloConfig.KEY_SELECTED_BACKGROUND, "");
            }
            refreshBackground();
        }
        return deleted;
    }

    public static Bitmap decodeBitmapWithMaxSize(File file, int maxSize)
    {
        if (file == null)
        {
            return null;
        }
        try
        {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int width = bounds.outWidth;
            int height = bounds.outHeight;
            if (width <= 0 || height <= 0)
            {
                return null;
            }
            int sampleSize = 1;
            while (Math.max(width, height) / sampleSize > maxSize)
            {
                sampleSize = sampleSize * 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static File getCustomBgDir(Context context)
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
        File dir = new File(base, "bg");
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

    private static Bitmap loadBgStatic(Context context)
    {
        File dir = getCustomBgDir(context);
        String selectedName = ZaloConfig.getString(ZaloConfig.KEY_SELECTED_BACKGROUND, "");
        if (dir != null && selectedName != null && selectedName.isEmpty() == false)
        {
            File selectedFile = new File(dir, selectedName);
            if (selectedFile.exists() == true && selectedFile.isFile() == true)
            {
                Bitmap selectedBmp = decodeBitmapWithMaxSize(selectedFile, MAX_BG_SIZE);
                if (selectedBmp != null)
                {
                    return selectedBmp;
                }
            }
        }
        if (dir != null)
        {
            File[] files = dir.listFiles(new FilenameFilter()
            {
                @Override
                public boolean accept(File d, String name)
                {
                    return isImageFile(name);
                }
            });
            if (files != null && files.length > 0)
            {
                List<File> candidates = new ArrayList<File>();
                Collections.addAll(candidates, files);
                Collections.shuffle(candidates, RANDOM);
                for (int i = 0; i < candidates.size(); i = i + 1)
                {
                    Bitmap bitmap = decodeBitmapWithMaxSize(candidates.get(i), MAX_BG_SIZE);
                    if (bitmap != null)
                    {
                        return bitmap;
                    }
                }
            }
        }
        return null;
    }

    private static void handlePickedImages(Context context, Intent data)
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

        int added = 0;
        int skipped = 0;
        File dir = getCustomBgDir(context);
        if (dir != null)
        {
            ContentResolver resolver = context.getContentResolver();
            for (int i = 0; i < uris.size(); i = i + 1)
            {
                Uri uri = uris.get(i);
                ChecksumFileHelper.Result result = ChecksumFileHelper.CopyWithChecksumChecks(resolver, uri, dir, "img");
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
        if (added > 0)
        {
            refreshBackground();
            BackgroundManagerDialog.refreshIfShowing();
        }
        if (uris.isEmpty() == true)
        {
            toast(context, ZaloStrings.tr(context, "bgImagesFailed"));
        }
        else
        {
            toast(context, ZaloStrings.trFormat(context, "bgImagesAdded", Integer.valueOf(added), Integer.valueOf(skipped)));
        }
    }

    private static boolean isImageFile(String name)
    {
        if (name == null)
        {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".img") == true)
        {
            return true;
        }
        if (lower.endsWith(".jpg") == true)
        {
            return true;
        }
        if (lower.endsWith(".jpeg") == true)
        {
            return true;
        }
        if (lower.endsWith(".png") == true)
        {
            return true;
        }
        if (lower.endsWith(".webp") == true)
        {
            return true;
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
