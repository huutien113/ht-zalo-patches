package io.github.huutien113.extension.zalo.settings;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.Bundle;

import java.lang.ref.WeakReference;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ActivityResultBridge
{
    public interface ActivityResultHandler
    {
        boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data);
    }

    public interface PermissionResultHandler
    {
        boolean onRequestPermissionsResult(Activity activity, int requestCode, String[] permissions, int[] grantResults);
    }

    private static final CopyOnWriteArrayList<ActivityResultHandler> RESULT_HANDLERS = new CopyOnWriteArrayList<ActivityResultHandler>();
    private static final CopyOnWriteArrayList<PermissionResultHandler> PERMISSION_HANDLERS = new CopyOnWriteArrayList<PermissionResultHandler>();
    private static volatile WeakReference<Activity> sCurrentActivity = new WeakReference<Activity>(null);
    private static volatile boolean sLifecycleInstalled = false;

    private ActivityResultBridge()
    {
    }

    public static synchronized void installLifecycle(Object appObj)
    {
        if (sLifecycleInstalled == true)
        {
            return;
        }
        if ((appObj instanceof Application) == false)
        {
            return;
        }
        sLifecycleInstalled = true;
        Application app = (Application) appObj;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks()
        {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState)
            {
                sCurrentActivity = new WeakReference<Activity>(activity);
            }

            @Override
            public void onActivityStarted(Activity activity)
            {
                sCurrentActivity = new WeakReference<Activity>(activity);
            }

            @Override
            public void onActivityResumed(Activity activity)
            {
                sCurrentActivity = new WeakReference<Activity>(activity);
            }

            @Override
            public void onActivityPaused(Activity activity)
            {
            }

            @Override
            public void onActivityStopped(Activity activity)
            {
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState)
            {
            }

            @Override
            public void onActivityDestroyed(Activity activity)
            {
                Activity current = sCurrentActivity.get();
                if (current == activity)
                {
                    sCurrentActivity = new WeakReference<Activity>(null);
                }
            }
        });
    }

    public static Activity getCurrentActivity()
    {
        Activity activity = sCurrentActivity.get();
        if (activity == null || activity.isFinishing() == true)
        {
            return null;
        }
        return activity;
    }

    public static void registerActivityResultHandler(ActivityResultHandler handler)
    {
        if (handler == null)
        {
            return;
        }
        if (RESULT_HANDLERS.contains(handler) == false)
        {
            RESULT_HANDLERS.add(handler);
        }
    }

    public static void registerPermissionResultHandler(PermissionResultHandler handler)
    {
        if (handler == null)
        {
            return;
        }
        if (PERMISSION_HANDLERS.contains(handler) == false)
        {
            PERMISSION_HANDLERS.add(handler);
        }
    }

    public static boolean dispatchActivityResult(Activity activity, int requestCode, int resultCode, Intent data)
    {
        for (int i = 0; i < RESULT_HANDLERS.size(); i = i + 1)
        {
            ActivityResultHandler handler = RESULT_HANDLERS.get(i);
            if (handler == null)
            {
                continue;
            }
            try
            {
                if (handler.onActivityResult(activity, requestCode, resultCode, data) == true)
                {
                    return true;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    public static boolean dispatchPermissionResult(Activity activity, int requestCode, String[] permissions, int[] grantResults)
    {
        for (int i = 0; i < PERMISSION_HANDLERS.size(); i = i + 1)
        {
            PermissionResultHandler handler = PERMISSION_HANDLERS.get(i);
            if (handler == null)
            {
                continue;
            }
            try
            {
                if (handler.onRequestPermissionsResult(activity, requestCode, permissions, grantResults) == true)
                {
                    return true;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    public static void dispatchActivityResultVoid(Activity activity, int requestCode, int resultCode, Intent data)
    {
        dispatchActivityResult(activity, requestCode, resultCode, data);
    }

    public static void dispatchPermissionResultVoid(Activity activity, int requestCode, String[] permissions, int[] grantResults)
    {
        dispatchPermissionResult(activity, requestCode, permissions, grantResults);
    }
}
