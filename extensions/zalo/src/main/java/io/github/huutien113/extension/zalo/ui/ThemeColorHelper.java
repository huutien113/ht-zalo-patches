package io.github.huutien113.extension.zalo.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class ThemeColorHelper
{
    private static final int AMOLED_BLACK = 0xFF000000;
    private static final int AMOLED_RAISED = 0xFF0A0A0A;
    private static final int AMOLED_SEPARATOR = 0xFF343434;
    private static final int AMOLED_BAR = 0xFF000000;
    private static final int NOT_SURFACE = -1;
    private static final String FILTER_BAR_TAG = "zm_inbox_filter_bar";
    private static final long SWEEP_DEBOUNCE_MS = 150L;

    private static final Set<String> BLACK_ATTRS = new HashSet<String>();
    private static final Set<String> RAISED_ATTRS = new HashSet<String>();
    private static final Set<String> SEPARATOR_ATTRS = new HashSet<String>();
    private static final Set<String> BAR_ATTRS = new HashSet<String>();
    private static final Set<String> DARK_SURFACE_COLORS = new HashSet<String>();
    private static final Set<String> DARK_SEPARATOR_COLORS = new HashSet<String>();

    private static final Map<Integer, Integer> SURFACE_COLOR_VALUES = new HashMap<Integer, Integer>();
    private static final WeakHashMap<TypedArray, int[]> STYLED_ATTRS = new WeakHashMap<TypedArray, int[]>();
    private static final WeakHashMap<View, Long> LAST_SWEEP_MS = new WeakHashMap<View, Long>();
    private static final Map<Integer, Integer> ATTR_COLOR_CACHE = new HashMap<Integer, Integer>();
    private static final ThreadLocal<Boolean> TL_KEEP_ORIGINAL = new ThreadLocal<Boolean>();

    private static volatile boolean lifecycleInstalled = false;
    private static volatile boolean amoledConfigSnapshotted = false;
    private static volatile boolean amoledEnabledAtLaunch = false;
    private static volatile boolean zomBgFieldResolved = false;
    private static Field zomBgColorField;
    private static Method cslGetColors;
    private static Method cslGetStates;

    static
    {
        initAttrSets();
        initColorSets();
        initSurfaceColorValues();
    }

    private ThemeColorHelper()
    {
    }

    public static int getDarkModeInt()
    {
        return 0;
    }

    public static boolean isDark()
    {
        if (getDarkModeInt() != 0)
        {
            return true;
        }
        return false;
    }

    private static boolean isAmoledActive()
    {
        boolean enabled;
        if (amoledConfigSnapshotted == true)
        {
            enabled = amoledEnabledAtLaunch;
        }
        else
        {
            enabled = ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_AMOLED_THEME, false);
        }
        if (enabled == false)
        {
            return false;
        }
        if (isDark() == false)
        {
            return false;
        }
        return true;
    }

    private static void initAttrSets()
    {
        BLACK_ATTRS.add("PrimaryBackgroundColor");
        BLACK_ATTRS.add("SecondaryBackgroundColor");
        BLACK_ATTRS.add("BottomNav");
        BLACK_ATTRS.add("TabBackgroundColor");
        BLACK_ATTRS.add("ChatBarBackgroundColor");
        BLACK_ATTRS.add("FooterBackgroundColor");
        BLACK_ATTRS.add("ProfilePrimaryBackgroundColor");
        BLACK_ATTRS.add("ProfileSecondaryBackgroundColor");
        BLACK_ATTRS.add("TimelinePrimaryBackgroundColor");
        BLACK_ATTRS.add("TimelineSecondaryBackgroundColor");
        BLACK_ATTRS.add("PopupBackgroundColor");
        BLACK_ATTRS.add("list_item_background");
        BLACK_ATTRS.add("HeaderStartColor");
        BLACK_ATTRS.add("HeaderEndColor");
        BLACK_ATTRS.add("ProfileBackgroundColor");
        BLACK_ATTRS.add("ProfileUserInfoBackgroundColor");
        BLACK_ATTRS.add("ProfileSectionPhotoPrimaryBackgroundColor");
        BLACK_ATTRS.add("StoryPrimaryBackgroundColor");
        BLACK_ATTRS.add("SearchBackgroundColor");
        BLACK_ATTRS.add("GalleryPickerViewBackgroundColor");
        BLACK_ATTRS.add("ChatFooterBackgroundNormal");
        BLACK_ATTRS.add("social_timeline_background_color_content_centric");
        BLACK_ATTRS.add("header_blue_container");
        BLACK_ATTRS.add("header_white_container");
        BLACK_ATTRS.add("layer_background");
        BLACK_ATTRS.add("layer_background_subtle");
        BLACK_ATTRS.add("bgCSC_Background");
        BLACK_ATTRS.add("CSCPrimaryBackground");
        BLACK_ATTRS.add("bottom_navigation_bg");
        BLACK_ATTRS.add("bottom_navigation_container");
        BLACK_ATTRS.add("HeaderFormColor");
        BLACK_ATTRS.add("ProfileHeaderSolidColor");
        BLACK_ATTRS.add("ItemBackgroundPinChat");
        BLACK_ATTRS.add("bg_feed_link");

        RAISED_ATTRS.add("layer_container");
        RAISED_ATTRS.add("popover_container");
        RAISED_ATTRS.add("popover_container_alt");
        RAISED_ATTRS.add("CSCSecondaryBackground");

        SEPARATOR_ATTRS.add("ItemSeparatorColor");
        SEPARATOR_ATTRS.add("ItemSeparatorColorCall");
        SEPARATOR_ATTRS.add("PopupBackgroundShadowColor");
        SEPARATOR_ATTRS.add("FooterTopLineColor");
        SEPARATOR_ATTRS.add("TabBottomLineColor");
        SEPARATOR_ATTRS.add("ProfileLineColor");
        SEPARATOR_ATTRS.add("HeaderFormBottomLineColor");
    }

    private static void initColorSets()
    {
        DARK_SURFACE_COLORS.add("Dark_PrimaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_SecondaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_BottomNav");
        DARK_SURFACE_COLORS.add("Dark_TabBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_ChatBarBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_FooterBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_ProfilePrimaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_ProfileSecondaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_TimelinePrimaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_TimelineSecondaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_PopupBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_HeaderStartColor");
        DARK_SURFACE_COLORS.add("Dark_HeaderEndColor");
        DARK_SURFACE_COLORS.add("Dark_StoryPrimaryBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_SearchBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_GalleryPickerViewBackgroundColor");
        DARK_SURFACE_COLORS.add("Dark_ChatFooterBackgroundNormal");
        DARK_SURFACE_COLORS.add("Dark_CSCPrimaryBackground");
        DARK_SURFACE_COLORS.add("Dark_HeaderFormColor");
        DARK_SURFACE_COLORS.add("Dark_ProfileHeaderSolidColor");
        DARK_SURFACE_COLORS.add("Dark_ItemBackgroundPinChat");
        DARK_SURFACE_COLORS.add("Dark_bg_feed_link");
        DARK_SURFACE_COLORS.add("Dark_CSCSecondaryBackground");
        DARK_SURFACE_COLORS.add("design_dark_default_color_background");
        DARK_SURFACE_COLORS.add("design_dark_default_color_surface");

        DARK_SEPARATOR_COLORS.add("Dark_ItemSeparatorColor");
        DARK_SEPARATOR_COLORS.add("Dark_ItemSeparatorColorAlpha65");
        DARK_SEPARATOR_COLORS.add("Dark_ItemSeparatorColorCall");
        DARK_SEPARATOR_COLORS.add("Dark_PopupBackgroundShadowColor");
        DARK_SEPARATOR_COLORS.add("Dark_FooterTopLineColor");
        DARK_SEPARATOR_COLORS.add("Dark_TabBottomLineColor");
        DARK_SEPARATOR_COLORS.add("Dark_ProfileLineColor");
        DARK_SEPARATOR_COLORS.add("Dark_HeaderFormBottomLineColor");
    }

    private static void initSurfaceColorValues()
    {
        map(0xFF171717, AMOLED_BLACK);
        map(0xFF0D0D0D, AMOLED_BLACK);
        map(0xFF121212, AMOLED_BLACK);
        map(0xFF191919, AMOLED_BLACK);
        map(0xFF1E1E1E, AMOLED_BLACK);
        map(0xFF212121, AMOLED_BLACK);
        map(0xFF111111, AMOLED_BLACK);
        map(0xFF1A1A1A, AMOLED_BLACK);
        map(0xB8000000, AMOLED_BAR);
        map(0xFF1C1C1C, AMOLED_BLACK);
        map(0xFF1C1C1D, AMOLED_BLACK);
        map(0xFF222222, AMOLED_BLACK);
        map(0xFF232323, AMOLED_BLACK);
        map(0xFF242424, AMOLED_BLACK);
        map(0xFF252627, AMOLED_BLACK);
        map(0xFF262626, AMOLED_BLACK);
        map(0xFF141415, AMOLED_BLACK);
        map(0xFF2C2C2C, AMOLED_RAISED);
        map(0xFF2E2E2E, AMOLED_RAISED);
        map(0xFF303030, AMOLED_RAISED);
        map(0xFF3D3D3D, AMOLED_RAISED);
        map(0xFF2F2F2F, AMOLED_RAISED);
        map(0xFF292D31, AMOLED_RAISED);
        map(0xFF333333, AMOLED_RAISED);
        map(0xFF383838, AMOLED_SEPARATOR);
        map(0xFF3A3A3A, AMOLED_SEPARATOR);
        map(0xFF444444, AMOLED_SEPARATOR);
    }

    private static void map(int from, int to)
    {
        SURFACE_COLOR_VALUES.put(Integer.valueOf(from), Integer.valueOf(to));
    }

    private static Integer remap(int color)
    {
        return SURFACE_COLOR_VALUES.get(Integer.valueOf(color));
    }

    private static int remapAccent(Context context, int color)
    {
        if (ThemeColors.isDefaultAccent() == true)
        {
            return color;
        }
        int[] blues = ThemeColors.STOCK_BLUES;
        for (int i = 0; i < blues.length; i = i + 1)
        {
            if (color == blues[i])
            {
                Context target = context;
                if (target == null)
                {
                    target = ThemeColors.getAppContext();
                }
                return ThemeColors.getAccent(target);
            }
        }
        return color;
    }

    private static String safeName(Resources res, int id)
    {
        if (res == null || id == 0)
        {
            return "";
        }
        try
        {
            return res.getResourceEntryName(id);
        }
        catch (Throwable ignored)
        {
        }
        return "";
    }

    private static final class AmoledBarStateDrawable extends StateListDrawable
    {
    }

    private static Drawable createPressedBarDrawable()
    {
        AmoledBarStateDrawable stateList = new AmoledBarStateDrawable();
        stateList.addState(new int[] { android.R.attr.state_pressed }, new ColorDrawable(0xFF0A2B4E));
        stateList.addState(new int[] { android.R.attr.state_focused }, new ColorDrawable(0xFF0A2B4E));
        stateList.addState(new int[] {}, new ColorDrawable(AMOLED_BAR));
        return stateList;
    }

    private static boolean isContentBarView(String name)
    {
        if (name == null)
        {
            return false;
        }
        if (name.contains("SettingItemNewView") == true)
        {
            return true;
        }
        if (name.contains("ListItemSetting") == true)
        {
            return true;
        }
        if (name.contains("ZinstantTabMeItem") == true)
        {
            return true;
        }
        return false;
    }

    private static boolean isNavBarView(String name)
    {
        if (name == null)
        {
            return false;
        }
        if (name.contains("TabBar") == true)
        {
            return true;
        }
        if (name.contains("NavigationBar") == true)
        {
            return true;
        }
        if (name.contains("NavBar") == true)
        {
            return true;
        }
        if (name.contains("BottomNav") == true)
        {
            return true;
        }
        if (name.contains("ZiaTab") == true)
        {
            return true;
        }
        return false;
    }

    private static boolean keepOriginal(String name)
    {
        if (name == null)
        {
            return false;
        }
        if (name.contains("BubbleChat") == true)
        {
            return true;
        }
        if (name.contains("ChatBubble") == true)
        {
            return true;
        }
        if (name.contains("TextColor") == true)
        {
            return true;
        }
        if (name.contains("IconColor") == true)
        {
            return true;
        }
        if (name.contains("IconTint") == true)
        {
            return true;
        }
        return false;
    }

    private static boolean keepOriginal(TypedArray ta, int index)
    {
        int[] attrs;
        synchronized (STYLED_ATTRS)
        {
            attrs = STYLED_ATTRS.get(ta);
        }
        if (attrs == null || index < 0 || index >= attrs.length)
        {
            return false;
        }
        String attrName = safeName(ta.getResources(), attrs[index]);
        return keepOriginal(attrName);
    }

    private static Integer namedColor(TypedArray ta, int index)
    {
        int[] attrs;
        synchronized (STYLED_ATTRS)
        {
            attrs = STYLED_ATTRS.get(ta);
        }
        if (attrs == null || index < 0 || index >= attrs.length)
        {
            return null;
        }
        return amoledColor(ta.getResources(), attrs[index]);
    }

    private static Integer amoledColor(Resources res, int attrId)
    {
        if (res == null || attrId == 0)
        {
            return null;
        }
        Integer cached;
        synchronized (ATTR_COLOR_CACHE)
        {
            cached = ATTR_COLOR_CACHE.get(Integer.valueOf(attrId));
        }
        if (cached != null)
        {
            if (cached.intValue() == NOT_SURFACE)
            {
                return null;
            }
            return cached;
        }
        Integer color = null;
        try
        {
            String typeName = res.getResourceTypeName(attrId);
            if ("attr".equals(typeName) == true)
            {
                String name = res.getResourceEntryName(attrId);
                if (BLACK_ATTRS.contains(name) == true)
                {
                    color = Integer.valueOf(AMOLED_BLACK);
                }
                else if (RAISED_ATTRS.contains(name) == true)
                {
                    color = Integer.valueOf(AMOLED_RAISED);
                }
                else if (SEPARATOR_ATTRS.contains(name) == true)
                {
                    color = Integer.valueOf(AMOLED_SEPARATOR);
                }
                else if (BAR_ATTRS.contains(name) == true)
                {
                    color = Integer.valueOf(AMOLED_BAR);
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        int cacheValue;
        if (color == null)
        {
            cacheValue = NOT_SURFACE;
        }
        else
        {
            cacheValue = color.intValue();
        }
        synchronized (ATTR_COLOR_CACHE)
        {
            ATTR_COLOR_CACHE.put(Integer.valueOf(attrId), Integer.valueOf(cacheValue));
        }
        return color;
    }

    @SuppressWarnings("JavaReflectionMemberAccess")
    @SuppressLint("DiscouragedPrivateApi")
    private static ColorStateList remapColorStateList(ColorStateList csl)
    {
        if (csl == null)
        {
            return null;
        }
        try
        {
            if (cslGetColors == null)
            {
                cslGetColors = ColorStateList.class.getDeclaredMethod("getColors");
                cslGetStates = ColorStateList.class.getDeclaredMethod("getStates");
                cslGetColors.setAccessible(true);
                cslGetStates.setAccessible(true);
            }
            Object rawObj = cslGetColors.invoke(csl);
            if ((rawObj instanceof int[]) == false)
            {
                return csl;
            }
            int[] rawColors = (int[]) rawObj;
            int[] colors = rawColors.clone();
            boolean changed = false;
            for (int i = 0; i < colors.length; i = i + 1)
            {
                Integer mapped = remap(colors[i]);
                if (mapped == null)
                {
                    continue;
                }
                colors[i] = mapped.intValue();
                changed = true;
            }
            if (changed == true)
            {
                int[][] states = (int[][]) cslGetStates.invoke(csl);
                return new ColorStateList(states, colors);
            }
            return csl;
        }
        catch (Throwable ignored)
        {
        }
        return csl;
    }

    private static Integer resolveAmoledResourceColor(Resources res, int resId)
    {
        if (res == null || resId == 0 || isAmoledActive() == false)
        {
            return null;
        }
        try
        {
            String name = res.getResourceEntryName(resId);
            if (keepOriginal(name) == true)
            {
                return null;
            }
            if ("Dark_hightlight_setting".equals(name) == true)
            {
                return Integer.valueOf(AMOLED_BAR);
            }
            if (DARK_SEPARATOR_COLORS.contains(name) == true)
            {
                return Integer.valueOf(AMOLED_SEPARATOR);
            }
            if (DARK_SURFACE_COLORS.contains(name) == true)
            {
                return Integer.valueOf(AMOLED_BLACK);
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    public static Integer onThemedColorEnter(Context ctx, int attrId)
    {
        TL_KEEP_ORIGINAL.remove();
        if (isAmoledActive() == false || ctx == null)
        {
            return null;
        }
        Resources res = ctx.getResources();
        if (res == null)
        {
            return null;
        }
        String entryName = safeName(res, attrId);
        if (keepOriginal(entryName) == true)
        {
            TL_KEEP_ORIGINAL.set(Boolean.TRUE);
            return null;
        }
        return amoledColor(res, attrId);
    }

    public static int onThemedColorExit(int color)
    {
        Boolean keep = TL_KEEP_ORIGINAL.get();
        TL_KEEP_ORIGINAL.remove();
        int result = color;
        if ((keep == null || keep.booleanValue() == false) && isAmoledActive() == true)
        {
            Integer mapped = remap(result);
            if (mapped != null)
            {
                result = mapped.intValue();
            }
        }
        return remapAccent(ThemeColors.getAppContext(), result);
    }

    public static int getColor(Resources res, int id)
    {
        if (res == null)
        {
            return 0;
        }
        Integer amoled = resolveAmoledResourceColor(res, id);
        if (amoled != null)
        {
            return amoled.intValue();
        }
        int color = res.getColor(id);
        return remapAccent(ThemeColors.getAppContext(), color);
    }

    public static int getColor(Resources res, int id, Resources.Theme theme)
    {
        if (res == null)
        {
            return 0;
        }
        Integer amoled = resolveAmoledResourceColor(res, id);
        if (amoled != null)
        {
            return amoled.intValue();
        }
        int color = res.getColor(id, theme);
        return remapAccent(ThemeColors.getAppContext(), color);
    }

    public static int getColor(Context ctx, int id)
    {
        if (ctx == null)
        {
            return 0;
        }
        Integer amoled = resolveAmoledResourceColor(ctx.getResources(), id);
        if (amoled != null)
        {
            return amoled.intValue();
        }
        int color = ctx.getColor(id);
        return remapAccent(ctx, color);
    }

    public static Drawable getDrawable(Resources res, int id)
    {
        if (res == null)
        {
            return null;
        }
        Drawable d = res.getDrawable(id);
        if (d != null && isAmoledActive() == true)
        {
            return remapDrawable(d, 0);
        }
        return d;
    }

    public static Drawable getDrawable(Resources res, int id, Resources.Theme theme)
    {
        if (res == null)
        {
            return null;
        }
        Drawable d = res.getDrawable(id, theme);
        if (d != null && isAmoledActive() == true)
        {
            return remapDrawable(d, 0);
        }
        return d;
    }

    public static Drawable getDrawable(Context ctx, int id)
    {
        if (ctx == null)
        {
            return null;
        }
        Drawable d = ctx.getDrawable(id);
        if (d != null && isAmoledActive() == true)
        {
            return remapDrawable(d, 0);
        }
        return d;
    }

    public static void onZomBackgroundUpdated(Object bg)
    {
        if (bg == null || isAmoledActive() == false)
        {
            return;
        }
        try
        {
            if (zomBgFieldResolved == false)
            {
                Field f = bg.getClass().getDeclaredField("mColor");
                f.setAccessible(true);
                zomBgColorField = f;
                zomBgFieldResolved = true;
            }
            if (zomBgColorField == null)
            {
                return;
            }
            int color = zomBgColorField.getInt(bg);
            Integer mapped = remap(color);
            if (mapped != null && mapped.intValue() != color)
            {
                zomBgColorField.setInt(bg, mapped.intValue());
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static int typedArrayGetColor(TypedArray ta, int index, int defValue)
    {
        if (ta == null)
        {
            return defValue;
        }
        if (isAmoledActive() == false)
        {
            return ta.getColor(index, defValue);
        }
        if (keepOriginal(ta, index) == true)
        {
            return ta.getColor(index, defValue);
        }
        Integer byName = namedColor(ta, index);
        if (byName != null)
        {
            return byName.intValue();
        }
        int result = ta.getColor(index, defValue);
        Integer mapped = remap(result);
        if (mapped != null)
        {
            return mapped.intValue();
        }
        return result;
    }

    public static ColorStateList typedArrayGetColorStateList(TypedArray ta, int index)
    {
        if (ta == null)
        {
            return null;
        }
        ColorStateList result = ta.getColorStateList(index);
        if (isAmoledActive() == false || result == null)
        {
            return result;
        }
        return remapColorStateList(result);
    }

    public static boolean resolveAttribute(Resources.Theme theme, int resid, TypedValue outValue, boolean resolveRefs)
    {
        if (theme == null)
        {
            return false;
        }
        if (isAmoledActive() == true && outValue != null)
        {
            Integer color = amoledColor(theme.getResources(), resid);
            if (color != null)
            {
                outValue.type = TypedValue.TYPE_INT_COLOR_ARGB8;
                outValue.data = color.intValue();
                return true;
            }
        }
        return theme.resolveAttribute(resid, outValue, resolveRefs);
    }

    private static void trackStyledAttrs(TypedArray ta, int[] attrs)
    {
        if (ta == null || attrs == null)
        {
            return;
        }
        synchronized (STYLED_ATTRS)
        {
            STYLED_ATTRS.put(ta, attrs);
        }
    }

    public static void typedArrayRecycle(TypedArray ta)
    {
        if (ta == null)
        {
            return;
        }
        synchronized (STYLED_ATTRS)
        {
            STYLED_ATTRS.remove(ta);
        }
        ta.recycle();
    }

    public static TypedArray obtainStyledAttributes(Resources.Theme theme, int[] attrs)
    {
        if (theme == null)
        {
            return null;
        }
        TypedArray ta = theme.obtainStyledAttributes(attrs);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static TypedArray obtainStyledAttributes(Resources.Theme theme, int resid, int[] attrs)
    {
        if (theme == null)
        {
            return null;
        }
        TypedArray ta = theme.obtainStyledAttributes(resid, attrs);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static TypedArray obtainStyledAttributes(Resources.Theme theme, AttributeSet set, int[] attrs, int defStyleAttr, int defStyleRes)
    {
        if (theme == null)
        {
            return null;
        }
        TypedArray ta = theme.obtainStyledAttributes(set, attrs, defStyleAttr, defStyleRes);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static TypedArray obtainStyledAttributes(Context ctx, int[] attrs)
    {
        if (ctx == null)
        {
            return null;
        }
        TypedArray ta = ctx.obtainStyledAttributes(attrs);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static TypedArray obtainStyledAttributes(Context ctx, int resid, int[] attrs)
    {
        if (ctx == null)
        {
            return null;
        }
        TypedArray ta = ctx.obtainStyledAttributes(resid, attrs);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static TypedArray obtainStyledAttributes(Context ctx, AttributeSet set, int[] attrs)
    {
        if (ctx == null)
        {
            return null;
        }
        TypedArray ta = ctx.obtainStyledAttributes(set, attrs);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static TypedArray obtainStyledAttributes(Context ctx, AttributeSet set, int[] attrs, int defStyleAttr, int defStyleRes)
    {
        if (ctx == null)
        {
            return null;
        }
        TypedArray ta = ctx.obtainStyledAttributes(set, attrs, defStyleAttr, defStyleRes);
        trackStyledAttrs(ta, attrs);
        return ta;
    }

    public static void setBackgroundColor(View view, int color)
    {
        if (view == null)
        {
            return;
        }
        int targetColor = color;
        if (isAmoledActive() == true)
        {
            String viewName = view.getClass().getName();
            if (isNavBarView(viewName) == true)
            {
                targetColor = AMOLED_BLACK;
            }
            else
            {
                Integer mapped = remap(color);
                if (mapped != null)
                {
                    targetColor = mapped.intValue();
                }
            }
        }
        view.setBackgroundColor(targetColor);
    }

    public static void setBackground(View view, Drawable drawable)
    {
        if (view == null)
        {
            return;
        }
        view.setBackground(drawable);
        if (isAmoledActive() == false)
        {
            return;
        }
        if ((drawable instanceof AmoledBarStateDrawable) == true)
        {
            return;
        }
        String viewName = view.getClass().getName();
        if (isNavBarView(viewName) == true)
        {
            view.setBackgroundColor(AMOLED_BLACK);
        }
        else if (isContentBarView(viewName) == true)
        {
            view.setBackground(createPressedBarDrawable());
        }
        else if (viewName.endsWith("RobotoTextView") == true && ((drawable instanceof StateListDrawable) == true || (drawable instanceof GradientDrawable) == true))
        {
            view.setBackgroundColor(AMOLED_BAR);
        }
        else
        {
            remapViewBackground(view);
        }
    }

    public static void setBackgroundResource(View view, int resid)
    {
        if (view == null)
        {
            return;
        }
        if (isAmoledActive() == false)
        {
            view.setBackgroundResource(resid);
            return;
        }
        String viewName = view.getClass().getName();
        String resName = "0";
        if (resid != 0)
        {
            resName = safeName(view.getResources(), resid);
        }
        view.setBackgroundResource(resid);
        if (isNavBarView(viewName) == true || resName.contains("nav_bar") == true || resName.contains("bottom_navigation") == true)
        {
            view.setBackgroundColor(AMOLED_BLACK);
        }
    }

    public static void gradientSetColor(GradientDrawable drawable, int argb)
    {
        if (drawable == null)
        {
            return;
        }
        int target = argb;
        if (isAmoledActive() == true)
        {
            Integer mapped = remap(argb);
            if (mapped != null)
            {
                target = mapped.intValue();
            }
        }
        drawable.setColor(target);
    }

    public static void colorDrawableSetColor(ColorDrawable drawable, int color)
    {
        if (drawable == null)
        {
            return;
        }
        int target = color;
        if (isAmoledActive() == true)
        {
            Integer mapped = remap(color);
            if (mapped != null)
            {
                target = mapped.intValue();
            }
        }
        drawable.setColor(target);
    }

    public static void install(Object appObj)
    {
        if (lifecycleInstalled == true)
        {
            return;
        }
        if ((appObj instanceof Application) == false)
        {
            return;
        }
        lifecycleInstalled = true;
        Application app = (Application) appObj;
        amoledEnabledAtLaunch = ZaloConfig.getBoolean(app, ZaloConfig.KEY_ENABLE_AMOLED_THEME, false);
        amoledConfigSnapshotted = true;
        if (amoledEnabledAtLaunch == false)
        {
            return;
        }
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks()
        {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState)
            {
            }

            @Override
            public void onActivityStarted(Activity activity)
            {
            }

            @Override
            public void onActivityResumed(Activity activity)
            {
                attachGlobalLayoutListener(activity);
                applyAmoledToActivity(activity);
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
            }
        });
    }

    private static void attachGlobalLayoutListener(Activity activity)
    {
        if (activity == null)
        {
            return;
        }
        Window window = activity.getWindow();
        if (window == null)
        {
            return;
        }
        final View decor = window.getDecorView();
        if (decor == null)
        {
            return;
        }
        if (LAST_SWEEP_MS.containsKey(decor) == true)
        {
            return;
        }
        LAST_SWEEP_MS.put(decor, Long.valueOf(0L));
        ViewTreeObserver observer = decor.getViewTreeObserver();
        if (observer == null || observer.isAlive() == false)
        {
            return;
        }
        final WeakReference<Activity> activityRef = new WeakReference<Activity>(activity);
        observer.addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener()
        {
            @Override
            public void onGlobalLayout()
            {
                if (isAmoledActive() == false)
                {
                    return;
                }
                long now = SystemClock.uptimeMillis();
                Long prev = LAST_SWEEP_MS.get(decor);
                if (prev != null && now - prev.longValue() < SWEEP_DEBOUNCE_MS)
                {
                    return;
                }
                LAST_SWEEP_MS.put(decor, Long.valueOf(now));
                Activity target = activityRef.get();
                if (target != null)
                {
                    applyAmoledToActivity(target);
                }
            }
        });
    }

    private static void applyAmoledToActivity(Activity activity)
    {
        if (activity == null || isAmoledActive() == false)
        {
            return;
        }
        try
        {
            Window window = activity.getWindow();
            if (window == null)
            {
                return;
            }
            int statusColor = window.getStatusBarColor();
            Integer mappedStatus = remap(statusColor);
            if (mappedStatus != null && mappedStatus.intValue() != statusColor)
            {
                window.setStatusBarColor(mappedStatus.intValue());
            }
            int navColor = window.getNavigationBarColor();
            Integer mappedNav = remap(navColor);
            if (mappedNav != null && mappedNav.intValue() != navColor)
            {
                window.setNavigationBarColor(mappedNav.intValue());
            }
            View decor = window.getDecorView();
            if (decor == null)
            {
                return;
            }
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(decor);
            while (stack.isEmpty() == false)
            {
                int lastIdx = stack.size() - 1;
                View current = stack.remove(lastIdx);
                if (current == null)
                {
                    continue;
                }
                String viewName = current.getClass().getName();
                if (viewName.contains("BubbleChat") == true || viewName.contains("ChatBubble") == true)
                {
                    continue;
                }
                Object tag = current.getTag();
                if (FILTER_BAR_TAG.equals(tag) == true)
                {
                    Drawable barBg = current.getBackground();
                    if ((barBg instanceof ColorDrawable) == true)
                    {
                        int barColor = ((ColorDrawable) barBg).getColor();
                        if (barColor != AMOLED_BLACK)
                        {
                            current.setBackgroundColor(AMOLED_BLACK);
                        }
                    }
                    continue;
                }
                if (isNavBarView(viewName) == true)
                {
                    Drawable navBg = current.getBackground();
                    if ((navBg instanceof ColorDrawable) == false || ((ColorDrawable) navBg).getColor() != AMOLED_BLACK)
                    {
                        current.setBackgroundColor(AMOLED_BLACK);
                    }
                }
                else if (isContentBarView(viewName) == true)
                {
                    Drawable contentBg = current.getBackground();
                    if ((contentBg instanceof AmoledBarStateDrawable) == false)
                    {
                        current.setBackground(createPressedBarDrawable());
                    }
                }
                else
                {
                    remapViewBackground(current);
                }
                if ((current instanceof ViewGroup) == true)
                {
                    ViewGroup group = (ViewGroup) current;
                    int childCount = group.getChildCount();
                    for (int i = 0; i < childCount; i = i + 1)
                    {
                        View child = group.getChildAt(i);
                        if (child != null)
                        {
                            stack.add(child);
                        }
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void remapViewBackground(View view)
    {
        Drawable bg = view.getBackground();
        if (bg == null)
        {
            return;
        }
        if ((bg instanceof AmoledBarStateDrawable) == true)
        {
            return;
        }
        if (needsRemap(bg, 0) == false)
        {
            return;
        }
        if ((bg instanceof ColorDrawable) == true)
        {
            int c = ((ColorDrawable) bg).getColor();
            Integer m = remap(c);
            if (m != null && m.intValue() != c)
            {
                view.setBackgroundColor(m.intValue());
            }
            return;
        }
        Drawable remapped = remapDrawable(bg, 0);
        if (remapped != bg)
        {
            view.setBackground(remapped);
        }
        else
        {
            view.invalidate();
        }
    }

    private static boolean needsRemap(Drawable bg, int depth)
    {
        if (bg == null || depth > 6)
        {
            return false;
        }
        if ((bg instanceof AmoledBarStateDrawable) == true)
        {
            return false;
        }
        if ((bg instanceof ColorDrawable) == true)
        {
            int c = ((ColorDrawable) bg).getColor();
            Integer m = remap(c);
            if (m != null && m.intValue() != c)
            {
                return true;
            }
            return false;
        }
        if ((bg instanceof GradientDrawable) == true)
        {
            if (Build.VERSION.SDK_INT >= 24)
            {
                GradientDrawable gd = (GradientDrawable) bg;
                ColorStateList csl = gd.getColor();
                if (csl != null)
                {
                    int c = csl.getDefaultColor();
                    Integer m = remap(c);
                    if (m != null && m.intValue() != c)
                    {
                        return true;
                    }
                }
                int[] colors = gd.getColors();
                if (colors != null)
                {
                    for (int i = 0; i < colors.length; i = i + 1)
                    {
                        Integer m = remap(colors[i]);
                        if (m != null && m.intValue() != colors[i])
                        {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
        if ((bg instanceof ShapeDrawable) == true)
        {
            int c = ((ShapeDrawable) bg).getPaint().getColor();
            Integer m = remap(c);
            if (m != null && m.intValue() != c)
            {
                return true;
            }
            return false;
        }
        if (Build.VERSION.SDK_INT >= 23 && (bg instanceof DrawableWrapper) == true)
        {
            Drawable inner = ((DrawableWrapper) bg).getDrawable();
            if (inner != null && needsRemap(inner, depth + 1) == true)
            {
                return true;
            }
            return false;
        }
        if ((bg instanceof LayerDrawable) == true)
        {
            LayerDrawable ld = (LayerDrawable) bg;
            int count = ld.getNumberOfLayers();
            for (int i = 0; i < count; i = i + 1)
            {
                Drawable child = ld.getDrawable(i);
                if (child != null && needsRemap(child, depth + 1) == true)
                {
                    return true;
                }
            }
            return false;
        }
        if ((bg instanceof DrawableContainer) == true)
        {
            Drawable.ConstantState cs = bg.getConstantState();
            if ((cs instanceof DrawableContainer.DrawableContainerState) == true)
            {
                DrawableContainer.DrawableContainerState dcs = (DrawableContainer.DrawableContainerState) cs;
                int count = dcs.getChildCount();
                Drawable[] children = dcs.getChildren();
                if (children != null)
                {
                    int limit = count;
                    if (children.length < limit)
                    {
                        limit = children.length;
                    }
                    for (int i = 0; i < limit; i = i + 1)
                    {
                        Drawable child = children[i];
                        if (child != null && needsRemap(child, depth + 1) == true)
                        {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
        return false;
    }

    private static Drawable remapDrawable(Drawable bg, int depth)
    {
        if (bg == null || depth > 6)
        {
            return bg;
        }
        if ((bg instanceof AmoledBarStateDrawable) == true)
        {
            return bg;
        }
        if (needsRemap(bg, depth) == false)
        {
            return bg;
        }
        if ((bg instanceof ColorDrawable) == true)
        {
            int c = ((ColorDrawable) bg).getColor();
            Integer m = remap(c);
            if (m != null && m.intValue() != c)
            {
                Drawable mut = bg.mutate();
                if ((mut instanceof ColorDrawable) == true)
                {
                    ((ColorDrawable) mut).setColor(m.intValue());
                }
                return mut;
            }
            return bg;
        }
        if ((bg instanceof GradientDrawable) == true)
        {
            if (Build.VERSION.SDK_INT >= 24)
            {
                Drawable mut = bg.mutate();
                if ((mut instanceof GradientDrawable) == true)
                {
                    GradientDrawable gd = (GradientDrawable) mut;
                    ColorStateList csl = gd.getColor();
                    if (csl != null)
                    {
                        int c = csl.getDefaultColor();
                        Integer m = remap(c);
                        if (m != null && m.intValue() != c)
                        {
                            gd.setColor(m.intValue());
                        }
                    }
                    int[] colors = gd.getColors();
                    if (colors != null && colors.length > 0)
                    {
                        boolean arrChanged = false;
                        int[] nextColors = colors.clone();
                        for (int i = 0; i < nextColors.length; i = i + 1)
                        {
                            Integer m = remap(nextColors[i]);
                            if (m != null && m.intValue() != nextColors[i])
                            {
                                nextColors[i] = m.intValue();
                                arrChanged = true;
                            }
                        }
                        if (arrChanged == true)
                        {
                            gd.setColors(nextColors);
                        }
                    }
                }
                return mut;
            }
            return bg;
        }
        if ((bg instanceof ShapeDrawable) == true)
        {
            int c = ((ShapeDrawable) bg).getPaint().getColor();
            Integer m = remap(c);
            if (m != null && m.intValue() != c)
            {
                Drawable mut = bg.mutate();
                if ((mut instanceof ShapeDrawable) == true)
                {
                    ((ShapeDrawable) mut).getPaint().setColor(m.intValue());
                }
                return mut;
            }
            return bg;
        }
        if (Build.VERSION.SDK_INT >= 23 && (bg instanceof DrawableWrapper) == true)
        {
            Drawable mut = bg.mutate();
            if ((mut instanceof DrawableWrapper) == true)
            {
                DrawableWrapper dw = (DrawableWrapper) mut;
                Drawable inner = dw.getDrawable();
                if (inner != null)
                {
                    Drawable remappedInner = remapDrawable(inner, depth + 1);
                    if (remappedInner != inner)
                    {
                        dw.setDrawable(remappedInner);
                    }
                }
            }
            return mut;
        }
        if ((bg instanceof LayerDrawable) == true)
        {
            Drawable mut = bg.mutate();
            if ((mut instanceof LayerDrawable) == true)
            {
                LayerDrawable mutLd = (LayerDrawable) mut;
                int mutCount = mutLd.getNumberOfLayers();
                for (int i = 0; i < mutCount; i = i + 1)
                {
                    Drawable origChild = mutLd.getDrawable(i);
                    if (origChild != null)
                    {
                        Drawable remappedChild = remapDrawable(origChild, depth + 1);
                        if (Build.VERSION.SDK_INT >= 23 && remappedChild != origChild)
                        {
                            mutLd.setDrawable(i, remappedChild);
                        }
                    }
                }
            }
            return mut;
        }
        if ((bg instanceof DrawableContainer) == true)
        {
            Drawable mut = bg.mutate();
            Drawable.ConstantState cs = mut.getConstantState();
            if ((cs instanceof DrawableContainer.DrawableContainerState) == true)
            {
                DrawableContainer.DrawableContainerState dcs = (DrawableContainer.DrawableContainerState) cs;
                int count = dcs.getChildCount();
                Drawable[] children = dcs.getChildren();
                if (children != null)
                {
                    int limit = count;
                    if (children.length < limit)
                    {
                        limit = children.length;
                    }
                    for (int i = 0; i < limit; i = i + 1)
                    {
                        Drawable child = children[i];
                        if (child != null)
                        {
                            Drawable remappedChild = remapDrawable(child, depth + 1);
                            if (remappedChild != child)
                            {
                                children[i] = remappedChild;
                            }
                        }
                    }
                }
            }
            return mut;
        }
        return bg;
    }
}
