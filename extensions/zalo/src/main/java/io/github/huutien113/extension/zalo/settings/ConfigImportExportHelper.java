package io.github.huutien113.extension.zalo.settings;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;

public final class ConfigImportExportHelper
{
    private static final String LOG_TAG = "HTZaloPatches";
    private static final String EXPORT_FILE_NAME = "zalo_patch_config.json";
    private static final int REQUEST_CODE_EXPORT = 0x5A01;
    private static final int REQUEST_CODE_IMPORT = 0x5A02;

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean sRegistered = false;

    private ConfigImportExportHelper()
    {
    }

    public static synchronized void ensureRegistered()
    {
        if (sRegistered == true)
        {
            return;
        }
        sRegistered = true;
        ActivityResultBridge.registerActivityResultHandler(new ActivityResultBridge.ActivityResultHandler()
        {
            @Override
            public boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data)
            {
                if (requestCode == REQUEST_CODE_EXPORT)
                {
                    if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null)
                    {
                        handleExportUri(resolveToastContext(activity), data.getData());
                    }
                    return true;
                }
                if (requestCode == REQUEST_CODE_IMPORT)
                {
                    if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null)
                    {
                        handleImportUri(resolveToastContext(activity), data.getData());
                    }
                    return true;
                }
                return false;
            }
        });
    }

    public static void startExport(Activity activity)
    {
        ensureRegistered();
        Activity target = activity;
        if (target == null)
        {
            target = ActivityResultBridge.getCurrentActivity();
        }
        if (target == null)
        {
            showToast(resolveToastContext(null), ZaloStrings.tr(null, "openFilePickerFailed"), Toast.LENGTH_SHORT);
            return;
        }
        try
        {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, EXPORT_FILE_NAME);
            target.startActivityForResult(intent, REQUEST_CODE_EXPORT);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "startExport failed", t);
            showToast(target, ZaloStrings.tr(target, "exportFailed"), Toast.LENGTH_SHORT);
        }
    }

    public static void startExport(Context context)
    {
        startExport(unwrapActivity(context));
    }

    public static void startImport(Activity activity)
    {
        ensureRegistered();
        Activity target = activity;
        if (target == null)
        {
            target = ActivityResultBridge.getCurrentActivity();
        }
        if (target == null)
        {
            showToast(resolveToastContext(null), ZaloStrings.tr(null, "openFilePickerFailed"), Toast.LENGTH_SHORT);
            return;
        }
        try
        {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            String[] extraMimeTypes = new String[] { "application/json", "text/*" };
            intent.putExtra(Intent.EXTRA_MIME_TYPES, extraMimeTypes);
            target.startActivityForResult(intent, REQUEST_CODE_IMPORT);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "startImport ACTION_OPEN_DOCUMENT failed", t);
            try
            {
                Intent fallbackIntent = new Intent(Intent.ACTION_GET_CONTENT);
                fallbackIntent.setType("*/*");
                target.startActivityForResult(fallbackIntent, REQUEST_CODE_IMPORT);
            }
            catch (Throwable ex)
            {
                Log.e(LOG_TAG, "startImport fallback failed", ex);
                showToast(target, ZaloStrings.tr(target, "openFilePickerFailed"), Toast.LENGTH_SHORT);
            }
        }
    }

    public static void startImport(Context context)
    {
        startImport(unwrapActivity(context));
    }

    public static void resetConfig(Activity activity)
    {
        Context ctx = resolveToastContext(activity);
        ZaloConfig.resetAll();
        SettingsBridge.refreshFeatureViews();
        showToast(ctx, ZaloStrings.tr(ctx, "resetSuccess"), Toast.LENGTH_LONG);
    }

    public static void resetConfig(Context context)
    {
        Context ctx = context;
        if (ctx == null)
        {
            ctx = resolveToastContext(null);
        }
        ZaloConfig.resetAll();
        SettingsBridge.refreshFeatureViews();
        showToast(ctx, ZaloStrings.tr(ctx, "resetSuccess"), Toast.LENGTH_LONG);
    }

    private static void handleExportUri(Context context, Uri uri)
    {
        if (context == null || uri == null)
        {
            return;
        }
        boolean success = false;
        OutputStream outputStream = null;
        try
        {
            String jsonString = ZaloConfig.exportToJsonString();
            ContentResolver resolver = context.getContentResolver();
            try
            {
                outputStream = resolver.openOutputStream(uri, "wt");
            }
            catch (Throwable ignored)
            {
                outputStream = resolver.openOutputStream(uri);
            }
            if (outputStream != null)
            {
                outputStream.write(jsonString.getBytes(StandardCharsets.UTF_8));
                outputStream.flush();
                success = true;
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "handleExportUri failed", t);
        }
        finally
        {
            if (outputStream != null)
            {
                try
                {
                    outputStream.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        if (success == true)
        {
            String displayName = resolveDisplayName(context, uri);
            showToast(context, ZaloStrings.trFormat(context, "exportSuccessFormat", displayName), Toast.LENGTH_LONG);
        }
        else
        {
            showToast(context, ZaloStrings.tr(context, "exportFailed"), Toast.LENGTH_SHORT);
        }
    }

    private static void handleImportUri(Context context, Uri uri)
    {
        if (context == null || uri == null)
        {
            return;
        }
        boolean success = false;
        InputStream inputStream = null;
        try
        {
            inputStream = context.getContentResolver().openInputStream(uri);
            if (inputStream != null)
            {
                success = ZaloConfig.importFromStream(inputStream);
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "handleImportUri failed", t);
        }
        finally
        {
            if (inputStream != null)
            {
                try
                {
                    inputStream.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        if (success == true)
        {
            SettingsBridge.refreshFeatureViews();
            showToast(context, ZaloStrings.tr(context, "importSuccess"), Toast.LENGTH_LONG);
        }
        else
        {
            showToast(context, ZaloStrings.tr(context, "importFailed"), Toast.LENGTH_SHORT);
        }
    }

    private static String resolveDisplayName(Context context, Uri uri)
    {
        Cursor cursor = null;
        try
        {
            cursor = context.getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null && cursor.moveToFirst() == true)
            {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0)
                {
                    String name = cursor.getString(idx);
                    if (name != null && name.isEmpty() == false)
                    {
                        return name;
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (cursor != null)
            {
                try
                {
                    cursor.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        String last = uri.getLastPathSegment();
        if (last != null && last.isEmpty() == false)
        {
            return last;
        }
        return EXPORT_FILE_NAME;
    }

    private static Activity unwrapActivity(Context context)
    {
        Context ctx = context;
        while ((ctx instanceof ContextWrapper) == true)
        {
            if ((ctx instanceof Activity) == true)
            {
                return (Activity) ctx;
            }
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return ActivityResultBridge.getCurrentActivity();
    }

    private static Context resolveToastContext(Activity activity)
    {
        if (activity != null)
        {
            Context app = activity.getApplicationContext();
            if (app != null)
            {
                return app;
            }
            return activity;
        }
        Context appCtx = ZaloSignatureBypass.getAppContext();
        if (appCtx != null)
        {
            return appCtx;
        }
        return ActivityResultBridge.getCurrentActivity();
    }

    private static void showToast(final Context context, final String text, final int duration)
    {
        if (context == null || text == null || text.isEmpty() == true)
        {
            return;
        }
        MAIN_HANDLER.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    Toast.makeText(context, text, duration).show();
                }
                catch (Throwable ignored)
                {
                }
            }
        });
    }
}
