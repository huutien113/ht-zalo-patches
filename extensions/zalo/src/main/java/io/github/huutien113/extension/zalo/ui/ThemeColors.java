package io.github.huutien113.extension.zalo.ui;

import android.app.Application;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;

import java.lang.reflect.Method;
import java.util.Locale;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;

public final class ThemeColors
{
    public static final String MONET = "monet";
    public static final String DEFAULT_ACCENT = "#0068FF";

    public static final String[] NAMES = {
        "Zalo blue", "Tím", "Xanh dương", "Xanh lá", "Cam", "Đỏ", "Hồng",
        "Teal", "Indigo", "Vàng", "Cyan", "Nâu", "Slate", "Monet", "Custom"
    };

    public static final String[] VALUES = {
        "#0068FF", "#6750A4", "#0061A4", "#386A20", "#8A4B00", "#A52A2A",
        "#A3005A", "#006A6A", "#4F5F90", "#725C00", "#006874", "#6F4A2B",
        "#53606B", MONET, ""
    };

    public static final int[] STOCK_BLUES = {
        0xFF0068FF, 0xFF2468D2, 0xFF005AE0, 0xFF0085FF, 0xFF8FBFFF, 0xFF1194FF
    };

    private static volatile long monetUpdatedAt = 0L;
    private static volatile int cachedMonet = 0;
    private static volatile Context cachedAppContext = null;

    private ThemeColors()
    {
    }

    public static Context getAppContext()
    {
        if (cachedAppContext != null)
        {
            return cachedAppContext;
        }
        Context bypassCtx = ZaloSignatureBypass.getAppContext();
        if (bypassCtx != null)
        {
            cachedAppContext = bypassCtx;
            return cachedAppContext;
        }
        try
        {
            Class<?> activityThreadClass = Class.forName("android.app.ActivityThread");
            Method currentApplicationMethod = activityThreadClass.getMethod("currentApplication");
            Object app = currentApplicationMethod.invoke(null);
            if ((app instanceof Application) == true)
            {
                cachedAppContext = (Context) app;
            }
        }
        catch (Throwable ignored)
        {
        }
        return cachedAppContext;
    }

    public static String getAccentColor()
    {
        String value = ZaloConfig.getString(ZaloConfig.KEY_ACCENT_COLOR, DEFAULT_ACCENT);
        if (value == null || value.isEmpty() == true)
        {
            return DEFAULT_ACCENT;
        }
        return value;
    }

    public static void setAccentColor(String value)
    {
        if (value == null || value.isEmpty() == true)
        {
            ZaloConfig.setString(ZaloConfig.KEY_ACCENT_COLOR, DEFAULT_ACCENT);
            return;
        }
        ZaloConfig.setString(ZaloConfig.KEY_ACCENT_COLOR, value);
    }

    public static boolean isDefaultAccent()
    {
        String value = getAccentColor();
        if (value == null || value.isEmpty() == true)
        {
            return true;
        }
        if (DEFAULT_ACCENT.equalsIgnoreCase(value) == true)
        {
            return true;
        }
        return false;
    }

    public static int getAccent(Context context)
    {
        String value = getAccentColor();
        if (MONET.equalsIgnoreCase(value) == true)
        {
            int monet = getMonetAccent(context);
            if (monet != 0)
            {
                return monet;
            }
            return 0xFF6750A4;
        }
        return parse(value, 0xFF0068FF);
    }

    public static int getMonetAccent(Context context)
    {
        long now = System.currentTimeMillis();
        if (cachedMonet != 0 && (now - monetUpdatedAt) < 300000L)
        {
            return cachedMonet;
        }
        int color = extractMonet(context);
        if (color != 0)
        {
            cachedMonet = color;
            monetUpdatedAt = now;
        }
        return color;
    }

    public static String currentLabel(Context context)
    {
        String value = getAccentColor();
        if (MONET.equalsIgnoreCase(value) == true)
        {
            if (ZaloStrings.isEnglish(context) == true)
            {
                return "Monet (dynamic)";
            }
            return "Monet (theo hình nền)";
        }
        for (int i = 0; i < VALUES.length; i = i + 1)
        {
            if (VALUES[i].equalsIgnoreCase(value) == true)
            {
                return NAMES[i] + " " + value.toUpperCase(Locale.US);
            }
        }
        if (ZaloStrings.isEnglish(context) == true)
        {
            return "Custom " + value.toUpperCase(Locale.US);
        }
        return "Tuỳ chỉnh " + value.toUpperCase(Locale.US);
    }

    public static int parse(String value, int fallback)
    {
        if (value == null || value.isEmpty() == true)
        {
            return fallback;
        }
        try
        {
            return Color.parseColor(value);
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    public static int withAlpha(int color, int alpha)
    {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int extractMonet(Context context)
    {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context == null)
        {
            return 0;
        }
        try
        {
            WallpaperManager manager = WallpaperManager.getInstance(context);
            int[] flags = { WallpaperManager.FLAG_SYSTEM, WallpaperManager.FLAG_LOCK };
            for (int f = 0; f < flags.length; f = f + 1)
            {
                WallpaperColors colors = manager.getWallpaperColors(flags[f]);
                if (colors == null)
                {
                    continue;
                }
                int best = 0;
                float bestScore = -1.0f;
                Color[] candidates = {
                    colors.getPrimaryColor(),
                    colors.getSecondaryColor(),
                    colors.getTertiaryColor()
                };
                for (int c = 0; c < candidates.length; c = c + 1)
                {
                    Color candidate = candidates[c];
                    if (candidate == null)
                    {
                        continue;
                    }
                    int argb = candidate.toArgb();
                    float[] hsv = new float[3];
                    Color.colorToHSV(argb, hsv);
                    float score = hsv[1] * 1.4f + hsv[2] * 0.6f;
                    if (score > bestScore)
                    {
                        bestScore = score;
                        best = argb;
                    }
                }
                if (best != 0)
                {
                    return best;
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return 0;
    }
}
