package io.github.huutien113.extension.zalo.ui;

import android.view.View;
import android.view.ViewGroup;

import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;

public final class UiTweaksHelper
{
    private static final Set<String> FORCE_VISIBLE_IDS = new HashSet<String>();
    private static final Set<String> FORCE_CLICKABLE_IDS = new HashSet<String>();

    private static final String[] CLOUD_WORDS = { "cloud", "my documents", "cloud của tôi" };
    private static final String[] CLOUD_ICON_WORDS = { "cloud", "mydocs", "my_doc" };
    private static final String[] OA_ICON_WORDS = { "oa", "official", "page" };
    private static final String[] MUTE_ICON_WORDS = { "mute", "silent", "bell", "notification_off" };

    private static final ThreadLocal<Object> ABOUT_VIEW_LOCAL = new ThreadLocal<Object>();
    private static final ThreadLocal<Object[]> NORMAL_MSG_ARGS = new ThreadLocal<Object[]>();
    private static final WeakHashMap<View, Integer> ORIGINAL_VISIBILITY = new WeakHashMap<View, Integer>();

    private static volatile boolean sChatListListenerAdded = false;
    private static volatile Field sZStyleField = null;
    private static volatile boolean sZStyleProbed = false;

    static
    {
        FORCE_VISIBLE_IDS.add("sv_all_dev_tools");
        FORCE_VISIBLE_IDS.add("dev_tools_separator_item");
        FORCE_VISIBLE_IDS.add("rl_dev_tools_switch");
        FORCE_VISIBLE_IDS.add("btn_disable_dev_tools");

        FORCE_CLICKABLE_IDS.add("btn_disable_dev_tools");
        FORCE_CLICKABLE_IDS.add("ll_platform_tools");
        FORCE_CLICKABLE_IDS.add("ll_chat_tools");
        FORCE_CLICKABLE_IDS.add("ll_call_tools");
        FORCE_CLICKABLE_IDS.add("ll_storage_tools");
        FORCE_CLICKABLE_IDS.add("ll_autodownload_tools");
        FORCE_CLICKABLE_IDS.add("ll_backuprestore_tools");
        FORCE_CLICKABLE_IDS.add("ll_zalo_cloud_tools");
        FORCE_CLICKABLE_IDS.add("ll_social_tools");
        FORCE_CLICKABLE_IDS.add("ll_core_tools");
        FORCE_CLICKABLE_IDS.add("ll_zpf_tools");
    }

    private UiTweaksHelper()
    {
    }

    public static void onAboutInflateEnter(Object aboutView)
    {
        ABOUT_VIEW_LOCAL.set(aboutView);
    }

    public static void onAboutInflateExit(View root)
    {
        Object aboutView = ABOUT_VIEW_LOCAL.get();
        ABOUT_VIEW_LOCAL.remove();
        if (root == null)
        {
            return;
        }
        View.OnClickListener listener = null;
        if ((aboutView instanceof View.OnClickListener) == true)
        {
            listener = (View.OnClickListener) aboutView;
        }
        unlockTree(root, listener);
    }

    private static void unlockTree(View view, View.OnClickListener listener)
    {
        if (view == null)
        {
            return;
        }
        if ((view instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) view;
            int childCount = group.getChildCount();
            for (int i = 0; i < childCount; i = i + 1)
            {
                unlockTree(group.getChildAt(i), listener);
            }
        }
        try
        {
            int id = view.getId();
            if (id == View.NO_ID)
            {
                return;
            }
            String name = view.getResources().getResourceEntryName(id);
            if (FORCE_VISIBLE_IDS.contains(name) == true && view.getVisibility() != View.VISIBLE)
            {
                view.setVisibility(View.VISIBLE);
            }
            if (FORCE_CLICKABLE_IDS.contains(name) == true && listener != null)
            {
                view.setClickable(true);
                view.setEnabled(true);
                view.setOnClickListener(listener);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void onNormalMsgBindEnter(Object row, Object model)
    {
        NORMAL_MSG_ARGS.set(new Object[] { row, model });
    }

    public static void onNormalMsgBindExit()
    {
        Object[] args = NORMAL_MSG_ARGS.get();
        NORMAL_MSG_ARGS.remove();
        if (args == null || args.length < 2)
        {
            return;
        }
        ensureChatListListener();
        if (anyChatListFeature() == false)
        {
            return;
        }
        Object row = args[0];
        final Object model = args[1];
        if ((row instanceof View) == false)
        {
            return;
        }
        final View view = (View) row;
        final String conversationId = conversationIdOf(model);
        applyChatListTweaks(view, model, conversationId);
        view.post(new Runnable()
        {
            @Override
            public void run()
            {
                if (anyChatListFeature() == true)
                {
                    applyChatListTweaks(view, model, conversationId);
                }
            }
        });
    }

    private static void ensureChatListListener()
    {
        if (sChatListListenerAdded == true)
        {
            return;
        }
        sChatListListenerAdded = true;
        ZaloConfig.addListener(new ZaloConfig.OnConfigChangedListener()
        {
            @Override
            public void onConfigChanged(String key)
            {
                if (anyChatListFeature() == false)
                {
                    restoreAllIcons();
                }
            }
        });
    }

    private static boolean anyChatListFeature()
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_MYCLOUD_ICON, false) == true)
        {
            return true;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_OA_ICON, false) == true)
        {
            return true;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_MUTE_ICON, false) == true)
        {
            return true;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_STRIP_EMOJI, false) == true)
        {
            return true;
        }
        return false;
    }

    private static Method findNoArgMethod(Object target, String name)
    {
        if (target == null)
        {
            return null;
        }
        Class<?> current = target.getClass();
        while (current != null && current != Object.class)
        {
            try
            {
                Method method = current.getDeclaredMethod(name);
                if (method.getParameterCount() == 0)
                {
                    method.setAccessible(true);
                    return method;
                }
            }
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static String conversationIdOf(Object conversation)
    {
        Method method = findNoArgMethod(conversation, "e");
        if (method == null)
        {
            return null;
        }
        try
        {
            Object value = method.invoke(conversation);
            if ((value instanceof String) == true)
            {
                String text = (String) value;
                if (text.isEmpty() == false)
                {
                    return text;
                }
            }
            return null;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static Object invokeNoArg(Object target, String name)
    {
        Method method = findNoArgMethod(target, name);
        if (method == null)
        {
            return null;
        }
        try
        {
            return method.invoke(target);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static void invokeInt(Object target, String name, int value)
    {
        if (target == null)
        {
            return;
        }
        try
        {
            Class<?> current = target.getClass();
            while (current != null && current != Object.class)
            {
                Method[] methods = current.getDeclaredMethods();
                for (int i = 0; i < methods.length; i = i + 1)
                {
                    Method method = methods[i];
                    if (name.equals(method.getName()) == false)
                    {
                        continue;
                    }
                    if (method.getParameterCount() != 1)
                    {
                        continue;
                    }
                    if (method.getParameterTypes()[0] != int.class)
                    {
                        continue;
                    }
                    method.setAccessible(true);
                    method.invoke(target, Integer.valueOf(value));
                    return;
                }
                current = current.getSuperclass();
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static List<Method> charSequenceSetters(Object target)
    {
        List<Method> result = new ArrayList<Method>();
        if (target == null)
        {
            return result;
        }
        Method[] methods = target.getClass().getMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method method = methods[i];
            if (method.getParameterCount() != 1 || method.getReturnType() != void.class)
            {
                continue;
            }
            Class<?> parameter = method.getParameterTypes()[0];
            if (parameter == CharSequence.class || parameter == String.class)
            {
                result.add(method);
            }
        }
        return result;
    }

    private static void applyChatListTweaks(View row, Object conversation, String conversationId)
    {
        if (row == null)
        {
            return;
        }
        Object listItem = invokeNoArg(row, "getMListItemModule");
        boolean cloud = isMyCloud(conversationId, listItem);
        boolean official = isOfficialAccount(conversation);

        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_MYCLOUD_ICON, false) == true && cloud == true)
        {
            hideIcons(row, CLOUD_ICON_WORDS);
            invokeInt(invokeNoArg(row, "getMAvatar"), "o0", View.GONE);
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_OA_ICON, false) == true && official == true)
        {
            hideIcons(row, OA_ICON_WORDS);
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_MUTE_ICON, false) == true)
        {
            hideIcons(row, MUTE_ICON_WORDS);
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_STRIP_EMOJI, false) == true)
        {
            stripEmoji(listItem);
        }
    }

    private static boolean isMyCloud(String conversationId, Object listItem)
    {
        if (conversationId != null)
        {
            String id = conversationId.toLowerCase(Locale.ROOT);
            if (id.contains("cloud") == true || "0".equals(id) == true)
            {
                return true;
            }
        }
        if (listItem == null)
        {
            return false;
        }
        try
        {
            Class<?> current = listItem.getClass();
            while (current != null && current != Object.class)
            {
                Field[] fields = current.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    if (CharSequence.class.isAssignableFrom(field.getType()) == false)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    Object value = field.get(listItem);
                    if ((value instanceof CharSequence) == false)
                    {
                        continue;
                    }
                    String text = value.toString().toLowerCase(Locale.ROOT);
                    for (int j = 0; j < CLOUD_WORDS.length; j = j + 1)
                    {
                        if (text.contains(CLOUD_WORDS[j]) == true)
                        {
                            return true;
                        }
                    }
                }
                current = current.getSuperclass();
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static boolean isOfficialAccount(Object conversation)
    {
        Method method = findNoArgMethod(conversation, "g");
        if (method == null)
        {
            return false;
        }
        try
        {
            Object result = method.invoke(conversation);
            if (Boolean.TRUE.equals(result) == true)
            {
                return true;
            }
            return false;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static void hideIcons(View root, String[] keywords)
    {
        hideIconsRecursive(root, keywords, 0);
    }

    private static void hideIconsRecursive(View view, String[] keywords, int depth)
    {
        if (view == null || depth > 4)
        {
            return;
        }
        if (view.getVisibility() != View.GONE && matches(view, keywords) == true)
        {
            synchronized (ORIGINAL_VISIBILITY)
            {
                if (ORIGINAL_VISIBILITY.containsKey(view) == false)
                {
                    ORIGINAL_VISIBILITY.put(view, Integer.valueOf(view.getVisibility()));
                }
            }
            view.setVisibility(View.GONE);
            return;
        }
        if ((view instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) view;
            int childCount = group.getChildCount();
            for (int i = 0; i < childCount; i = i + 1)
            {
                hideIconsRecursive(group.getChildAt(i), keywords, depth + 1);
            }
        }
    }

    private static boolean matches(View view, String[] keywords)
    {
        String name = "";
        try
        {
            int id = view.getId();
            if (id != View.NO_ID)
            {
                name = view.getResources().getResourceEntryName(id);
            }
        }
        catch (Throwable ignored)
        {
        }
        CharSequence description = view.getContentDescription();
        String descText = "";
        if (description != null)
        {
            descText = description.toString();
        }
        String text = (name + " " + descText).toLowerCase(Locale.ROOT);
        if (text.isEmpty() == true)
        {
            return false;
        }
        for (int i = 0; i < keywords.length; i = i + 1)
        {
            if (text.contains(keywords[i]) == true)
            {
                return true;
            }
        }
        return false;
    }

    private static void stripEmoji(Object listItem)
    {
        if (listItem == null)
        {
            return;
        }
        try
        {
            List<String> changed = new ArrayList<String>();
            Class<?> current = listItem.getClass();
            while (current != null && current != Object.class)
            {
                Field[] fields = current.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    if (CharSequence.class.isAssignableFrom(field.getType()) == false)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    Object value = field.get(listItem);
                    if ((value instanceof CharSequence) == false)
                    {
                        continue;
                    }
                    String original = value.toString();
                    String stripped = stripPreviewEmojis(original);
                    if (stripped == null || stripped.equals(original) == true)
                    {
                        continue;
                    }
                    field.set(listItem, stripped);
                    changed.add(stripped);
                }
                current = current.getSuperclass();
            }
            List<Method> setters = charSequenceSetters(listItem);
            for (int i = 0; i < setters.size() && i < changed.size(); i = i + 1)
            {
                try
                {
                    setters.get(i).invoke(listItem, changed.get(i));
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static String stripPreviewEmojis(String input)
    {
        if (input == null || input.isEmpty() == true)
        {
            return input;
        }
        StringBuilder builder = new StringBuilder();
        int emojiCount = 0;
        int index = 0;
        while (index < input.length())
        {
            int codePoint = input.codePointAt(index);
            int charCount = Character.charCount(codePoint);
            if (isEmojiCodePoint(codePoint) == true)
            {
                emojiCount = emojiCount + 1;
            }
            else
            {
                builder.appendCodePoint(codePoint);
            }
            index = index + charCount;
        }
        String stripped = builder.toString().trim();
        if (emojiCount > 0 && stripped.isEmpty() == true)
        {
            return "emoji";
        }
        return stripped;
    }

    private static boolean isEmojiCodePoint(int codePoint)
    {
        if (codePoint >= 0x1F300 && codePoint <= 0x1FAFF)
        {
            return true;
        }
        if (codePoint >= 0x2600 && codePoint <= 0x27BF)
        {
            return true;
        }
        if (codePoint >= 0xFE00 && codePoint <= 0xFE0F)
        {
            return true;
        }
        if (codePoint == 0x200D)
        {
            return true;
        }
        return false;
    }

    private static void restoreAllIcons()
    {
        try
        {
            synchronized (ORIGINAL_VISIBILITY)
            {
                for (Map.Entry<View, Integer> entry : ORIGINAL_VISIBILITY.entrySet())
                {
                    try
                    {
                        View v = entry.getKey();
                        Integer visibility = entry.getValue();
                        if (v != null && visibility != null)
                        {
                            v.setVisibility(visibility.intValue());
                        }
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
                ORIGINAL_VISIBILITY.clear();
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static int overrideBottomTabIntPref(String key)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW, false) == false || key == null)
        {
            return -1;
        }
        if ("ENABLE_GROUP_TAB".equals(key) == true)
        {
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_SHOW_GROUPS_TAB, false) == true)
            {
                return 1;
            }
            return 0;
        }
        if ("ENABLE_TIMELINE_TAB".equals(key) == true)
        {
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_NEWS_FEED_TAB, false) == true)
            {
                return 0;
            }
            return 1;
        }
        return -1;
    }

    public static void overrideTabMoreJson(JSONObject json)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW, false) == false || json == null)
        {
            return;
        }
        int value = 0;
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_SHOW_MORE_TAB, false) == true)
        {
            value = 1;
        }
        try
        {
            json.put("enable_tabmore", value);
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void overrideTabDiscoveryJson(JSONObject json)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW, false) == false || json == null)
        {
            return;
        }
        int value = 1;
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_DISCOVERY_TAB, false) == true)
        {
            value = 0;
        }
        try
        {
            json.put("enable_tabdiscovery", value);
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void applyZStyle(Object obj)
    {
        if (obj == null)
        {
            return;
        }
        String metaField = SettingsBridge.getMeta("zStyleField");
        if (metaField != null && metaField.length() > 0)
        {
            applyZStyle(obj, metaField);
            return;
        }
        try
        {
            Field field = sZStyleField;
            if (field == null && sZStyleProbed == false)
            {
                sZStyleProbed = true;
                Class<?> cls = obj.getClass();
                Constructor<?> ctor = cls.getDeclaredConstructor();
                ctor.setAccessible(true);
                Object probe = ctor.newInstance();
                Field[] fields = cls.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field candidate = fields[i];
                    if (candidate.getType() != int.class)
                    {
                        continue;
                    }
                    candidate.setAccessible(true);
                    int oldValue = candidate.getInt(probe);
                    candidate.setInt(probe, 6767);
                    String str = probe.toString();
                    if (str != null && str.contains("zStylePackageId=6767") == true)
                    {
                        sZStyleField = candidate;
                        field = candidate;
                        break;
                    }
                    candidate.setInt(probe, oldValue);
                }
            }
            if (field != null)
            {
                field.setInt(obj, 1);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void applyZStyle(Object obj, String fieldName)
    {
        if (obj == null || fieldName == null)
        {
            return;
        }
        try
        {
            Field field = sZStyleField;
            if (field == null || fieldName.equals(field.getName()) == false)
            {
                field = obj.getClass().getDeclaredField(fieldName);
                field.setAccessible(true);
                sZStyleField = field;
            }
            field.setInt(obj, 1);
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void filterNavigationTabs(ArrayList list)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW, false) == false || list == null)
        {
            return;
        }
        boolean hideContacts = ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_CONTACTS_TAB, false);
        boolean hideTimeline = ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_TIMELINE_TAB, false);
        if (hideContacts == false && hideTimeline == false)
        {
            return;
        }
        for (int i = list.size() - 1; i >= 0; i = i - 1)
        {
            Object tab = list.get(i);
            if (tab == null)
            {
                continue;
            }
            boolean removeContacts = false;
            boolean removeTimeline = false;
            if ((tab instanceof Enum) == true)
            {
                String enumName = ((Enum<?>) tab).name();
                if (hideContacts == true && "PHONEBOOK".equals(enumName) == true)
                {
                    removeContacts = true;
                }
                if (hideTimeline == true && "TIMELINE".equals(enumName) == true)
                {
                    removeTimeline = true;
                }
            }
            else
            {
                String className = tab.getClass().getName();
                if (hideContacts == true && (className.contains("Phonebook") == true || className.contains("ContactTab") == true))
                {
                    removeContacts = true;
                }
                if (hideTimeline == true && className.contains("Timeline") == true)
                {
                    removeTimeline = true;
                }
            }
            if (removeContacts == true || removeTimeline == true)
            {
                list.remove(i);
            }
        }
    }

    public static void filterPersonalPromotions(ArrayList items)
    {
        if (items == null)
        {
            return;
        }
        for (int i = items.size() - 1; i >= 0; i = i - 1)
        {
            try
            {
                if (isPersonalPromoItem(items.get(i)) == true)
                {
                    items.remove(i);
                }
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static boolean isPersonalPromoItem(Object item) throws Exception
    {
        if (item == null)
        {
            return false;
        }
        Class<?> current = item.getClass();
        while (current != null && current != Object.class)
        {
            Field[] fields = current.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true)
                {
                    continue;
                }
                field.setAccessible(true);
                Object value = field.get(item);
                if (value == null)
                {
                    continue;
                }
                if ((value instanceof Enum) == true)
                {
                    String enumName = ((Enum<?>) value).name();
                    if ("PROMOTE_BA".equals(enumName) == true)
                    {
                        return ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_PROMO_BA, true);
                    }
                    if ("ZALO_CLOUD".equals(enumName) == true)
                    {
                        return ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_PROMO_ZCLOUD, true);
                    }
                }
            }
            current = current.getSuperclass();
        }
        boolean hideZStyle = ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_PROMO_ZSTYLE, true);
        if (hideZStyle == false)
        {
            return false;
        }
        current = item.getClass();
        while (current != null && current != Object.class)
        {
            Field[] fields = current.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true || isSkippedPromoFieldType(field.getType()) == true)
                {
                    continue;
                }
                field.setAccessible(true);
                Object holder = field.get(item);
                if (holder == null)
                {
                    continue;
                }
                if (hasZStylePromoJson(holder) == true)
                {
                    return true;
                }
                if (checkNestedZStyleHolder(holder) == true)
                {
                    return true;
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }

    private static boolean checkNestedZStyleHolder(Object holder) throws Exception
    {
        Class<?> current = holder.getClass();
        while (current != null && current != Object.class)
        {
            Field[] fields = current.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true || isSkippedPromoFieldType(field.getType()) == true)
                {
                    continue;
                }
                field.setAccessible(true);
                Object candidate = field.get(holder);
                if (candidate != null && hasZStylePromoJson(candidate) == true)
                {
                    return true;
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }

    private static boolean isSkippedPromoFieldType(Class<?> type)
    {
        if (type.isPrimitive() == true)
        {
            return true;
        }
        String name = type.getName();
        if (name.startsWith("java.") == true || name.startsWith("android.") == true || name.startsWith("kotlin.") == true)
        {
            return true;
        }
        return false;
    }

    private static boolean hasZStylePromoJson(Object candidate) throws Exception
    {
        Object json = invokeZeroArgNonPrimitive(candidate, "e");
        if (isZStylePromoText(json) == true)
        {
            return true;
        }
        if (json != null)
        {
            return false;
        }
        Class<?> current = candidate.getClass();
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method method = methods[i];
                if (method.getParameterCount() != 0 || method.getReturnType().isPrimitive() == true)
                {
                    continue;
                }
                Class<?> ret = method.getReturnType();
                if (JSONObject.class.isAssignableFrom(ret) == false && String.class.equals(ret) == false)
                {
                    continue;
                }
                try
                {
                    method.setAccessible(true);
                    Object val = method.invoke(candidate);
                    if (isZStylePromoText(val) == true)
                    {
                        return true;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }

    private static boolean isZStylePromoText(Object json)
    {
        if (json == null)
        {
            return false;
        }
        String text = String.valueOf(json).toLowerCase(Locale.ROOT);
        if (text.contains("zstyle") == false)
        {
            return false;
        }
        if (text.contains("nổi bật trên zalo") == true && text.contains("nhạc cho cuộc gọi zalo") == true)
        {
            return true;
        }
        if (text.contains("nổi bật") == true && text.contains("nhạc") == true)
        {
            return true;
        }
        if (text.contains("stand out") == true && text.contains("call") == true)
        {
            return true;
        }
        return false;
    }

    private static Object invokeZeroArgNonPrimitive(Object target, String name) throws Exception
    {
        if (target == null)
        {
            return null;
        }
        Class<?> current = target.getClass();
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method method = methods[i];
                if (name.equals(method.getName()) == false
                    || method.getParameterCount() != 0
                    || method.getReturnType().isPrimitive() == true)
                {
                    continue;
                }
                method.setAccessible(true);
                return method.invoke(target);
            }
            current = current.getSuperclass();
        }
        return null;
    }

    public static boolean shouldHideZStyleConversation(Object conversation)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_PROMO_ZSTYLE, true) == false)
        {
            return false;
        }
        if (conversation == null)
        {
            return false;
        }
        Class<?> current = conversation.getClass();
        while (current != null && current != Object.class)
        {
            try
            {
                Field field = current.getDeclaredField("c");
                if (field.getType() == String.class)
                {
                    field.setAccessible(true);
                    Object value = field.get(conversation);
                    if ("zStyle – Phong cách Zalo".equals(value) == true)
                    {
                        return true;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }
        return false;
    }
}
