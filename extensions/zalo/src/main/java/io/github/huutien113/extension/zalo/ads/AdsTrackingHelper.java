package io.github.huutien113.extension.zalo.ads;

import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class AdsTrackingHelper
{
    private static final String FEED_ADS_CLASS = "com.zing.zalo.social.presentation.timeline.components.ads.FeedItemZInstantAds";
    private static final String COMPLEX_ADS_CLASS = "com.zing.zalo.shortvideo.domain.entity.ads.ComplexAds";
    private static final String EMPTY_ADS_RESPONSE = "{\"err\":0,\"data\":{\"items\":[],\"hasMore\":false,\"total\":0,\"lastId\":0,\"lastIndex\":0}}";

    private static final ThreadLocal<Integer> INFLATE_VIEW_TYPE = new ThreadLocal<Integer>();
    private static final ThreadLocal<View> TIMELINE_BIND_VIEW = new ThreadLocal<View>();
    private static final ThreadLocal<Object> VIDEO_DEEPLINK_ARG = new ThreadLocal<Object>();

    private static volatile boolean sZcloudBannerIdResolved = false;
    private static volatile int sZcloudBannerId = 0;

    private AdsTrackingHelper()
    {
    }

    public static void onInflateModuleEnter(int viewType)
    {
        INFLATE_VIEW_TYPE.set(Integer.valueOf(viewType));
    }

    public static void onInflateModuleExit(Object holder)
    {
        Integer viewTypeObj = INFLATE_VIEW_TYPE.get();
        INFLATE_VIEW_TYPE.remove();
        if (viewTypeObj == null || holder == null)
        {
            return;
        }
        int viewType = viewTypeObj.intValue();
        if (viewType == 2 || viewType == 3 || viewType == 25)
        {
            Class<?> cls = holder.getClass();
            while (cls != null && cls != Object.class)
            {
                Field[] fields = cls.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    if (Modifier.isStatic(field.getModifiers()) == true)
                    {
                        continue;
                    }
                    if (field.getType() == View.class)
                    {
                        try
                        {
                            field.setAccessible(true);
                            Object val = field.get(holder);
                            if ((val instanceof View) == true)
                            {
                                hideView((View) val);
                            }
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                }
                cls = cls.getSuperclass();
            }
        }
    }

    public static void onTimelineBindEnter(View view)
    {
        TIMELINE_BIND_VIEW.set(view);
    }

    public static void onTimelineBindExit()
    {
        View view = TIMELINE_BIND_VIEW.get();
        TIMELINE_BIND_VIEW.remove();
        if (view != null && FEED_ADS_CLASS.equals(view.getClass().getName()) == true)
        {
            hideView(view);
        }
    }

    public static void hideZcloudBanner(View root)
    {
        if (root == null)
        {
            return;
        }
        int bannerId = sZcloudBannerId;
        if (sZcloudBannerIdResolved == false)
        {
            try
            {
                Context ctx = root.getContext();
                Resources res = root.getResources();
                if (ctx != null && res != null)
                {
                    bannerId = res.getIdentifier("fixed_banner_container", "id", ctx.getPackageName());
                    sZcloudBannerId = bannerId;
                    sZcloudBannerIdResolved = true;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        if (bannerId > 0)
        {
            View banner = root.findViewById(bannerId);
            if (banner != null)
            {
                hideView(banner);
            }
        }
    }

    public static void hideView(View view)
    {
        if (view == null)
        {
            return;
        }
        view.setVisibility(View.GONE);
        view.setMinimumHeight(0);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp == null)
        {
            return;
        }
        lp.height = 0;
        if (lp.width <= 0)
        {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        }
        view.setLayoutParams(lp);
    }

    public static String filterServiceMapPath(String value)
    {
        SettingsRegistry.ensureRegistered();
        if (value == null)
        {
            return null;
        }
        if (SettingsRegistry.isPatchEnabled("hide_ads") == true)
        {
            if (value.contains("/zpads/") == true || value.contains("/group/ads") == true)
            {
                return "";
            }
        }
        if (SettingsRegistry.isPatchEnabled("disable_tracking") == true)
        {
            if (value.contains("/api/qos/") == true
                || value.contains("/uploadservicepublic") == true
                || value.contains("/zalocloudqos") == true
                || value.contains("/qos/uploadcalllog") == true)
            {
                return "";
            }
        }
        return value;
    }

    public static void onVideoDeeplinkEnter(Object arg0)
    {
        VIDEO_DEEPLINK_ARG.set(arg0);
    }

    public static Object onVideoDeeplinkExit(Object result)
    {
        Object arg0 = VIDEO_DEEPLINK_ARG.get();
        VIDEO_DEEPLINK_ARG.remove();
        if (arg0 != null && COMPLEX_ADS_CLASS.equals(arg0.getClass().getName()) == true)
        {
            return null;
        }
        if (result != null && COMPLEX_ADS_CLASS.equals(result.getClass().getName()) == true)
        {
            return null;
        }
        return result;
    }

    public static boolean interceptVideoZinstant(Object req, Object callback)
    {
        if (req == null)
        {
            return false;
        }
        String url = null;
        Class<?> cls = req.getClass();
        while (cls != null && cls != Object.class)
        {
            Field[] fields = cls.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (field.getType() != String.class || Modifier.isStatic(field.getModifiers()) == true)
                {
                    continue;
                }
                try
                {
                    field.setAccessible(true);
                    Object val = field.get(req);
                    if ((val instanceof String) == true && ((String) val).contains("http") == true)
                    {
                        url = (String) val;
                        break;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            if (url != null)
            {
                break;
            }
            cls = cls.getSuperclass();
        }
        if (url == null || url.contains("/vsocial/ads/") == false)
        {
            return false;
        }
        if (callback != null)
        {
            try
            {
                Method onSuccess = callback.getClass().getMethod("onSuccess", String.class);
                onSuccess.setAccessible(true);
                onSuccess.invoke(callback, EMPTY_ADS_RESPONSE);
            }
            catch (Throwable ignored)
            {
            }
        }
        return true;
    }

    public static boolean shouldBlockTrackingServiceEnum(Object enumObj)
    {
        if ((enumObj instanceof Enum) == true)
        {
            String name = ((Enum<?>) enumObj).name();
            if ("ZALO_LOG".equals(name) == true
                || "QOS_TRK_INSTALL_ZALO_APP_S".equals(name) == true
                || "QOS_TALK_S".equals(name) == true)
            {
                return true;
            }
        }
        return false;
    }

    public static boolean isTrackingV3Runnable(Object self)
    {
        if (self == null)
        {
            return false;
        }
        Field[] fields = self.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            if (Modifier.isStatic(field.getModifiers()) == true)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                Object val = field.get(self);
                if (val != null && String.valueOf(val).contains("/tracking-v3") == true)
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
}
