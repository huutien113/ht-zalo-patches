package io.github.huutien113.extension.zalo;

public final class LabelHookHelper
{
    public static final int NO_OVERRIDE = -1;

    private LabelHookHelper()
    {
    }

    public static int overrideIntFlag(String key)
    {
        if (key == null)
        {
            return NO_OVERRIDE;
        }
        if ("features@comm4work@chat_label@enable_chat_filter".equals(key) == true)
        {
            return 2;
        }
        if ("features@comm4work@chat_label@enable_manage_tag".equals(key) == true)
        {
            return 1;
        }
        return NO_OVERRIDE;
    }
}
