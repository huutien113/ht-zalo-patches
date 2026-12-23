package io.github.huutien113.extension.zalo.media;

import java.lang.reflect.Field;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class VideoQualityHelper
{
    private VideoQualityHelper()
    {
    }

    public static void applyMaxConfig(Object config)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_MAX_VIDEO_QUALITY, false) == false)
        {
            return;
        }
        if (config == null)
        {
            return;
        }
        setStringField(config, "a", "1080p");
        setStringField(config, "b", "8000000");
        setStringField(config, "c", "8000000");
        setStringField(config, "d", "60");
        setStringField(config, "e", "high");
    }

    private static void setStringField(Object target, String name, String value)
    {
        try
        {
            Field field = target.getClass().getField(name);
            field.set(target, value);
        }
        catch (Throwable ignored)
        {
        }
    }
}
