package io.github.huutien113.extension.zalo.media;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class CameraCaptureHelper
{
    private static final int CAPTURE_MODE_MAXIMIZE_QUALITY = 0;

    private CameraCaptureHelper()
    {
    }

    public static boolean useLegacyApproach(boolean original)
    {
        try
        {
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_CAMERA_REAL_PHOTO, true) == true)
            {
                return false;
            }
        }
        catch (Throwable ignored)
        {
        }
        return original;
    }

    public static int captureMode(int original)
    {
        try
        {
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_CAMERA_MAX_QUALITY, true) == true)
            {
                return CAPTURE_MODE_MAXIMIZE_QUALITY;
            }
        }
        catch (Throwable ignored)
        {
        }
        return original;
    }
}
