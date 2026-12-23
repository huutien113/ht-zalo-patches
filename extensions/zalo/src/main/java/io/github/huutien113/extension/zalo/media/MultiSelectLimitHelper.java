package io.github.huutien113.extension.zalo.media;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class MultiSelectLimitHelper
{
    private MultiSelectLimitHelper()
    {
    }

    public static int getMaxPhotos(int original)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_MULTI_SELECT_LIMIT, false) == false)
        {
            return original;
        }
        int limit = ZaloConfig.getMaxPhotoSelectLimit();
        if (limit > 0)
        {
            return limit;
        }
        return original;
    }

    public static int getMaxMessages(int original)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_MULTI_SELECT_LIMIT, false) == false)
        {
            return original;
        }
        int limit = ZaloConfig.getMaxMessageSelectLimit();
        if (limit > 0)
        {
            return limit;
        }
        return original;
    }
}
