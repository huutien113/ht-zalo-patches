package io.github.huutien113.extension.zalo.misc;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.IOException;

public final class MapsMicroGHelper
{
    private static final String TAG = "HTZaloMapsMicroG";
    private static final String MICROG_PACKAGE = "app.revanced.android.gms";
    private static final String CREATOR_CLASS = "com.google.android.gms.maps.internal.CreatorImpl";
    private static final String MAPBOX_BUILD_CONFIG = "org.microg.gms.maps.mapbox.BuildConfig";
    private static final String KEYLESS_STYLE = "style-microg-normal-openfreemap.json";

    private static boolean sResolved = false;
    private static Context sMicroGContext = null;
    private static boolean sHandedOut = false;
    private static boolean sFailed = false;
    private static Context sHostContext = null;

    private MapsMicroGHelper()
    {
    }

    public static synchronized Context getMapsContext(Context context)
    {
        if (sFailed == true || context == null)
        {
            return null;
        }
        try
        {
            if (sHandedOut == true)
            {
                sFailed = true;
                Log.w(TAG, "microG maps failed to initialize, falling back to Google Play services");
                return null;
            }
            if (sResolved == false)
            {
                sResolved = true;
                sMicroGContext = loadMicroG(context);
            }
            if (sMicroGContext == null)
            {
                return null;
            }
            sHandedOut = true;
            Context app = context.getApplicationContext();
            if (app != null)
            {
                sHostContext = app;
            }
            else
            {
                sHostContext = context;
            }
            Log.i(TAG, "Maps module loaded from microG");
            return sMicroGContext;
        }
        catch (Throwable t)
        {
            sFailed = true;
            Log.w(TAG, "microG maps redirect failed", t);
            return null;
        }
    }

    static synchronized Context hostContext()
    {
        if (sHandedOut == true && sFailed == false)
        {
            return sHostContext;
        }
        return null;
    }

    private static Context loadMicroG(Context context)
    {
        String reason = "unknown";
        try
        {
            ApplicationInfo info = context.getPackageManager().getApplicationInfo(MICROG_PACKAGE, 0);
            if (info.enabled == true)
            {
                Context microG = context.createPackageContext(
                    MICROG_PACKAGE,
                    Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY
                );
                try
                {
                    microG.getClassLoader().loadClass(CREATOR_CLASS);
                    if (canLoadTiles(microG) == true)
                    {
                        return microG;
                    }
                    reason = "has no Maps API key and no keyless map style";
                }
                catch (ClassNotFoundException missing)
                {
                    reason = "has no maps module";
                }
            }
            else
            {
                reason = "is disabled";
            }
        }
        catch (PackageManager.NameNotFoundException missing)
        {
            reason = "is not installed";
        }
        Log.w(TAG, "microG " + reason + ", using Google Play services for maps");
        return null;
    }

    private static boolean canLoadTiles(Context microG)
    {
        String[] fields = new String[] { "MAPBOX_KEY", "STADIA_KEY" };
        for (int i = 0; i < fields.length; i = i + 1)
        {
            try
            {
                Class<?> cfg = microG.getClassLoader().loadClass(MAPBOX_BUILD_CONFIG);
                Object value = cfg.getField(fields[i]).get(null);
                if ((value instanceof String) == true)
                {
                    String str = (String) value;
                    if (str.isEmpty() == false)
                    {
                        return true;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            microG.getAssets().open(KEYLESS_STYLE).close();
            return true;
        }
        catch (IOException ignored)
        {
            return false;
        }
        catch (RuntimeException ignored)
        {
            return false;
        }
    }
}
