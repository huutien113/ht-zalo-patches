package io.github.huutien113.extension.zalo.ads;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class FeedFilterHelper
{
    private static final int TYPE_ZALO_VIDEO = 78;

    private FeedFilterHelper()
    {
    }

    public static List filterFeedItems(List items)
    {
        if (items == null)
        {
            return null;
        }
        if (items.isEmpty() == true)
        {
            return items;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_FEED_ZALO_VIDEO, true) == false)
        {
            return items;
        }
        ArrayList<Object> filtered = new ArrayList<Object>(items.size());
        for (int i = 0; i < items.size(); i = i + 1)
        {
            Object item = items.get(i);
            int type = getItemType(item);
            if (type == TYPE_ZALO_VIDEO)
            {
                continue;
            }
            filtered.add(item);
        }
        return filtered;
    }

    private static int getItemType(Object item)
    {
        if (item == null)
        {
            return -1;
        }
        try
        {
            Field field = item.getClass().getField("c");
            return field.getInt(item);
        }
        catch (Throwable ignored)
        {
            return -1;
        }
    }
}
