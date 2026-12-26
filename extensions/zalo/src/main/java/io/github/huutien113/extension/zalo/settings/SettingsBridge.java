package io.github.huutien113.extension.zalo.settings;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;

public final class SettingsBridge
{
    public interface IntCallback
    {
        void onSelected(int value);
    }

    public interface LongCallback
    {
        void onSelected(long value);
    }

    private static final class HostViewBinding
    {
        final WeakReference<Object> hostRef;
        final WeakReference<LinearLayout> rootRef;

        HostViewBinding(Object host, LinearLayout root)
        {
            this.hostRef = new WeakReference<Object>(host);
            this.rootRef = new WeakReference<LinearLayout>(root);
        }
    }

    private static final class FeatureViewBinding
    {
        final SettingsRegistry.FeatureItem item;
        final WeakReference<View> viewRef;

        FeatureViewBinding(SettingsRegistry.FeatureItem item, View view)
        {
            this.item = item;
            this.viewRef = new WeakReference<View>(view);
        }
    }

    private static final String LOG_TAG = "HTZaloPatches";
    private static final String TAB_ME_TRACKING_MARKER = "zalo_morphe_settings";
    private static final String HEADER_RESTART_TAG = "zalo_morphe_restart_header_btn";
    private static final String OPTIONS_CATEGORY_ID = "options";
    private static final String DONATE_ACCOUNT_NUMBER = "16249999999999";
    private static final String BANNER_MSG_TAG = "ht_banner_msg";
    private static final String BANNER_BTN_TAG = "ht_banner_btn";
    private static final String BANNER_TAG = "ht_restart_pause_banner";
    private static final String TAB_MAIN_VIEW_CLASS = "com.zing.zalo.ui.maintab.widget.CustomMainTab$TabMainView";
    private static final String SETTING_V2_CLASS = "com.zing.zalo.ui.settings.SettingV2View";
    private static final String SETTING_PRIVATE_V2_CLASS = "com.zing.zalo.ui.settings.SettingPrivateV2View";
    private static final String TAB_ME_CLASS = "com.zing.zalo.ui.maintab.me.TabMeView";

    private static final HashMap<String, String> META = new HashMap<String, String>();
    private static final WeakHashMap<Object, SettingsRegistry.Category> VIEW_CATEGORIES = new WeakHashMap<Object, SettingsRegistry.Category>();
    private static final WeakHashMap<Object, LinearLayout> VIEW_ROOTS = new WeakHashMap<Object, LinearLayout>();
    private static final ArrayList<HostViewBinding> HOST_VIEW_STACK = new ArrayList<HostViewBinding>();
    private static final ArrayList<FeatureViewBinding> BOUND_FEATURE_VIEWS = new ArrayList<FeatureViewBinding>();
    private static final ArrayList<WeakReference<View>> RESTART_VIEWS = new ArrayList<WeakReference<View>>();
    private static final ThreadLocal<Object> MAIN_TAB_VIEW_ENTER = new ThreadLocal<Object>();

    private static volatile boolean sIsOpening = false;
    private static volatile boolean sIsOpenSettingMenu = false;
    private static volatile SettingsRegistry.Category sPendingCategory = null;
    private static volatile LinearLayout sSettingV2Root = null;

    private static volatile WeakReference<Object> sV2InitView = null;
    private static volatile WeakReference<Object> sV2ActionBarView = null;
    private static volatile WeakReference<Object> sPrivateInitView = null;
    private static volatile WeakReference<Object> sPrivateActionBarView = null;

    private SettingsBridge()
    {
    }

    public static void setMeta(String key, String value)
    {
        if (key == null || value == null)
        {
            return;
        }
        META.put(key, value);
    }

    public static String getMeta(String key)
    {
        SettingsRegistry.ensureRegistered();
        return META.get(key);
    }

    public static boolean isInCustomSettings()
    {
        if (sIsOpening == true || sIsOpenSettingMenu == true)
        {
            return true;
        }
        return false;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void injectTabMeItem(ArrayList<Object> items)
    {
        if (items == null)
        {
            return;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            Context ctx = ZaloSignatureBypass.getAppContext();
            if (ctx == null)
            {
                return;
            }
            ClassLoader loader = ctx.getClassLoader();
            String settingDataClassName = getMeta("settingDataClass");
            String enumClassName = getMeta("enumClass");
            String trackingFieldName = getMeta("trackingField");
            String setDescMethodName = getMeta("setDescMethod");
            String separatorClassName = getMeta("separatorClass");
            if (settingDataClassName == null || enumClassName == null || trackingFieldName == null)
            {
                return;
            }
            Class<?> settingDataClass = Class.forName(settingDataClassName, false, loader);
            Class<? extends Enum> enumClass = (Class<? extends Enum>) Class.forName(enumClassName, false, loader);
            Field trackingField = findFieldInHierarchy(settingDataClass, trackingFieldName);
            if (trackingField == null)
            {
                return;
            }
            trackingField.setAccessible(true);

            for (int i = 0; i < items.size(); i = i + 1)
            {
                Object existing = items.get(i);
                if (existing != null && settingDataClass.isInstance(existing) == true)
                {
                    Object tagVal = trackingField.get(existing);
                    if (TAB_ME_TRACKING_MARKER.equals(tagVal) == true)
                    {
                        return;
                    }
                }
            }

            Object separatorItem = null;
            if (separatorClassName != null && separatorClassName.length() > 0)
            {
                try
                {
                    Class<?> sepClass = Class.forName(separatorClassName, false, loader);
                    Constructor<?> sepCtor = sepClass.getDeclaredConstructor();
                    sepCtor.setAccessible(true);
                    separatorItem = sepCtor.newInstance();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (separatorItem == null)
            {
                for (int i = items.size() - 1; i >= 0; i = i - 1)
                {
                    Object candidate = items.get(i);
                    if (candidate != null && settingDataClass.isInstance(candidate) == false)
                    {
                        separatorItem = candidate;
                        break;
                    }
                }
            }

            int iconId = resolveDrawableId(ctx, "zds_oic_premium_crown_color_24");
            if (iconId == 0)
            {
                iconId = resolveDrawableId(ctx, "zds_ic_setting_line_24");
            }
            if (iconId == 0)
            {
                iconId = android.R.drawable.ic_menu_preferences;
            }

            Enum<?> privacyEnum = Enum.valueOf(enumClass, "PRIVACY");
            Constructor<?> itemCtor = settingDataClass.getDeclaredConstructor(enumClass, int.class, String.class, int.class, int.class);
            itemCtor.setAccessible(true);
            Object customItem = itemCtor.newInstance(
                privacyEnum,
                Integer.valueOf(iconId),
                ZaloStrings.tr(ctx, "moduleName"),
                Integer.valueOf(0),
                Integer.valueOf(24)
            );
            if (setDescMethodName != null && setDescMethodName.length() > 0)
            {
                Method setDesc = settingDataClass.getDeclaredMethod(setDescMethodName, String.class);
                setDesc.setAccessible(true);
                setDesc.invoke(customItem, ZaloStrings.tr(ctx, "moduleSettingsDesc"));
            }
            trackingField.set(customItem, TAB_ME_TRACKING_MARKER);

            int insertPos = 2;
            if (items.size() < insertPos)
            {
                insertPos = items.size();
            }
            items.add(insertPos, customItem);
            if (separatorItem != null)
            {
                items.add(insertPos + 1, separatorItem);
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "injectTabMeItem failed", t);
        }
    }

    public static boolean onTabMeItemClicked(Object listenerObj, Object tabMeItem)
    {
        if (listenerObj == null || tabMeItem == null)
        {
            return false;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            Context ctx = ZaloSignatureBypass.getAppContext();
            ClassLoader loader = listenerObj.getClass().getClassLoader();
            if (loader == null && ctx != null)
            {
                loader = ctx.getClassLoader();
            }
            String trackingFieldName = getMeta("trackingField");
            String settingDataClassName = getMeta("settingDataClass");
            String activityHostFieldName = getMeta("activityHostField");
            String openView3MethodName = getMeta("openView3Method");
            if (trackingFieldName == null || settingDataClassName == null || activityHostFieldName == null || openView3MethodName == null)
            {
                return false;
            }
            Class<?> settingDataClass = Class.forName(settingDataClassName, false, loader);
            if (settingDataClass.isInstance(tabMeItem) == false)
            {
                return false;
            }
            Field trackingField = findFieldInHierarchy(settingDataClass, trackingFieldName);
            if (trackingField == null)
            {
                return false;
            }
            trackingField.setAccessible(true);
            Object tag = trackingField.get(tabMeItem);
            if (TAB_ME_TRACKING_MARKER.equals(tag) == false)
            {
                return false;
            }

            Class<?> tabMeClass = Class.forName(TAB_ME_CLASS, false, loader);
            Object tabMeInstance = null;
            Field[] fields = listenerObj.getClass().getFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Object val = fields[i].get(listenerObj);
                if (val != null && tabMeClass.isAssignableFrom(val.getClass()) == true)
                {
                    tabMeInstance = val;
                    break;
                }
            }
            if (tabMeInstance == null)
            {
                Field[] declared = listenerObj.getClass().getDeclaredFields();
                for (int i = 0; i < declared.length; i = i + 1)
                {
                    declared[i].setAccessible(true);
                    Object val = declared[i].get(listenerObj);
                    if (val != null && tabMeClass.isAssignableFrom(val.getClass()) == true)
                    {
                        tabMeInstance = val;
                        break;
                    }
                }
            }
            if (tabMeInstance == null)
            {
                return false;
            }

            Field hostField = findFieldInHierarchy(tabMeInstance.getClass(), activityHostFieldName);
            if (hostField == null)
            {
                return false;
            }
            hostField.setAccessible(true);
            Object activityHost = hostField.get(tabMeInstance);
            if (activityHost == null)
            {
                return false;
            }

            Method openView3 = activityHost.getClass().getMethod(openView3MethodName, Class.class, Bundle.class, int.class);
            sIsOpening = true;
            Class<?> settingV2Class = Class.forName(SETTING_V2_CLASS, false, loader);
            openView3.invoke(activityHost, settingV2Class, null, Integer.valueOf(1));
            return true;
        }
        catch (Throwable t)
        {
            sIsOpening = false;
            Log.e(LOG_TAG, "onTabMeItemClicked failed", t);
        }
        return false;
    }

    public static void onSettingV2Inflate(Object viewObj, LinearLayout rootLayout)
    {
        if (sIsOpening == true)
        {
            sSettingV2Root = rootLayout;
            sIsOpening = false;
            sIsOpenSettingMenu = true;
        }
        else
        {
            sSettingV2Root = null;
            sIsOpenSettingMenu = false;
        }
    }

    public static void onSettingV2InitUIEnter(Object viewObj)
    {
        if (viewObj != null)
        {
            sV2InitView = new WeakReference<Object>(viewObj);
        }
        else
        {
            sV2InitView = null;
        }
    }

    public static void onSettingV2InitUIExit()
    {
        WeakReference<Object> ref = sV2InitView;
        sV2InitView = null;
        if (ref == null)
        {
            return;
        }
        Object viewObj = ref.get();
        if (viewObj == null)
        {
            return;
        }
        renderSettingV2Menu(viewObj);
    }

    private static void renderSettingV2Menu(final Object viewObj)
    {
        if (sIsOpenSettingMenu == false || sSettingV2Root == null)
        {
            return;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            final LinearLayout root = sSettingV2Root;
            final Context ctx = root.getContext();
            int count = root.getChildCount();
            for (int i = 0; i < count; i = i + 1)
            {
                View child = root.getChildAt(i);
                if (child != null)
                {
                    child.setVisibility(View.GONE);
                }
            }

            root.addView(createRestartBanner(ctx));

            List<SettingsRegistry.Category> categories = SettingsRegistry.buildCategories(ctx);
            if (categories.isEmpty() == true)
            {
                root.addView(createLabelTextView(ctx, ZaloStrings.tr(ctx, "noDynamicSettingsText"), null, true));
            }
            else
            {
                for (int i = 0; i < categories.size(); i = i + 1)
                {
                    final SettingsRegistry.Category cat = categories.get(i);
                    RelativeLayout item = ListItemHelper.createListItem(ctx);
                    root.addView(item);
                    ListItemHelper.setTitle(item, cat.title);
                    ListItemHelper.setSubtitle(item, cat.description);
                    ListItemHelper.setShowChevronRight(item, true);
                    if (i + 1 < categories.size())
                    {
                        ListItemHelper.setDividerVisible(item, true);
                    }
                    else
                    {
                        ListItemHelper.setDividerVisible(item, false);
                    }
                    ListItemHelper.setOnClickListener(item, new View.OnClickListener()
                    {
                        @Override
                        public void onClick(View v)
                        {
                            openCategory(viewObj, cat);
                        }
                    });
                }
            }

            root.addView(createSeparator(ctx));
            View restartBtn = ListItemHelper.createButton(ctx, ZaloStrings.tr(ctx, "restartAppBtnTitle"), new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    restartApp(v.getContext());
                }
            });
            LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            int pad16 = dp(ctx, 16);
            btnLp.setMargins(pad16, dp(ctx, 8), pad16, 0);
            restartBtn.setLayoutParams(btnLp);
            root.addView(restartBtn);

            root.addView(createLabelTextView(ctx, ZaloStrings.tr(ctx, "versionFooter"), null, true));
            for (int i = 0; i < 4; i = i + 1)
            {
                root.addView(createSeparator(ctx));
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "renderSettingV2Menu failed", t);
        }
    }

    public static void onSettingV2ActionBarEnter(Object viewObj)
    {
        if (viewObj != null)
        {
            sV2ActionBarView = new WeakReference<Object>(viewObj);
        }
        else
        {
            sV2ActionBarView = null;
        }
    }

    public static void onSettingV2ActionBarExit()
    {
        WeakReference<Object> ref = sV2ActionBarView;
        sV2ActionBarView = null;
        if (ref == null)
        {
            return;
        }
        Object viewObj = ref.get();
        if (sIsOpenSettingMenu == false || viewObj == null)
        {
            return;
        }
        try
        {
            String actionBarFieldName = getMeta("actionBarField");
            if (actionBarFieldName == null)
            {
                return;
            }
            Field abField = findFieldInHierarchy(viewObj.getClass(), actionBarFieldName);
            if (abField == null)
            {
                return;
            }
            abField.setAccessible(true);
            Object actionBar = abField.get(viewObj);
            if (actionBar == null)
            {
                return;
            }
            Context ctx = null;
            if (sSettingV2Root != null)
            {
                ctx = sSettingV2Root.getContext();
            }
            Method setTitle = actionBar.getClass().getMethod("setMiddleTitle", String.class);
            setTitle.invoke(actionBar, ZaloStrings.tr(ctx, "moduleName"));
            attachRestartButtonToActionBar(actionBar, ctx);
            attachSearchOverrideToActionBar(actionBar, viewObj, ctx);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "onSettingV2ActionBarExit failed", t);
        }
    }

    private static final String SEARCH_CATEGORY_ID = "ht_patch_search";

    private static SettingsRegistry.Category createSearchCategory(Context ctx)
    {
        return new SettingsRegistry.Category(
            SEARCH_CATEGORY_ID,
            ZaloStrings.tr(ctx, "searchPatchesTitle"),
            "",
            new ArrayList<SettingsRegistry.SubCategory>()
        );
    }

    private static void attachSearchOverrideToActionBar(Object actionBar, final Object settingV2ViewObj, final Context ctx)
    {
        if (actionBar == null || ctx == null)
        {
            return;
        }
        try
        {
            View.OnClickListener searchListener = new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    Context targetCtx = v.getContext();
                    if (targetCtx == null)
                    {
                        targetCtx = ctx;
                    }
                    openCategory(settingV2ViewObj, createSearchCategory(targetCtx));
                }
            };
            Method setClick = actionBar.getClass().getMethod("setOnClickListenerTrailingButton", View.OnClickListener.class);
            setClick.invoke(actionBar, searchListener);
            try
            {
                Method getBtn = actionBar.getClass().getMethod("getTrailingButton");
                Object btnObj = getBtn.invoke(actionBar);
                if (btnObj instanceof View)
                {
                    ((View) btnObj).setOnClickListener(searchListener);
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "attachSearchOverrideToActionBar failed", t);
        }
    }

    private static String safeLower(String raw)
    {
        if (raw == null)
        {
            return "";
        }
        return raw.toLowerCase(java.util.Locale.ROOT);
    }

    private static void clearRecentViewClass(Object viewManager, Class<?> targetViewClass)
    {
        if (viewManager == null || targetViewClass == null)
        {
            return;
        }
        Class<?> cls = viewManager.getClass();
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
                if (field.getType() != Class.class)
                {
                    continue;
                }
                try
                {
                    field.setAccessible(true);
                    Object currentVal = field.get(viewManager);
                    if (currentVal == targetViewClass)
                    {
                        field.set(viewManager, null);
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            cls = cls.getSuperclass();
        }
    }

    private static Object findTopAttachedHostView()
    {
        Object fallback = null;
        for (int i = HOST_VIEW_STACK.size() - 1; i >= 0; i = i - 1)
        {
            HostViewBinding binding = HOST_VIEW_STACK.get(i);
            Object host = binding.hostRef.get();
            LinearLayout root = binding.rootRef.get();
            if (host == null || root == null)
            {
                HOST_VIEW_STACK.remove(i);
                continue;
            }
            if (fallback == null)
            {
                fallback = host;
            }
            if (root.isAttachedToWindow() == true)
            {
                return host;
            }
        }
        return fallback;
    }

    private static void openCategory(Object settingV2ViewObj, SettingsRegistry.Category category)
    {
        if (settingV2ViewObj == null || category == null)
        {
            Log.w(LOG_TAG, "openCategory skipped: null argument");
            return;
        }
        try
        {
            ClassLoader loader = settingV2ViewObj.getClass().getClassLoader();
            String getVmName = getMeta("getViewManagerMethod");
            String vmClassName = getMeta("zaloViewManagerClass");
            String openView4Name = getMeta("openView4Method");
            if (getVmName == null || vmClassName == null || openView4Name == null)
            {
                Log.w(LOG_TAG, "openCategory missing metadata");
                return;
            }
            Method getVm = findMethodInHierarchy(settingV2ViewObj.getClass(), getVmName);
            if (getVm == null)
            {
                Log.w(LOG_TAG, "openCategory getViewManagerMethod not found on " + settingV2ViewObj.getClass().getName());
                return;
            }
            getVm.setAccessible(true);
            Object viewManager = getVm.invoke(settingV2ViewObj);
            if (viewManager == null)
            {
                Log.w(LOG_TAG, "openCategory viewManager is null");
                return;
            }
            Class<?> vmClass = Class.forName(vmClassName, false, loader);
            Method openView4 = vmClass.getMethod(openView4Name, Class.class, Bundle.class, int.class, boolean.class);
            Class<?> privateClass = Class.forName(SETTING_PRIVATE_V2_CLASS, false, loader);
            sPendingCategory = category;
            openView4.invoke(viewManager, privateClass, null, Integer.valueOf(1), Boolean.TRUE);
        }
        catch (Throwable t)
        {
            sPendingCategory = null;
            Log.e(LOG_TAG, "openCategory failed", t);
        }
    }

    public static void openCustomSubCategory(SettingsRegistry.Category category)
    {
        if (category == null)
        {
            return;
        }
        Object hostView = findTopAttachedHostView();
        if (hostView == null)
        {
            Log.w(LOG_TAG, "openCustomSubCategory hostView is null");
            return;
        }
        try
        {
            ClassLoader loader = hostView.getClass().getClassLoader();
            String getVmName = getMeta("getViewManagerMethod");
            String vmClassName = getMeta("zaloViewManagerClass");
            String openView4Name = getMeta("openView4Method");
            if (getVmName == null || vmClassName == null || openView4Name == null)
            {
                Log.w(LOG_TAG, "openCustomSubCategory missing metadata");
                return;
            }
            Method getVm = findMethodInHierarchy(hostView.getClass(), getVmName);
            if (getVm == null)
            {
                return;
            }
            getVm.setAccessible(true);
            Object viewManager = getVm.invoke(hostView);
            if (viewManager == null)
            {
                return;
            }
            Class<?> vmClass = Class.forName(vmClassName, false, loader);
            Method openView4 = vmClass.getMethod(openView4Name, Class.class, Bundle.class, int.class, boolean.class);
            Class<?> privateClass = Class.forName(SETTING_PRIVATE_V2_CLASS, false, loader);
            clearRecentViewClass(viewManager, privateClass);
            sPendingCategory = category;
            sIsOpenSettingMenu = true;
            Bundle args = new Bundle();
            args.putInt("SHOW_WITH_FLAGS", 134217728);
            openView4.invoke(viewManager, privateClass, args, Integer.valueOf(1), Boolean.TRUE);
        }
        catch (Throwable t)
        {
            sPendingCategory = null;
            Log.e(LOG_TAG, "openCustomSubCategory failed", t);
        }
    }

    public static void onSettingPrivateInflate(Object viewObj, LinearLayout rootLayout)
    {
        if (viewObj == null)
        {
            return;
        }
        if (sIsOpenSettingMenu == true && sPendingCategory != null && rootLayout != null)
        {
            VIEW_CATEGORIES.put(viewObj, sPendingCategory);
            VIEW_ROOTS.put(viewObj, rootLayout);
            HOST_VIEW_STACK.add(new HostViewBinding(viewObj, rootLayout));
            sPendingCategory = null;
        }
        else
        {
            VIEW_CATEGORIES.remove(viewObj);
            VIEW_ROOTS.remove(viewObj);
        }
    }

    public static void onSettingPrivateInitUIEnter(Object viewObj)
    {
        if (viewObj != null)
        {
            sPrivateInitView = new WeakReference<Object>(viewObj);
        }
        else
        {
            sPrivateInitView = null;
        }
    }

    public static void onSettingPrivateInitUIExit()
    {
        WeakReference<Object> ref = sPrivateInitView;
        sPrivateInitView = null;
        if (ref == null)
        {
            return;
        }
        Object viewObj = ref.get();
        if (viewObj == null)
        {
            return;
        }
        renderSettingPrivateMenu(viewObj);
    }

    private static void renderSettingPrivateMenu(Object viewObj)
    {
        SettingsRegistry.Category category = VIEW_CATEGORIES.get(viewObj);
        LinearLayout root = VIEW_ROOTS.get(viewObj);
        if (category == null || root == null)
        {
            return;
        }
        try
        {
            final Context ctx = root.getContext();
            TextView templateHeader = findVisibleHeaderTemplate(root, ctx.getClassLoader());
            ColorStateList titleColor = findFirstListItemTitleColor(root);

            int count = root.getChildCount();
            for (int i = 0; i < count; i = i + 1)
            {
                View child = root.getChildAt(i);
                if (child != null)
                {
                    child.setVisibility(View.GONE);
                }
            }

            root.addView(createRestartBanner(ctx));

            if (SEARCH_CATEGORY_ID.equals(category.id) == true)
            {
                renderSearchPage(ctx, root, templateHeader, titleColor);
                return;
            }

            List<SettingsRegistry.SubCategory> subs = category.subCategories;
            for (int i = 0; i < subs.size(); i = i + 1)
            {
                SettingsRegistry.SubCategory sub = subs.get(i);
                if (sub.title != null && sub.title.length() > 0)
                {
                    root.addView(createSubCategoryHeader(ctx, sub.title, templateHeader));
                }
                List<SettingsRegistry.FeatureItem> items = sub.items;
                for (int j = 0; j < items.size(); j = j + 1)
                {
                    SettingsRegistry.FeatureItem f = items.get(j);
                    boolean showDivider = false;
                    if (j + 1 < items.size())
                    {
                        SettingsRegistry.FeatureItem next = items.get(j + 1);
                        if (next.type != SettingsRegistry.TYPE_BUTTON && next.type != SettingsRegistry.TYPE_TEXT)
                        {
                            showDivider = true;
                        }
                    }
                    renderFeatureItem(ctx, root, f, titleColor, showDivider, j > 0);
                }
                root.addView(createSeparator(ctx));
            }
            if (OPTIONS_CATEGORY_ID.equals(category.id) == true)
            {
                root.addView(createDonateQrSection(ctx, titleColor));
                root.addView(createSeparator(ctx));
            }
            for (int i = 0; i < 4; i = i + 1)
            {
                root.addView(createSeparator(ctx));
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "renderSettingPrivateMenu failed", t);
        }
    }

    private static void renderFeatureItem(
        final Context ctx,
        LinearLayout container,
        final SettingsRegistry.FeatureItem f,
        ColorStateList titleColor,
        boolean showDivider,
        boolean addButtonSeparator
    )
    {
        try
        {
            if (f.type == SettingsRegistry.TYPE_TEXT)
            {
                String textVal = f.title;
                if (f.titleProvider != null)
                {
                    textVal = f.titleProvider.get();
                }
                TextView tv = createLabelTextView(ctx, textVal, titleColor, false);
                container.addView(tv);
                BOUND_FEATURE_VIEWS.add(new FeatureViewBinding(f, tv));
                return;
            }
            if (f.type == SettingsRegistry.TYPE_BUTTON)
            {
                if (addButtonSeparator == true)
                {
                    container.addView(createSeparator(ctx));
                }
                View btn = ListItemHelper.createButton(ctx, f.title, new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        if (f.onClick != null)
                        {
                            f.onClick.run();
                        }
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                );
                int pad16 = dp(ctx, 16);
                lp.setMargins(pad16, dp(ctx, 8), pad16, 0);
                btn.setLayoutParams(lp);
                container.addView(btn);
                return;
            }
            RelativeLayout row = ListItemHelper.createListItem(ctx);
            container.addView(row);
            String titleVal = f.title;
            if (f.titleProvider != null)
            {
                titleVal = f.titleProvider.get();
            }
            String descVal = f.description;
            if (f.descriptionProvider != null)
            {
                descVal = f.descriptionProvider.get();
            }
            ListItemHelper.setTitle(row, titleVal);
            ListItemHelper.setSubtitle(row, descVal);
            ListItemHelper.setDividerVisible(row, showDivider);
            if (f.type == SettingsRegistry.TYPE_SWITCH)
            {
                boolean current = ZaloConfig.getBooleanRaw(ctx, f.key, f.defaultBool);
                ListItemHelper.setSwitch(row, current);
                ListItemHelper.setCheckedChangeListener(row, new ListItemHelper.BooleanCallback()
                {
                    @Override
                    public void onChanged(boolean value)
                    {
                        ZaloConfig.setBoolean(ctx, f.key, value);
                        if (f.onSwitchChanged != null)
                        {
                            f.onSwitchChanged.onChanged(value);
                        }
                        if (f.requiresRestart == true)
                        {
                            ZaloConfig.markRestartRequired();
                            refreshRestartUi();
                        }
                    }
                });
            }
            else if (f.type == SettingsRegistry.TYPE_OPTION)
            {
                ListItemHelper.setShowChevronRight(row, true);
                ListItemHelper.setOnClickListener(row, new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        if (f.onClick != null)
                        {
                            f.onClick.run();
                        }
                    }
                });
            }
            boolean enabled = true;
            if (f.enabledProvider != null)
            {
                enabled = f.enabledProvider.get();
            }
            applyViewEnabledState(row, enabled);
            BOUND_FEATURE_VIEWS.add(new FeatureViewBinding(f, row));
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "renderFeatureItem failed", t);
        }
    }

    private static void renderSearchPage(
        final Context ctx,
        LinearLayout root,
        final TextView templateHeader,
        final ColorStateList titleColor
    )
    {
        final List<SettingsRegistry.Category> allCategories = SettingsRegistry.buildCategories(ctx);
        boolean isDark = (ctx.getResources().getConfiguration().uiMode
            & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
            == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int fieldBgColor;
        int fieldTextColor;
        int hintColor;
        if (isDark == true)
        {
            fieldBgColor = 0xFF252A34;
            fieldTextColor = 0xFFF2F4F8;
            hintColor = 0xFF98A2B3;
        }
        else
        {
            fieldBgColor = 0xFFF1F4F8;
            fieldTextColor = 0xFF081C36;
            hintColor = 0xFF6B7280;
        }

        LinearLayout searchWrap = new LinearLayout(ctx);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        int padH = dp(ctx, 12);
        int padV = dp(ctx, 6);
        searchWrap.setPadding(padH, padV, padH, padV);
        GradientDrawable wrapBg = new GradientDrawable();
        wrapBg.setColor(fieldBgColor);
        wrapBg.setCornerRadius(dp(ctx, 12));
        searchWrap.setBackground(wrapBg);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        int m12 = dp(ctx, 12);
        wrapLp.setMargins(m12, dp(ctx, 10), m12, dp(ctx, 8));
        searchWrap.setLayoutParams(wrapLp);

        final EditText input = new EditText(ctx);
        input.setSingleLine(true);
        input.setHint(ZaloStrings.tr(ctx, "searchPatchesHint"));
        input.setTextColor(fieldTextColor);
        input.setHintTextColor(hintColor);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(dp(ctx, 4), dp(ctx, 6), dp(ctx, 4), dp(ctx, 6));
        searchWrap.addView(input, new LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1.0f
        ));

        final TextView clearBtn = new TextView(ctx);
        clearBtn.setText("✕");
        clearBtn.setTextColor(hintColor);
        clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        clearBtn.setVisibility(View.GONE);
        clearBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                input.setText("");
            }
        });
        searchWrap.addView(clearBtn, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        root.addView(searchWrap);

        final LinearLayout resultsContainer = new LinearLayout(ctx);
        resultsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(resultsContainer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        final int emptyColor = hintColor;
        final Runnable populate = new Runnable()
        {
            @Override
            public void run()
            {
                resultsContainer.removeAllViews();
                String query = input.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
                if (query.length() > 0)
                {
                    clearBtn.setVisibility(View.VISIBLE);
                }
                else
                {
                    clearBtn.setVisibility(View.GONE);
                }
                int totalMatches = 0;
                for (int ci = 0; ci < allCategories.size(); ci = ci + 1)
                {
                    SettingsRegistry.Category cat = allCategories.get(ci);
                    String catTitle = safeLower(cat.title);
                    for (int si = 0; si < cat.subCategories.size(); si = si + 1)
                    {
                        SettingsRegistry.SubCategory sub = cat.subCategories.get(si);
                        String subTitle = safeLower(sub.title);
                        ArrayList<SettingsRegistry.FeatureItem> matched = new ArrayList<SettingsRegistry.FeatureItem>();
                        for (int ii = 0; ii < sub.items.size(); ii = ii + 1)
                        {
                            SettingsRegistry.FeatureItem item = sub.items.get(ii);
                            String itemTitle = safeLower(item.title);
                            String itemDesc = safeLower(item.description);
                            boolean isMatch = false;
                            if (query.length() == 0)
                            {
                                isMatch = true;
                            }
                            else if (itemTitle.contains(query) == true
                                || itemDesc.contains(query) == true
                                || subTitle.contains(query) == true
                                || catTitle.contains(query) == true)
                            {
                                isMatch = true;
                            }
                            if (isMatch == true)
                            {
                                matched.add(item);
                            }
                        }
                        if (matched.isEmpty() == true)
                        {
                            continue;
                        }
                        totalMatches = totalMatches + matched.size();
                        String headerText = cat.title;
                        if (sub.title != null && sub.title.length() > 0)
                        {
                            headerText = cat.title + " › " + sub.title;
                        }
                        resultsContainer.addView(createSubCategoryHeader(ctx, headerText, templateHeader));
                        for (int mi = 0; mi < matched.size(); mi = mi + 1)
                        {
                            SettingsRegistry.FeatureItem f = matched.get(mi);
                            boolean showDivider = false;
                            if (mi + 1 < matched.size())
                            {
                                SettingsRegistry.FeatureItem next = matched.get(mi + 1);
                                if (next.type != SettingsRegistry.TYPE_BUTTON && next.type != SettingsRegistry.TYPE_TEXT)
                                {
                                    showDivider = true;
                                }
                            }
                            renderFeatureItem(ctx, resultsContainer, f, titleColor, showDivider, mi > 0);
                        }
                        resultsContainer.addView(createSeparator(ctx));
                    }
                }
                if (totalMatches == 0)
                {
                    TextView empty = new TextView(ctx);
                    empty.setText(ZaloStrings.tr(ctx, "searchPatchesEmpty"));
                    empty.setTextColor(emptyColor);
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(0, dp(ctx, 36), 0, dp(ctx, 36));
                    resultsContainer.addView(empty);
                }
            }
        };

        input.addTextChangedListener(new android.text.TextWatcher()
        {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after)
            {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count)
            {
            }

            @Override
            public void afterTextChanged(android.text.Editable s)
            {
                populate.run();
            }
        });

        populate.run();
        for (int i = 0; i < 4; i = i + 1)
        {
            root.addView(createSeparator(ctx));
        }
    }

    public static void onSettingPrivateActionBarEnter(Object viewObj)
    {
        if (viewObj != null)
        {
            sPrivateActionBarView = new WeakReference<Object>(viewObj);
        }
        else
        {
            sPrivateActionBarView = null;
        }
    }

    public static void onSettingPrivateActionBarExit()
    {
        WeakReference<Object> ref = sPrivateActionBarView;
        sPrivateActionBarView = null;
        if (ref == null)
        {
            return;
        }
        Object viewObj = ref.get();
        if (viewObj == null)
        {
            return;
        }
        SettingsRegistry.Category category = VIEW_CATEGORIES.get(viewObj);
        if (category == null)
        {
            return;
        }
        try
        {
            String actionBarFieldName = getMeta("actionBarField");
            if (actionBarFieldName == null)
            {
                return;
            }
            Field abField = findFieldInHierarchy(viewObj.getClass(), actionBarFieldName);
            if (abField == null)
            {
                return;
            }
            abField.setAccessible(true);
            Object actionBar = abField.get(viewObj);
            if (actionBar == null)
            {
                return;
            }
            Method setTitle = actionBar.getClass().getMethod("setMiddleTitle", String.class);
            setTitle.invoke(actionBar, category.title);
            LinearLayout root = VIEW_ROOTS.get(viewObj);
            Context ctx = null;
            if (root != null)
            {
                ctx = root.getContext();
            }
            attachRestartButtonToActionBar(actionBar, ctx);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "onSettingPrivateActionBarExit failed", t);
        }
    }

    private static void setGroupEnabledRecursive(View view, boolean enabled)
    {
        view.setEnabled(enabled);
        if ((view instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i = i + 1)
            {
                View child = group.getChildAt(i);
                if (child != null)
                {
                    setGroupEnabledRecursive(child, enabled);
                }
            }
        }
    }

    private static void applyViewEnabledState(View view, boolean enabled)
    {
        if (view == null)
        {
            return;
        }
        setGroupEnabledRecursive(view, enabled);
        view.setClickable(enabled);
        if (enabled == true)
        {
            view.setAlpha(1.0f);
        }
        else
        {
            view.setAlpha(0.45f);
        }
    }

    public static void refreshFeatureViews()
    {
        new Handler(Looper.getMainLooper()).post(new Runnable()
        {
            @Override
            public void run()
            {
                for (int i = BOUND_FEATURE_VIEWS.size() - 1; i >= 0; i = i - 1)
                {
                    FeatureViewBinding binding = BOUND_FEATURE_VIEWS.get(i);
                    View v = binding.viewRef.get();
                    if (v == null)
                    {
                        BOUND_FEATURE_VIEWS.remove(i);
                        continue;
                    }
                    SettingsRegistry.FeatureItem item = binding.item;
                    if (item.type == SettingsRegistry.TYPE_TEXT && (v instanceof TextView) == true)
                    {
                        if (item.titleProvider != null)
                        {
                            ((TextView) v).setText(item.titleProvider.get());
                        }
                        continue;
                    }
                    boolean enabled = true;
                    if (item.enabledProvider != null)
                    {
                        enabled = item.enabledProvider.get();
                    }
                    applyViewEnabledState(v, enabled);
                    if ((v instanceof RelativeLayout) == true)
                    {
                        try
                        {
                            if (item.titleProvider != null)
                            {
                                ListItemHelper.setTitle((RelativeLayout) v, item.titleProvider.get());
                            }
                            if (item.descriptionProvider != null)
                            {
                                ListItemHelper.setSubtitle((RelativeLayout) v, item.descriptionProvider.get());
                            }
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                }
            }
        });
    }

    public static void showNightOwlTimePicker(Context context, String title, int initialMinutes, final IntCallback onSelected)
    {
        if (context == null)
        {
            return;
        }
        int norm = ZaloConfig.normalizeMinutes(initialMinutes);
        int initHour = norm / 60;
        int initMinute = norm % 60;

        NumberPicker.Formatter twoDigit = new NumberPicker.Formatter()
        {
            @Override
            public String format(int value)
            {
                return String.format(Locale.US, "%02d", Integer.valueOf(value));
            }
        };

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER);
        int pad = dp(context, 16);
        root.setPadding(pad, dp(context, 8), pad, dp(context, 8));

        LinearLayout hourCol = new LinearLayout(context);
        hourCol.setOrientation(LinearLayout.VERTICAL);
        hourCol.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView hourLbl = new TextView(context);
        hourLbl.setText(ZaloStrings.tr(context, "nightOwlHourLabel"));
        hourLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hourLbl.setTypeface(Typeface.DEFAULT_BOLD);
        hourLbl.setGravity(Gravity.CENTER);
        hourCol.addView(hourLbl);
        final NumberPicker hourPicker = new NumberPicker(context);
        hourPicker.setMinValue(0);
        hourPicker.setMaxValue(23);
        hourPicker.setValue(initHour);
        hourPicker.setWrapSelectorWheel(true);
        hourPicker.setFormatter(twoDigit);
        hourCol.addView(hourPicker);
        root.addView(hourCol);

        TextView colon = new TextView(context);
        colon.setText(" : ");
        colon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        colon.setTypeface(Typeface.DEFAULT_BOLD);
        colon.setPadding(dp(context, 8), dp(context, 16), dp(context, 8), 0);
        root.addView(colon);

        LinearLayout minCol = new LinearLayout(context);
        minCol.setOrientation(LinearLayout.VERTICAL);
        minCol.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView minLbl = new TextView(context);
        minLbl.setText(ZaloStrings.tr(context, "nightOwlMinuteLabel"));
        minLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        minLbl.setTypeface(Typeface.DEFAULT_BOLD);
        minLbl.setGravity(Gravity.CENTER);
        minCol.addView(minLbl);
        final NumberPicker minPicker = new NumberPicker(context);
        minPicker.setMinValue(0);
        minPicker.setMaxValue(59);
        minPicker.setValue(initMinute);
        minPicker.setWrapSelectorWheel(true);
        minPicker.setFormatter(twoDigit);
        minCol.addView(minPicker);
        root.addView(minCol);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title);
        builder.setView(root);
        builder.setPositiveButton(ZaloStrings.tr(context, "save"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                hourPicker.clearFocus();
                minPicker.clearFocus();
                int total = hourPicker.getValue() * 60 + minPicker.getValue();
                if (onSelected != null)
                {
                    onSelected.onSelected(total);
                }
            }
        });
        builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
        builder.show();
    }

    public static void showNumberInputDialog(
        Context context,
        String title,
        String hint,
        long initialValue,
        final long minValue,
        final LongCallback onSelected
    )
    {
        if (context == null)
        {
            return;
        }
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad20 = dp(context, 20);
        int pad8 = dp(context, 8);
        container.setPadding(pad20, pad8, pad20, pad8);

        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        if (hint != null && hint.length() > 0)
        {
            input.setHint(hint);
        }
        input.setText(String.valueOf(initialValue));
        input.setSelection(input.getText().length());
        container.addView(input);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title);
        builder.setView(container);
        builder.setPositiveButton(ZaloStrings.tr(context, "save"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                String raw = input.getText().toString().trim();
                long parsed = minValue;
                try
                {
                    if (raw.length() > 0)
                    {
                        parsed = Long.parseLong(raw);
                    }
                }
                catch (Throwable ignored)
                {
                    parsed = minValue;
                }
                if (parsed < minValue)
                {
                    parsed = minValue;
                }
                if (onSelected != null)
                {
                    onSelected.onSelected(parsed);
                }
            }
        });
        builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
        builder.show();
    }

    public static void showSingleChoiceDialog(
        Context context,
        String title,
        String[] labels,
        int selectedIndex,
        final IntCallback onSelected
    )
    {
        if (context == null || labels == null || labels.length == 0)
        {
            return;
        }
        int init = selectedIndex;
        if (init < 0 || init >= labels.length)
        {
            init = 0;
        }
        final int[] choice = new int[] { init };
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title);
        builder.setSingleChoiceItems(labels, init, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                choice[0] = which;
            }
        });
        builder.setPositiveButton(ZaloStrings.tr(context, "save"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                if (onSelected != null)
                {
                    onSelected.onSelected(choice[0]);
                }
            }
        });
        builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
        builder.show();
    }

    public static void refreshRestartUi()
    {
        new Handler(Looper.getMainLooper()).post(new Runnable()
        {
            @Override
            public void run()
            {
                int headerVisibility = View.GONE;
                if (ZaloConfig.isRestartRequired() == true)
                {
                    headerVisibility = View.VISIBLE;
                }
                for (int i = RESTART_VIEWS.size() - 1; i >= 0; i = i - 1)
                {
                    View v = RESTART_VIEWS.get(i).get();
                    if (v == null)
                    {
                        RESTART_VIEWS.remove(i);
                        continue;
                    }
                    if (BANNER_TAG.equals(v.getTag()) == true)
                    {
                        updateBannerView(v);
                    }
                    else
                    {
                        v.setVisibility(headerVisibility);
                    }
                }
            }
        });
    }

    private static void updateBannerView(View banner)
    {
        if (banner == null)
        {
            return;
        }
        final Context context = banner.getContext();
        TextView msg = (TextView) banner.findViewWithTag(BANNER_MSG_TAG);
        TextView btn = (TextView) banner.findViewWithTag(BANNER_BTN_TAG);
        if (msg == null || btn == null)
        {
            return;
        }
        if (ZaloConfig.isRestartRequired() == true)
        {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFFFF3E0);
            bg.setCornerRadius(dp(context, 10));
            bg.setStroke(dp(context, 1), 0xFFFF9800);
            banner.setBackground(bg);

            msg.setText(ZaloStrings.tr(context, "restartRequiredBanner"));
            msg.setTextColor(0xFFBF360C);

            btn.setText(ZaloStrings.tr(context, "restartNowShort"));
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(0xFFE65100);
            btnBg.setCornerRadius(dp(context, 8));
            btn.setBackground(btnBg);
            btn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    restartApp(context);
                }
            });
            banner.setVisibility(View.VISIBLE);
            return;
        }
        if (ZaloConfig.isPaused(context) == true)
        {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFFFF8E1);
            bg.setCornerRadius(dp(context, 10));
            bg.setStroke(dp(context, 1), 0xFFFFA000);
            banner.setBackground(bg);

            msg.setText(ZaloStrings.tr(context, "pausedBannerMsg"));
            msg.setTextColor(0xFFE65100);

            btn.setText(ZaloStrings.tr(context, "resumePatchesBtn"));
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(0xFF0068FF);
            btnBg.setCornerRadius(dp(context, 8));
            btn.setBackground(btnBg);
            btn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    ZaloConfig.setBoolean(context, ZaloConfig.KEY_PAUSE_ALL_PATCHES, false);
                    ZaloConfig.markRestartRequired();
                    refreshRestartUi();
                    refreshFeatureViews();
                }
            });
            banner.setVisibility(View.VISIBLE);
            return;
        }
        banner.setVisibility(View.GONE);
    }

    public static void restartApp(Context context)
    {
        if (context == null)
        {
            return;
        }
        try
        {
            PackageManager pm = context.getPackageManager();
            Intent intent = pm.getLaunchIntentForPackage(context.getPackageName());
            if (intent != null)
            {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                context.startActivity(intent);
            }
        }
        catch (Throwable ignored)
        {
        }
        Process.killProcess(Process.myPid());
        Runtime.getRuntime().exit(0);
    }

    private static View createRestartBanner(final Context context)
    {
        LinearLayout banner = new LinearLayout(context);
        banner.setTag(BANNER_TAG);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        int pad12 = dp(context, 12);
        int pad10 = dp(context, 10);
        banner.setPadding(pad12, pad10, pad12, pad10);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(pad12, dp(context, 8), pad12, dp(context, 8));
        banner.setLayoutParams(lp);

        TextView msg = new TextView(context);
        msg.setTag(BANNER_MSG_TAG);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        msg.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        msgLp.setMargins(0, 0, dp(context, 8), 0);
        msg.setLayoutParams(msgLp);
        banner.addView(msg);

        TextView btn = new TextView(context);
        btn.setTag(BANNER_BTN_TAG);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6));
        banner.addView(btn);

        updateBannerView(banner);
        RESTART_VIEWS.add(new WeakReference<View>(banner));
        return banner;
    }

    private static View createDonateQrSection(final Context context, ColorStateList titleColor)
    {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad16 = dp(context, 16);
        container.setPadding(pad16, dp(context, 12), pad16, dp(context, 16));

        TextView title = new TextView(context);
        title.setText(ZaloStrings.tr(context, "donateTitle"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        if (titleColor != null)
        {
            title.setTextColor(titleColor);
        }
        else
        {
            title.setTextColor(0xFF081C36);
        }
        container.addView(title);

        TextView accountLabel = new TextView(context);
        accountLabel.setText(ZaloStrings.tr(context, "donateAccountLabel"));
        accountLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        accountLabel.setGravity(Gravity.CENTER);
        accountLabel.setTextColor(0xFF808080);
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        accLp.setMargins(0, dp(context, 4), 0, dp(context, 12));
        accountLabel.setLayoutParams(accLp);
        container.addView(accountLabel);

        LinearLayout qrCard = new LinearLayout(context);
        qrCard.setOrientation(LinearLayout.VERTICAL);
        qrCard.setGravity(Gravity.CENTER);
        int cardPad = dp(context, 12);
        qrCard.setPadding(cardPad, cardPad, cardPad, cardPad);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.WHITE);
        cardBg.setCornerRadius(dp(context, 16));
        cardBg.setStroke(dp(context, 1), 0xFFE5E7EB);
        qrCard.setBackground(cardBg);

        ImageView qrImage = new ImageView(context);
        qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrImage.setAdjustViewBounds(true);
        try
        {
            byte[] bytes = DonateQrData.getBytes();
            if (bytes != null && bytes.length > 0)
            {
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp != null)
                {
                    qrImage.setImageBitmap(bmp);
                }
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "decode donate qr failed", t);
        }
        int qrSize = dp(context, 240);
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(qrSize, qrSize);
        qrImage.setLayoutParams(qrLp);
        qrCard.addView(qrImage);
        container.addView(qrCard);

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowLp.setMargins(0, dp(context, 14), 0, 0);
        btnRow.setLayoutParams(rowLp);

        TextView saveBtn = createDonateActionButton(context, ZaloStrings.tr(context, "saveQrBtn"), 0xFF0068FF, Color.WHITE);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        saveLp.setMargins(0, 0, dp(context, 6), 0);
        saveBtn.setLayoutParams(saveLp);
        saveBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                saveDonateQrToGallery(context);
            }
        });
        btnRow.addView(saveBtn);

        TextView copyBtn = createDonateActionButton(context, ZaloStrings.tr(context, "copyAccountBtn"), 0xFFEAF2FF, 0xFF0068FF);
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        copyLp.setMargins(dp(context, 6), 0, 0, 0);
        copyBtn.setLayoutParams(copyLp);
        copyBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                copyDonateAccount(context);
            }
        });
        btnRow.addView(copyBtn);

        container.addView(btnRow);
        return container;
    }

    private static TextView createDonateActionButton(Context context, String text, int bgColor, int textColor)
    {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setTextColor(textColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(context, 12), dp(context, 11), dp(context, 12), dp(context, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(context, 10));
        btn.setBackground(bg);
        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }

    private static void saveDonateQrToGallery(Context context)
    {
        OutputStream out = null;
        try
        {
            byte[] bytes = DonateQrData.getBytes();
            if (bytes == null || bytes.length == 0)
            {
                Toast.makeText(context, ZaloStrings.tr(context, "qrSaveFailedToast"), Toast.LENGTH_SHORT).show();
                return;
            }
            String fileName = "HTZaloPatches_QR_" + DONATE_ACCOUNT_NUMBER + ".jpg";
            if (Build.VERSION.SDK_INT >= 29)
            {
                ContentResolver resolver = context.getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/HTZaloPatches");
                Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null)
                {
                    Toast.makeText(context, ZaloStrings.tr(context, "qrSaveFailedToast"), Toast.LENGTH_SHORT).show();
                    return;
                }
                out = resolver.openOutputStream(uri);
                if (out == null)
                {
                    Toast.makeText(context, ZaloStrings.tr(context, "qrSaveFailedToast"), Toast.LENGTH_SHORT).show();
                    return;
                }
                out.write(bytes);
                out.flush();
            }
            else
            {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "HTZaloPatches");
                if (dir.exists() == false)
                {
                    dir.mkdirs();
                }
                File outFile = new File(dir, fileName);
                out = new FileOutputStream(outFile);
                out.write(bytes);
                out.flush();
                Intent scanIntent = new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE);
                scanIntent.setData(Uri.fromFile(outFile));
                context.sendBroadcast(scanIntent);
            }
            Toast.makeText(context, ZaloStrings.tr(context, "qrSavedToast"), Toast.LENGTH_SHORT).show();
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "saveDonateQrToGallery failed", t);
            Toast.makeText(context, ZaloStrings.tr(context, "qrSaveFailedToast"), Toast.LENGTH_SHORT).show();
        }
        finally
        {
            if (out != null)
            {
                try
                {
                    out.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static void copyDonateAccount(Context context)
    {
        try
        {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null)
            {
                ClipData clip = ClipData.newPlainText("STK", DONATE_ACCOUNT_NUMBER);
                cm.setPrimaryClip(clip);
                Toast.makeText(context, ZaloStrings.tr(context, "accountCopiedToast"), Toast.LENGTH_SHORT).show();
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "copyDonateAccount failed", t);
        }
    }

    public static void onMainTabViewEnter(Object mainTabView)
    {
        if (mainTabView != null)
        {
            MAIN_TAB_VIEW_ENTER.set(new WeakReference<Object>(mainTabView));
        }
        else
        {
            MAIN_TAB_VIEW_ENTER.remove();
        }
    }

    @SuppressWarnings("unchecked")
    public static void onMainTabViewCreated(final View rootView)
    {
        Object saved = MAIN_TAB_VIEW_ENTER.get();
        MAIN_TAB_VIEW_ENTER.remove();
        if (rootView == null || (saved instanceof WeakReference) == false)
        {
            return;
        }
        final WeakReference<Object> mainTabRef = (WeakReference<Object>) saved;
        rootView.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    View messageTab = findMessageTabView(rootView);
                    if (messageTab == null)
                    {
                        return;
                    }
                    messageTab.setLongClickable(true);
                    messageTab.setOnLongClickListener(new View.OnLongClickListener()
                    {
                        @Override
                        public boolean onLongClick(View v)
                        {
                            Object hostObj = mainTabRef.get();
                            return openSettingsFromMainTab(hostObj);
                        }
                    });
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "onMainTabViewCreated shortcut failed", t);
                }
            }
        });
    }

    private static View findMessageTabView(View root)
    {
        if (root == null)
        {
            return null;
        }
        ArrayList<View> tabViews = new ArrayList<View>();
        collectTabMainViews(root, tabViews);
        if (tabViews.isEmpty() == true)
        {
            return null;
        }
        for (int i = 0; i < tabViews.size(); i = i + 1)
        {
            View tv = tabViews.get(i);
            if (tv == null)
            {
                continue;
            }
            CharSequence cd = tv.getContentDescription();
            if (cd != null)
            {
                String lower = cd.toString().toLowerCase(Locale.ROOT);
                if (lower.contains("tin nhắn") == true || lower.contains("message") == true)
                {
                    return tv;
                }
            }
            int id = tv.getId();
            if (id != View.NO_ID)
            {
                try
                {
                    String entry = tv.getResources().getResourceEntryName(id);
                    if (entry != null)
                    {
                        String lowerEntry = entry.toLowerCase(Locale.ROOT);
                        if (lowerEntry.contains("message") == true || lowerEntry.contains("msg") == true)
                        {
                            return tv;
                        }
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return tabViews.get(0);
    }

    private static void collectTabMainViews(View view, List<View> out)
    {
        if (view == null)
        {
            return;
        }
        String className = view.getClass().getName();
        if (TAB_MAIN_VIEW_CLASS.equals(className) == true)
        {
            out.add(view);
            return;
        }
        if ((view instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i = i + 1)
            {
                collectTabMainViews(group.getChildAt(i), out);
            }
        }
    }

    private static boolean openSettingsFromMainTab(Object mainTabInstance)
    {
        if (mainTabInstance == null)
        {
            return false;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            ClassLoader loader = mainTabInstance.getClass().getClassLoader();
            if (loader == null)
            {
                Context ctx = ZaloSignatureBypass.getAppContext();
                if (ctx != null)
                {
                    loader = ctx.getClassLoader();
                }
            }
            String activityHostFieldName = getMeta("activityHostField");
            String openView3MethodName = getMeta("openView3Method");
            if (activityHostFieldName == null || openView3MethodName == null || loader == null)
            {
                return false;
            }
            Field hostField = findFieldInHierarchy(mainTabInstance.getClass(), activityHostFieldName);
            if (hostField == null)
            {
                return false;
            }
            hostField.setAccessible(true);
            Object activityHost = hostField.get(mainTabInstance);
            if (activityHost == null)
            {
                return false;
            }
            Method openView3 = activityHost.getClass().getMethod(openView3MethodName, Class.class, Bundle.class, int.class);
            sIsOpening = true;
            Class<?> settingV2Class = Class.forName(SETTING_V2_CLASS, false, loader);
            openView3.invoke(activityHost, settingV2Class, null, Integer.valueOf(1));
            return true;
        }
        catch (Throwable t)
        {
            sIsOpening = false;
            Log.e(LOG_TAG, "openSettingsFromMainTab failed", t);
        }
        return false;
    }

    private static void attachRestartButtonToActionBar(Object actionBar, final Context context)
    {
        if ((actionBar instanceof ViewGroup) == false || context == null)
        {
            return;
        }
        ViewGroup group = (ViewGroup) actionBar;
        View existing = group.findViewWithTag(HEADER_RESTART_TAG);
        if (existing != null)
        {
            if (ZaloConfig.isRestartRequired() == true)
            {
                existing.setVisibility(View.VISIBLE);
            }
            else
            {
                existing.setVisibility(View.GONE);
            }
            return;
        }
        TextView btn = new TextView(context);
        btn.setTag(HEADER_RESTART_TAG);
        btn.setText(ZaloStrings.tr(context, "restartNowShort"));
        btn.setTextColor(0xFF0068FF);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2FFFFFF);
        bg.setCornerRadius(dp(context, 16));
        btn.setBackground(bg);
        btn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                restartApp(context);
            }
        });
        if (ZaloConfig.isRestartRequired() == true)
        {
            btn.setVisibility(View.VISIBLE);
        }
        else
        {
            btn.setVisibility(View.GONE);
        }
        int marginEnd = dp(context, 12);
        if ((group instanceof FrameLayout) == true)
        {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL
            );
            flp.setMargins(0, 0, marginEnd, 0);
            group.addView(btn, flp);
        }
        else if ((group instanceof RelativeLayout) == true)
        {
            RelativeLayout.LayoutParams rlp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rlp.addRule(RelativeLayout.ALIGN_PARENT_END);
            rlp.addRule(RelativeLayout.CENTER_VERTICAL);
            rlp.setMargins(0, 0, marginEnd, 0);
            group.addView(btn, rlp);
        }
        else
        {
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMargins(0, 0, marginEnd, 0);
            group.addView(btn, llp);
        }
        RESTART_VIEWS.add(new WeakReference<View>(btn));
    }

    private static TextView createSubCategoryHeader(Context context, String title, TextView template)
    {
        TextView tv = new TextView(context);
        tv.setText(title);
        if (template != null)
        {
            tv.setTextColor(template.getTextColors());
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, template.getTextSize());
            tv.setTypeface(template.getTypeface());
            tv.setPadding(
                template.getPaddingLeft(),
                template.getPaddingTop(),
                template.getPaddingRight(),
                template.getPaddingBottom()
            );
            Drawable bg = template.getBackground();
            if (bg != null && bg.getConstantState() != null)
            {
                tv.setBackground(bg.getConstantState().newDrawable().mutate());
            }
            if ((template.getLayoutParams() instanceof LinearLayout.LayoutParams) == true)
            {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) template.getLayoutParams());
                tv.setLayoutParams(lp);
            }
            return tv;
        }
        tv.setTextColor(0xFF808080);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setBackgroundColor(Color.TRANSPARENT);
        int pad16 = dp(context, 16);
        int pad8 = dp(context, 8);
        tv.setPadding(pad16, pad16, pad16, pad8);
        return tv;
    }

    private static TextView createLabelTextView(Context context, String text, ColorStateList textColor, boolean centered)
    {
        TextView tv = new TextView(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        tv.setLayoutParams(lp);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        int pad16 = dp(context, 16);
        int pad8 = dp(context, 8);
        tv.setPadding(pad16, pad8, pad16, pad8);
        if (textColor != null)
        {
            tv.setTextColor(textColor);
        }
        else
        {
            tv.setTextColor(0xFF808080);
        }
        tv.setAlpha(0.75f);
        if (centered == true)
        {
            tv.setGravity(Gravity.CENTER);
        }
        return tv;
    }

    private static View createSeparator(Context context)
    {
        View separator = new View(context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 10)
        );
        separator.setLayoutParams(params);
        separator.setBackgroundColor(Color.TRANSPARENT);
        return separator;
    }

    private static TextView findVisibleHeaderTemplate(LinearLayout root, ClassLoader loader)
    {
        try
        {
            Class<?> robotoClass = Class.forName("com.zing.zalo.ui.widget.RobotoTextView", false, loader);
            int count = root.getChildCount();
            for (int i = 0; i < count; i = i + 1)
            {
                View child = root.getChildAt(i);
                if (child != null && child.getVisibility() == View.VISIBLE && child.getClass() == robotoClass)
                {
                    return (TextView) child;
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static ColorStateList findFirstListItemTitleColor(View view)
    {
        if ((view instanceof TextView) == true)
        {
            return ((TextView) view).getTextColors();
        }
        if ((view instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i = i + 1)
            {
                ColorStateList found = findFirstListItemTitleColor(group.getChildAt(i));
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static int resolveDrawableId(Context ctx, String name)
    {
        return ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
    }

    private static int dp(Context context, int value)
    {
        float density = context.getResources().getDisplayMetrics().density;
        return (int) (value * density);
    }

    private static Field findFieldInHierarchy(Class<?> clazz, String name)
    {
        Class<?> current = clazz;
        while (current != null)
        {
            try
            {
                return current.getDeclaredField(name);
            }
            catch (NoSuchFieldException ignored)
            {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static Method findMethodInHierarchy(Class<?> clazz, String name)
    {
        Class<?> current = clazz;
        while (current != null)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                if (name.equals(methods[i].getName()) == true && methods[i].getParameterTypes().length == 0)
                {
                    return methods[i];
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }
}
