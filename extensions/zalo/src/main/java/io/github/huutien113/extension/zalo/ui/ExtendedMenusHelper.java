package io.github.huutien113.extension.zalo.ui;

import android.content.Context;
import android.util.SparseArray;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class ExtendedMenusHelper
{
    private static final ThreadLocal<Object[]> GRID_MENU_ARGS = new ThreadLocal<Object[]>();
    private static final ThreadLocal<Integer> GROUP_SETTING_RUN_DEPTH = new ThreadLocal<Integer>();

    private ExtendedMenusHelper()
    {
    }

    public static void onGridMenuResolveEnter(Object target, int itemId)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_GRID_MENU, false) == false)
        {
            GRID_MENU_ARGS.remove();
            return;
        }
        GRID_MENU_ARGS.set(new Object[] { target, Integer.valueOf(itemId) });
    }

    public static Object onGridMenuResolveExit(Object result)
    {
        Object[] args = GRID_MENU_ARGS.get();
        GRID_MENU_ARGS.remove();
        if (result != null)
        {
            return result;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_GRID_MENU, false) == false)
        {
            return null;
        }
        if (args == null || args.length < 2 || args[0] == null)
        {
            return null;
        }
        if ((args[1] instanceof Integer) == false)
        {
            return null;
        }

        Object target = args[0];
        int itemId = ((Integer) args[1]).intValue();

        try
        {
            SettingsRegistry.ensureRegistered();
            String rawMethods = SettingsBridge.getMeta("gridMenuSparseMethods");
            if (rawMethods == null || rawMethods.isEmpty() == true)
            {
                return null;
            }
            String[] methodNames = rawMethods.split(",");
            Class<?> targetClass = target.getClass();
            for (int i = 0; i < methodNames.length; i = i + 1)
            {
                String methodName = methodNames[i].trim();
                if (methodName.isEmpty() == true)
                {
                    continue;
                }
                Method sparseMethod = findNoArgMethod(targetClass, methodName);
                if (sparseMethod == null)
                {
                    continue;
                }
                Object sparseObj = sparseMethod.invoke(target);
                if ((sparseObj instanceof SparseArray) == true)
                {
                    SparseArray<?> arr = (SparseArray<?>) sparseObj;
                    Object elem = arr.get(itemId, null);
                    if (elem != null)
                    {
                        return elem;
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static Method findNoArgMethod(Class<?> clazz, String name)
    {
        Class<?> current = clazz;
        while (current != null && current != Object.class)
        {
            try
            {
                Method m = current.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            }
            catch (NoSuchMethodException ignored)
            {
                current = current.getSuperclass();
            }
            catch (Throwable ignored)
            {
                return null;
            }
        }
        return null;
    }

    public static JSONObject optGridMenuConfig(JSONObject obj, String key)
    {
        if (obj == null)
        {
            return null;
        }
        JSONObject result = obj.optJSONObject(key);
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_GRID_MENU, false) == false)
        {
            return result;
        }
        if ("chat_1_1".equals(key) == false && "chat_group".equals(key) == false && "community".equals(key) == false)
        {
            return result;
        }
        try
        {
            if (result == null)
            {
                result = new JSONObject();
            }
            JSONObject attach = result.optJSONObject("attach");
            if (attach == null)
            {
                attach = new JSONObject();
            }
            JSONArray sectionMore = attach.optJSONArray("section_more");
            if (sectionMore == null)
            {
                sectionMore = new JSONArray();
            }
            for (int i = 1; i <= 50; i = i + 1)
            {
                sectionMore.put(i);
            }
            sectionMore.put(101);
            if ("chat_1_1".equals(key) == true)
            {
                sectionMore.put(102);
            }
            else
            {
                sectionMore.put(104);
                sectionMore.put(105);
            }
            attach.put("section_more", sectionMore);
            result.put("attach", attach);
        }
        catch (Throwable ignored)
        {
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    public static void appendGroupRightMenuItems(Object listObj)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_GROUP_RIGHT_MENU, false) == false)
        {
            return;
        }
        if ((listObj instanceof ArrayList) == false)
        {
            return;
        }
        ArrayList<Object> result = (ArrayList<Object>) listObj;
        if (result.isEmpty() == true)
        {
            return;
        }
        try
        {
            Constructor<?> ctor = null;
            for (int i = result.size() - 1; i >= 0; i = i - 1)
            {
                Object element = result.get(i);
                if (element == null)
                {
                    continue;
                }
                ctor = findMenuItemConstructor(element.getClass());
                if (ctor != null)
                {
                    break;
                }
            }
            if (ctor == null)
            {
                return;
            }
            ctor.setAccessible(true);
            result.add(ctor.newInstance(
                Integer.valueOf(68),
                Integer.valueOf(resolveDrawableId("ic_countdown")),
                Integer.valueOf(resolveStringId("str_disappear_messages")),
                Boolean.FALSE,
                Boolean.TRUE
            ));
            result.add(ctor.newInstance(
                Integer.valueOf(23),
                Integer.valueOf(resolveDrawableId("ic_group")),
                Integer.valueOf(resolveStringId("str_nickname_in_group")),
                Boolean.TRUE,
                Boolean.FALSE
            ));
            result.add(ctor.newInstance(
                Integer.valueOf(75),
                Integer.valueOf(resolveDrawableId("ic_right_menu_chevron_double_up_line_24")),
                Integer.valueOf(resolveStringId("str_right_menu_upgrade_to_community")),
                Boolean.TRUE,
                Boolean.FALSE
            ));
            result.add(ctor.newInstance(
                Integer.valueOf(40),
                Integer.valueOf(resolveDrawableId("ic_disband")),
                Integer.valueOf(resolveStringId("str_community_settings_delete_community")),
                Boolean.TRUE,
                Boolean.FALSE
            ));
        }
        catch (Throwable ignored)
        {
        }
    }

    private static Constructor<?> findMenuItemConstructor(Class<?> clazz)
    {
        try
        {
            return clazz.getDeclaredConstructor(int.class, int.class, int.class, boolean.class, boolean.class);
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static int resolveDrawableId(String name)
    {
        return resolveResourceId(name, "drawable");
    }

    private static int resolveStringId(String name)
    {
        return resolveResourceId(name, "string");
    }

    private static int resolveResourceId(String name, String defType)
    {
        try
        {
            Context ctx = ZaloSignatureBypass.getAppContext();
            if (ctx == null || ctx.getResources() == null)
            {
                return 0;
            }
            int id = ctx.getResources().getIdentifier(name, defType, ctx.getPackageName());
            if (id == 0)
            {
                id = ctx.getResources().getIdentifier(name, defType, ZaloSignatureBypass.ORIGINAL_PACKAGE_NAME);
            }
            return id;
        }
        catch (Throwable ignored)
        {
        }
        return 0;
    }

    public static void onGroupSettingRunEnter()
    {
        Integer current = GROUP_SETTING_RUN_DEPTH.get();
        int next = 1;
        if (current != null)
        {
            next = current.intValue() + 1;
        }
        GROUP_SETTING_RUN_DEPTH.set(Integer.valueOf(next));
    }

    public static void onGroupSettingRunExit()
    {
        Integer current = GROUP_SETTING_RUN_DEPTH.get();
        if (current == null || current.intValue() <= 1)
        {
            GROUP_SETTING_RUN_DEPTH.remove();
            return;
        }
        GROUP_SETTING_RUN_DEPTH.set(Integer.valueOf(current.intValue() - 1));
    }

    public static boolean shouldUnlockGroupSettingMenu()
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_GROUP_SETTING_MENU, false) == false)
        {
            return false;
        }
        Integer depth = GROUP_SETTING_RUN_DEPTH.get();
        if (depth != null && depth.intValue() > 0)
        {
            return true;
        }
        return false;
    }
}
