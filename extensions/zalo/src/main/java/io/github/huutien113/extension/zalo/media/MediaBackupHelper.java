package io.github.huutien113.extension.zalo.media;

import android.os.Bundle;

import java.lang.reflect.Field;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class MediaBackupHelper
{
    private static final String SHARE_VIEW_CLASS = "com.zing.zalo.ui.zviews.share.ShareView";
    private static final String INTERVAL_KEY_PREFIX = "SERVER_CONFIG_SYNC_MESSAGE_INTERVAL_";
    private static final long MILLIS_PER_HOUR = 3600000L;

    private static volatile Field sCameraQualityField = null;

    private MediaBackupHelper()
    {
    }

    public static int overrideProfileMusicPref(String key)
    {
        if (key == null)
        {
            return -1;
        }
        if (key.startsWith("ENABLE_PROFILE_MUSIC_") == true)
        {
            return 1;
        }
        if (key.startsWith("ENABLE_PROFILE_RBT_MUSIC_") == true)
        {
            return 1;
        }
        if (key.startsWith("ENABLE_FORCE_MOVE_MP3_TO_RBT_") == true)
        {
            return 0;
        }
        return -1;
    }

    public static boolean shouldDefaultOriginalGallery()
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY, false) == true)
        {
            return true;
        }
        return false;
    }

    public static void onOpenView(Class<?> viewClass, Bundle bundle)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_SHARE, false) == false)
        {
            return;
        }
        if (viewClass == null || bundle == null)
        {
            return;
        }
        String className = viewClass.getName();
        if (SHARE_VIEW_CLASS.equals(className) == true)
        {
            bundle.putBoolean("bol_extra_photo_original", true);
            bundle.putBoolean("bol_extra_photo_hd", true);
        }
    }

    public static void onShareViewBundle(Bundle bundle)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_SHARE, false) == false)
        {
            return;
        }
        if (bundle == null)
        {
            return;
        }
        bundle.putBoolean("bol_extra_photo_original", true);
        bundle.putBoolean("bol_extra_photo_hd", true);
    }

    public static boolean shouldForceCameraOriginal(String source)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_CAMERA, false) == false)
        {
            return false;
        }
        if ("chat_send".equals(source) == true)
        {
            return true;
        }
        return false;
    }

    public static void applyCameraOriginal(Object inputParams)
    {
        if (inputParams == null)
        {
            return;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_CAMERA, false) == false)
        {
            return;
        }
        SettingsRegistry.ensureRegistered();
        Field qualityField = resolveCameraQualityField(inputParams.getClass());
        if (qualityField == null)
        {
            return;
        }
        try
        {
            qualityField.setAccessible(true);
            qualityField.setInt(inputParams, 5);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static Field resolveCameraQualityField(Class<?> paramsClass)
    {
        Field cached = sCameraQualityField;
        if (cached != null && cached.getDeclaringClass().isAssignableFrom(paramsClass) == true)
        {
            return cached;
        }
        String fieldName = SettingsBridge.getMeta("cameraQualityField");
        if (fieldName == null || fieldName.length() == 0)
        {
            return null;
        }
        Class<?> current = paramsClass;
        while (current != null && current != Object.class)
        {
            try
            {
                Field field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                sCameraQualityField = field;
                return field;
            }
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }
        return null;
    }

    public static boolean shouldForcePastedOriginal(int src)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_PASTED, false) == false)
        {
            return false;
        }
        if (src == 50)
        {
            return true;
        }
        return false;
    }

    public static long overrideBackupInterval(String key)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_BACKUP_INTERVAL, false) == false)
        {
            return -1L;
        }
        if (key == null)
        {
            return -1L;
        }
        if (key.startsWith(INTERVAL_KEY_PREFIX) == true)
        {
            return ZaloConfig.getBackupIntervalHours() * MILLIS_PER_HOUR;
        }
        return -1L;
    }
}
