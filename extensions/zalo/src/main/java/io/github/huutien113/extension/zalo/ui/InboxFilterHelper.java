package io.github.huutien113.extension.zalo.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class InboxFilterHelper
{
    private static final String LOG_TAG = "HTZaloPatches";

    private static final int CAT_ALL = 0;
    private static final int CAT_CHATS = 1;
    private static final int CAT_GROUPS = 2;
    private static final int CAT_OA = 3;
    private static final int CAT_STRANGERS = 4;

    private static final int CAT_OA_NATIVE = 4;
    private static final int ACCENT_BLUE = 0xFF0068FF;
    private static final String FILTER_BAR_TAG = "zm_inbox_filter_bar";
    private static final String CONVERSATION_CLASS_NAME = "com.zing.zalo.data.chat.model.tabmessage.Conversation";
    private static final String STRANGERS_VIEW_CLASS_NAME = "com.zing.zalo.ui.zviews.StrangerMessagesView";
    private static final String ZALO_ACTIVITY_CLASS_NAME = "com.zing.zalo.activity.ZaloActivity";

    private static final ThreadLocal<Boolean> BYPASS_REPLAY = new ThreadLocal<Boolean>();
    private static final ThreadLocal<Object[]> SET_ADAPTER_ARGS = new ThreadLocal<Object[]>();

    private static volatile int selectedCategory = CAT_ALL;
    private static volatile List<Object> lastOriginalItems = null;
    private static volatile String lastListMethodName = null;
    private static volatile WeakReference<Object> lastAdapterRef = new WeakReference<Object>(null);

    private static final List<TextView> activeChips = new ArrayList<TextView>();
    private static volatile WeakReference<View> activeBarRef = new WeakReference<View>(null);
    private static volatile WeakReference<View> activeDividerRef = new WeakReference<View>(null);

    private static volatile boolean fieldsResolved = false;
    private static volatile Class<?> conversationClass = null;
    private static volatile Field uidField = null;
    private static volatile Field categoryField = null;
    private static volatile Field topOutField = null;
    private static volatile Field topOutIntField = null;
    private static volatile Class<?> strangerMessagesClass = null;

    private static volatile boolean darkModeResolved = false;
    private static volatile Method darkModeMethod = null;

    private static final ConcurrentHashMap<String, Field> rowConversationFieldCache = new ConcurrentHashMap<String, Field>();
    private static final ConcurrentHashMap<String, Boolean> rowNoConversationCache = new ConcurrentHashMap<String, Boolean>();

    private InboxFilterHelper()
    {
    }

    private static boolean isFeatureEnabled(Context context)
    {
        return ZaloConfig.getBoolean(context, ZaloConfig.KEY_INBOX_FILTER_CHIPS, false);
    }

    public static List<?> onAdapterListUpdate(Object adapter, List<?> incoming, String methodName)
    {
        Boolean bypass = BYPASS_REPLAY.get();
        if (bypass != null && bypass.booleanValue() == true)
        {
            return null;
        }
        if (isFeatureEnabled(null) == false)
        {
            return null;
        }
        if (adapter == null || incoming == null || methodName == null)
        {
            return null;
        }
        try
        {
            ensureConversationFields(adapter.getClass().getClassLoader());
            List<Object> snapshot = new ArrayList<Object>(incoming);
            lastOriginalItems = snapshot;
            lastAdapterRef = new WeakReference<Object>(adapter);
            lastListMethodName = methodName;

            if (selectedCategory != CAT_ALL)
            {
                return filterItems(snapshot, selectedCategory);
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "onAdapterListUpdate failed", t);
        }
        return null;
    }

    public static void onSetAdapterEnter(Object recyclerView, Object adapter)
    {
        SET_ADAPTER_ARGS.set(new Object[] { recyclerView, adapter });
    }

    public static void onSetAdapterExit()
    {
        Object[] args = SET_ADAPTER_ARGS.get();
        SET_ADAPTER_ARGS.remove();
        if (args == null || args.length < 2)
        {
            return;
        }
        Object recyclerView = args[0];
        Object adapter = args[1];
        if (adapter == null || (recyclerView instanceof View) == false)
        {
            return;
        }
        final View rv = (View) recyclerView;
        if (isFeatureEnabled(rv.getContext()) == false)
        {
            return;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            String targetAdapterClass = SettingsBridge.getMeta("inboxAdapterClass");
            if (targetAdapterClass == null || targetAdapterClass.equals(adapter.getClass().getName()) == false)
            {
                return;
            }
            ensureConversationFields(adapter.getClass().getClassLoader());
            rv.post(new Runnable()
            {
                @Override
                public void run()
                {
                    injectFilterBar(rv);
                }
            });
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "onSetAdapterExit failed", t);
        }
    }

    private static synchronized void ensureConversationFields(ClassLoader loader)
    {
        if (fieldsResolved == true)
        {
            return;
        }
        ClassLoader targetLoader = loader;
        if (targetLoader == null)
        {
            Context appCtx = ZaloSignatureBypass.getAppContext();
            if (appCtx != null)
            {
                targetLoader = appCtx.getClassLoader();
            }
        }
        if (targetLoader == null)
        {
            targetLoader = InboxFilterHelper.class.getClassLoader();
        }
        try
        {
            Class<?> convCls = Class.forName(CONVERSATION_CLASS_NAME, false, targetLoader);
            conversationClass = convCls;

            Constructor<?> probeCtor = convCls.getConstructor(String.class);
            Object probe = probeCtor.newInstance("__zm_uid_probe__");

            Field[] fields = convCls.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true)
                {
                    continue;
                }
                field.setAccessible(true);
                Class<?> type = field.getType();
                if (type == String.class)
                {
                    Object val = field.get(probe);
                    if ("__zm_uid_probe__".equals(val) == true)
                    {
                        uidField = field;
                    }
                }
                else if (type == Integer.TYPE)
                {
                    Object val = field.get(probe);
                    if (Integer.valueOf(1).equals(val) == true)
                    {
                        categoryField = field;
                    }
                }
                else if (type.isPrimitive() == false)
                {
                    String typeName = type.getName();
                    if (typeName.startsWith("java.") == false
                        && typeName.startsWith("android.") == false
                        && typeName.startsWith("com.zing.zalo.") == false)
                    {
                        Field intCandidate = findSingleIntField(type);
                        if (intCandidate != null && isTopOutType(type) == true)
                        {
                            topOutField = field;
                            topOutIntField = intCandidate;
                        }
                    }
                }
            }
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "InboxFilterHelper conversation probe warning", t);
        }

        try
        {
            strangerMessagesClass = Class.forName(STRANGERS_VIEW_CLASS_NAME, false, targetLoader);
        }
        catch (Throwable ignored)
        {
        }
        fieldsResolved = true;
    }

    private static Field findSingleIntField(Class<?> type)
    {
        int totalNonStatic = 0;
        Field foundInt = null;
        Field[] fields = type.getDeclaredFields();
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            if (Modifier.isStatic(field.getModifiers()) == true)
            {
                continue;
            }
            totalNonStatic = totalNonStatic + 1;
            if (field.getType() == Integer.TYPE)
            {
                foundInt = field;
            }
        }
        if (totalNonStatic == 1 && foundInt != null)
        {
            foundInt.setAccessible(true);
            return foundInt;
        }
        return null;
    }

    private static boolean isTopOutType(Class<?> type)
    {
        try
        {
            Constructor<?> ctor = type.getConstructor(Integer.TYPE);
            Object instance = ctor.newInstance(Integer.valueOf(1));
            String str = String.valueOf(instance);
            if (str.contains("TopOut") == true || str.contains("topOut") == true)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static void injectFilterBar(View recyclerView)
    {
        try
        {
            View child = recyclerView;
            ViewParent parent = child.getParent();
            ViewGroup verticalParent = null;
            while ((parent instanceof ViewGroup) == true)
            {
                ViewGroup group = (ViewGroup) parent;
                if ((group instanceof LinearLayout) == true)
                {
                    if (((LinearLayout) group).getOrientation() == LinearLayout.VERTICAL)
                    {
                        verticalParent = group;
                        break;
                    }
                }
                child = group;
                parent = group.getParent();
            }

            if (verticalParent == null)
            {
                injectFilterBarOverlay(recyclerView);
                return;
            }

            if (verticalParent.findViewWithTag(FILTER_BAR_TAG) != null)
            {
                restyleChips();
                return;
            }

            View bar = buildFilterBar(recyclerView.getContext());
            bar.setTag(FILTER_BAR_TAG);
            int insertIndex = verticalParent.indexOfChild(child);
            if (insertIndex < 0)
            {
                insertIndex = 0;
            }
            verticalParent.addView(bar, insertIndex);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "injectFilterBar failed", t);
        }
    }

    private static void injectFilterBarOverlay(View recyclerView)
    {
        ViewGroup targetParent = null;
        ViewParent parent = recyclerView.getParent();
        while ((parent instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) parent;
            if ((group instanceof FrameLayout) == true || (group instanceof RelativeLayout) == true)
            {
                targetParent = group;
                break;
            }
            parent = group.getParent();
        }
        if (targetParent == null)
        {
            return;
        }
        if (targetParent.findViewWithTag(FILTER_BAR_TAG) != null)
        {
            restyleChips();
            return;
        }

        Context ctx = recyclerView.getContext();
        View bar = buildFilterBar(ctx);
        bar.setTag(FILTER_BAR_TAG);
        bar.setElevation(dp(ctx, 2));

        ViewGroup.LayoutParams lp;
        if ((targetParent instanceof FrameLayout) == true)
        {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            flp.gravity = Gravity.TOP;
            lp = flp;
        }
        else
        {
            RelativeLayout.LayoutParams rlp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rlp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            lp = rlp;
        }
        targetParent.addView(bar, lp);

        int width = recyclerView.getWidth();
        if (width <= 0)
        {
            width = ctx.getResources().getDisplayMetrics().widthPixels;
        }
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        int barHeight = bar.getMeasuredHeight();
        if (barHeight > 0 && recyclerView.getPaddingTop() < barHeight)
        {
            if ((recyclerView instanceof ViewGroup) == true)
            {
                ((ViewGroup) recyclerView).setClipToPadding(false);
            }
            recyclerView.setPadding(
                recyclerView.getPaddingLeft(),
                recyclerView.getPaddingTop() + barHeight,
                recyclerView.getPaddingRight(),
                recyclerView.getPaddingBottom()
            );
        }
    }

    private static View buildFilterBar(Context ctx)
    {
        ensureConversationFields(ctx.getClassLoader());

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        HorizontalScrollView scroll = new HorizontalScrollView(ctx);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int hPad = dp(ctx, 10);
        int vPad = dp(ctx, 6);
        row.setPadding(hPad, vPad, hPad, vPad);
        scroll.addView(row);

        View divider = new View(ctx);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(ctx, 1)
        ));

        container.addView(scroll);
        container.addView(divider);

        activeBarRef = new WeakReference<View>(container);
        activeDividerRef = new WeakReference<View>(divider);
        activeChips.clear();

        addChip(ctx, row, ZaloStrings.tr(ctx, "chipAll"), CAT_ALL);
        addChip(ctx, row, ZaloStrings.tr(ctx, "chipChats"), CAT_CHATS);
        addChip(ctx, row, ZaloStrings.tr(ctx, "chipGroups"), CAT_GROUPS);
        if (categoryField != null || topOutField != null)
        {
            addChip(ctx, row, ZaloStrings.tr(ctx, "chipOa"), CAT_OA);
        }
        if (strangerMessagesClass != null)
        {
            addChip(ctx, row, ZaloStrings.tr(ctx, "chipStrangers"), CAT_STRANGERS);
        }

        restyleChips();
        return container;
    }

    private static void addChip(Context ctx, LinearLayout row, String label, final int category)
    {
        TextView chip = new TextView(ctx);
        chip.setText(label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        int hp = dp(ctx, 14);
        int vp = dp(ctx, 6);
        chip.setPadding(hp, vp, hp, vp);
        chip.setTag(Integer.valueOf(category));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.rightMargin = dp(ctx, 8);
        chip.setLayoutParams(lp);

        chip.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View clicked)
            {
                if (category == CAT_STRANGERS)
                {
                    openStrangerMessages(clicked);
                    return;
                }
                selectedCategory = category;
                restyleChips();
                refreshInbox();
            }
        });

        activeChips.add(chip);
        row.addView(chip);
    }

    private static boolean isDark(Context ctx)
    {
        if (darkModeResolved == false)
        {
            SettingsRegistry.ensureRegistered();
            String clsName = SettingsBridge.getMeta("themeControllerClass");
            String methodName = SettingsBridge.getMeta("themeControllerMethod");
            if (clsName != null && clsName.length() > 0 && methodName != null && methodName.length() > 0)
            {
                try
                {
                    ClassLoader loader = ctx.getClassLoader();
                    if (loader == null)
                    {
                        Context appCtx = ZaloSignatureBypass.getAppContext();
                        if (appCtx != null)
                        {
                            loader = appCtx.getClassLoader();
                        }
                    }
                    Class<?> cls = Class.forName(clsName, false, loader);
                    Method m = cls.getDeclaredMethod(methodName);
                    m.setAccessible(true);
                    darkModeMethod = m;
                }
                catch (Throwable ignored)
                {
                }
            }
            darkModeResolved = true;
        }

        if (darkModeMethod != null)
        {
            try
            {
                Object value = darkModeMethod.invoke(null);
                if ((value instanceof Number) == true)
                {
                    int val = ((Number) value).intValue();
                    if (val == 1)
                    {
                        return true;
                    }
                    return false;
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        try
        {
            int nightMode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (nightMode == Configuration.UI_MODE_NIGHT_YES)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static void restyleChips()
    {
        View bar = activeBarRef.get();
        Context ctx = null;
        if (bar != null)
        {
            ctx = bar.getContext();
        }
        else if (activeChips.isEmpty() == false)
        {
            ctx = activeChips.get(0).getContext();
        }
        if (ctx == null)
        {
            return;
        }

        boolean dark = isDark(ctx);
        int accent = ACCENT_BLUE;

        int barBgColor = 0xFFFFFFFF;
        int dividerColor = 0xFFE8EAED;
        int chipUnselectedBg = 0xFFF0F2F5;
        int chipUnselectedText = 0xFF4A4D52;
        if (dark == true)
        {
            barBgColor = 0xFF141414;
            dividerColor = 0xFF2A2A2A;
            chipUnselectedBg = 0xFF262626;
            chipUnselectedText = 0xFFD0D0D0;
        }

        int r = Color.red(accent);
        int g = Color.green(accent);
        int b = Color.blue(accent);
        int selectedTextColor = 0xFFFFFFFF;
        if ((r * 299 + g * 587 + b * 114) > 186000)
        {
            selectedTextColor = 0xFF111111;
        }

        if (bar != null)
        {
            bar.setBackgroundColor(barBgColor);
        }
        View divider = activeDividerRef.get();
        if (divider != null)
        {
            divider.setBackgroundColor(dividerColor);
        }

        float radius = dp(ctx, 16);
        for (int i = 0; i < activeChips.size(); i = i + 1)
        {
            TextView chip = activeChips.get(i);
            Object tagObj = chip.getTag();
            int chipCategory = -1;
            if ((tagObj instanceof Integer) == true)
            {
                chipCategory = ((Integer) tagObj).intValue();
            }
            boolean selected = false;
            if (chipCategory == selectedCategory)
            {
                selected = true;
            }

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(radius);
            if (selected == true)
            {
                bg.setColor(accent);
                chip.setTextColor(selectedTextColor);
            }
            else
            {
                bg.setColor(chipUnselectedBg);
                chip.setTextColor(chipUnselectedText);
            }
            chip.setBackground(bg);
        }
    }

    private static Method findListMethod(Class<?> adapterClass, String methodName)
    {
        Class<?> current = adapterClass;
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if (Modifier.isStatic(m.getModifiers()) == true)
                {
                    continue;
                }
                if (methodName.equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 1
                    && List.class.isAssignableFrom(params[0]) == true
                    && params[0].isAssignableFrom(ArrayList.class) == true)
                {
                    return m;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static void refreshInbox()
    {
        Object adapter = lastAdapterRef.get();
        String methodName = lastListMethodName;
        List<Object> orig = lastOriginalItems;
        if (adapter == null || methodName == null || orig == null)
        {
            return;
        }

        Method method = findListMethod(adapter.getClass(), methodName);
        if (method == null)
        {
            return;
        }

        List<Object> itemsToApply;
        if (selectedCategory == CAT_ALL)
        {
            itemsToApply = new ArrayList<Object>(orig);
        }
        else
        {
            itemsToApply = filterItems(orig, selectedCategory);
        }

        BYPASS_REPLAY.set(Boolean.TRUE);
        try
        {
            method.setAccessible(true);
            method.invoke(adapter, itemsToApply);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "refreshInbox failed", t);
        }
        finally
        {
            BYPASS_REPLAY.set(Boolean.FALSE);
        }
    }

    private static List<Object> filterItems(List<Object> original, int category)
    {
        List<Object> filtered = new ArrayList<Object>(original.size());
        int classifiable = 0;

        for (int i = 0; i < original.size(); i = i + 1)
        {
            Object item = original.get(i);
            Object conv = extractConversation(item);
            if (conv == null)
            {
                continue;
            }
            classifiable = classifiable + 1;

            String uid = readUid(conv);
            if (uid == null || uid.isEmpty() == true || uid.startsWith("-") == true)
            {
                continue;
            }

            boolean isGroup = uid.startsWith("group_");
            boolean isOa = false;
            if (isGroup == false)
            {
                int topOut = readTopOut(conv);
                int nativeCategory = readNativeCategory(conv);
                if (topOut == 1 || topOut == 2 || nativeCategory == CAT_OA_NATIVE)
                {
                    isOa = true;
                }
            }

            if (category == CAT_GROUPS)
            {
                if (isGroup == true)
                {
                    filtered.add(item);
                }
            }
            else if (category == CAT_OA)
            {
                if (isOa == true)
                {
                    filtered.add(item);
                }
            }
            else if (category == CAT_CHATS)
            {
                if (isGroup == false && isOa == false)
                {
                    filtered.add(item);
                }
            }
        }

        if (classifiable == 0 && original.isEmpty() == false)
        {
            return new ArrayList<Object>(original);
        }
        return filtered;
    }

    private static Object extractConversation(Object item)
    {
        if (item == null || conversationClass == null)
        {
            return null;
        }
        Class<?> itemClass = item.getClass();
        String className = itemClass.getName();
        if (rowNoConversationCache.containsKey(className) == true)
        {
            return null;
        }
        Field cachedField = rowConversationFieldCache.get(className);
        if (cachedField == null)
        {
            Field found = findConversationField(itemClass);
            if (found == null)
            {
                rowNoConversationCache.put(className, Boolean.TRUE);
                return null;
            }
            rowConversationFieldCache.put(className, found);
            cachedField = found;
        }
        try
        {
            Object val = cachedField.get(item);
            if (conversationClass.isInstance(val) == true)
            {
                return val;
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static Field findConversationField(Class<?> clazz)
    {
        Field unique = null;
        Class<?> cur = clazz;
        while (cur != null && cur != Object.class)
        {
            Field[] fields = cur.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true)
                {
                    continue;
                }
                if (field.getType() == conversationClass)
                {
                    if (unique != null)
                    {
                        return null;
                    }
                    field.setAccessible(true);
                    unique = field;
                }
            }
            cur = cur.getSuperclass();
        }
        return unique;
    }

    private static String readUid(Object conv)
    {
        if (uidField == null || conv == null)
        {
            return null;
        }
        try
        {
            Object val = uidField.get(conv);
            if ((val instanceof String) == true)
            {
                return (String) val;
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static int readTopOut(Object conv)
    {
        if (topOutField == null || topOutIntField == null || conv == null)
        {
            return -1;
        }
        try
        {
            Object topOutObj = topOutField.get(conv);
            if (topOutObj == null)
            {
                return -1;
            }
            Object val = topOutIntField.get(topOutObj);
            if ((val instanceof Integer) == true)
            {
                return ((Integer) val).intValue();
            }
        }
        catch (Throwable ignored)
        {
        }
        return -1;
    }

    private static int readNativeCategory(Object conv)
    {
        if (categoryField == null || conv == null)
        {
            return -1;
        }
        try
        {
            Object val = categoryField.get(conv);
            if ((val instanceof Integer) == true)
            {
                return ((Integer) val).intValue();
            }
        }
        catch (Throwable ignored)
        {
        }
        return -1;
    }

    private static void openStrangerMessages(View anchor)
    {
        if (strangerMessagesClass == null || anchor == null)
        {
            return;
        }
        try
        {
            Activity activity = findActivity(anchor.getContext());
            if (activity == null || activity.isFinishing() == true || activity.isDestroyed() == true)
            {
                return;
            }
            ClassLoader loader = activity.getClass().getClassLoader();
            if (loader == null)
            {
                Context appCtx = ZaloSignatureBypass.getAppContext();
                if (appCtx != null)
                {
                    loader = appCtx.getClassLoader();
                }
            }
            Class<?> zaloActivityClass = Class.forName(ZALO_ACTIVITY_CLASS_NAME, false, loader);
            if (zaloActivityClass.isInstance(activity) == false)
            {
                return;
            }
            SettingsRegistry.ensureRegistered();
            String openViewMethodName = SettingsBridge.getMeta("zaloActivityOpenView3Method");
            if (openViewMethodName == null || openViewMethodName.length() == 0)
            {
                openViewMethodName = SettingsBridge.getMeta("openView3Method");
            }
            if (openViewMethodName == null || openViewMethodName.length() == 0)
            {
                return;
            }
            Method openView3 = findOpenView3Method(activity.getClass(), openViewMethodName);
            if (openView3 == null)
            {
                return;
            }
            openView3.setAccessible(true);
            openView3.invoke(activity, strangerMessagesClass, null, Integer.valueOf(1));
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "openStrangerMessages failed", t);
        }
    }

    private static Activity findActivity(Context context)
    {
        Context current = context;
        while ((current instanceof ContextWrapper) == true)
        {
            if ((current instanceof Activity) == true)
            {
                return (Activity) current;
            }
            Context base = ((ContextWrapper) current).getBaseContext();
            if (base == current)
            {
                break;
            }
            current = base;
        }
        if ((current instanceof Activity) == true)
        {
            return (Activity) current;
        }
        return null;
    }

    private static Method findOpenView3Method(Class<?> clazz, String methodName)
    {
        Class<?> current = clazz;
        while (current != null && current != Object.class)
        {
            try
            {
                return current.getDeclaredMethod(methodName, Class.class, Bundle.class, int.class);
            }
            catch (NoSuchMethodException ignored)
            {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static int dp(Context ctx, int value)
    {
        float density = ctx.getResources().getDisplayMetrics().density;
        return (int) (value * density + 0.5f);
    }
}
