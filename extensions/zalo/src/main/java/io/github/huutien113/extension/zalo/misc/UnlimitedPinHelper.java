package io.github.huutien113.extension.zalo.misc;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;

import io.github.huutien113.extension.zalo.settings.SettingsBridge;

public final class UnlimitedPinHelper
{
    private static final int UNLIMITED_QUOTA = 9999;
    private static final ThreadLocal<Object> QUOTA_OWNER = new ThreadLocal<Object>();

    private UnlimitedPinHelper()
    {
    }

    public static void onQuotaParseEnter(Object owner)
    {
        QUOTA_OWNER.set(owner);
    }

    public static void onQuotaParseExit()
    {
        Object owner = QUOTA_OWNER.get();
        QUOTA_OWNER.remove();
        if (owner == null)
        {
            return;
        }
        try
        {
            String holderFieldName = SettingsBridge.getMeta("upHolderField");
            String enableFieldName = SettingsBridge.getMeta("upEnableField");
            String quotaFieldName = SettingsBridge.getMeta("upQuotaField");
            if (holderFieldName == null || holderFieldName.isEmpty() == true)
            {
                return;
            }
            if (enableFieldName == null || enableFieldName.isEmpty() == true)
            {
                return;
            }
            if (quotaFieldName == null || quotaFieldName.isEmpty() == true)
            {
                return;
            }
            Object holder = readFieldValue(owner, holderFieldName);
            if (holder == null)
            {
                return;
            }
            Object enableObj = readFieldValue(holder, enableFieldName);
            Object quotaObj = readFieldValue(holder, quotaFieldName);
            if ((enableObj instanceof HashMap) == false || (quotaObj instanceof HashMap) == false)
            {
                return;
            }
            @SuppressWarnings("unchecked")
            HashMap<Object, Object> enableMap = (HashMap<Object, Object>) enableObj;
            @SuppressWarnings("unchecked")
            HashMap<Object, Object> quotaMap = (HashMap<Object, Object>) quotaObj;

            Integer enableVal = Integer.valueOf(1);
            Integer quotaVal = Integer.valueOf(UNLIMITED_QUOTA);

            String prefixClass = SettingsBridge.getMeta("upPrefixClass");
            String prefixMethod = SettingsBridge.getMeta("upPrefixMethod");
            if (prefixClass != null && prefixClass.isEmpty() == false && prefixMethod != null && prefixMethod.isEmpty() == false)
            {
                try
                {
                    Class<?> cls = Class.forName(prefixClass, false, owner.getClass().getClassLoader());
                    Method method = findNoArgStaticMethod(cls, prefixMethod);
                    if (method != null)
                    {
                        method.setAccessible(true);
                        Object prefixObj = method.invoke(null);
                        if (prefixObj != null)
                        {
                            String prefixKey = String.valueOf(prefixObj);
                            enableMap.put(prefixKey, enableVal);
                            quotaMap.put(prefixKey, quotaVal);
                        }
                    }
                }
                catch (Throwable ignored)
                {
                }
            }

            for (int i = 0; i < 16; i = i + 1)
            {
                String key = Integer.toString(i);
                enableMap.put(key, enableVal);
                quotaMap.put(key, quotaVal);
            }

            ArrayList<Object> existingKeys = new ArrayList<Object>(quotaMap.keySet());
            for (int i = 0; i < existingKeys.size(); i = i + 1)
            {
                Object existingKey = existingKeys.get(i);
                if (existingKey != null)
                {
                    enableMap.put(existingKey, enableVal);
                    quotaMap.put(existingKey, quotaVal);
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static Object readFieldValue(Object target, String fieldName)
    {
        if (target == null || fieldName == null || fieldName.isEmpty() == true)
        {
            return null;
        }
        Class<?> current = target.getClass();
        while (current != null && current != Object.class)
        {
            try
            {
                Field field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(target);
            }
            catch (NoSuchFieldException ignored)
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

    private static Method findNoArgStaticMethod(Class<?> cls, String methodName)
    {
        if (cls == null || methodName == null)
        {
            return null;
        }
        try
        {
            return cls.getDeclaredMethod(methodName);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
