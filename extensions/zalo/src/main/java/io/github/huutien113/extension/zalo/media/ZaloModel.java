package io.github.huutien113.extension.zalo.media;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class ZaloModel
{
    private ZaloModel()
    {
    }

    public static List<Field> fields(Class<?> type)
    {
        ArrayList<Field> result = new ArrayList<Field>();
        Class<?> current = type;
        while (current != null && current != Object.class)
        {
            Field[] declared = current.getDeclaredFields();
            for (int i = 0; i < declared.length; i = i + 1)
            {
                Field field = declared[i];
                if (Modifier.isStatic(field.getModifiers()) == false)
                {
                    result.add(field);
                }
            }
            current = current.getSuperclass();
        }
        return result;
    }

    public static Object valueOfType(Object host, Class<?> type)
    {
        if (host == null || type == null)
        {
            return null;
        }
        List<Field> fieldList = fields(host.getClass());
        for (int i = 0; i < fieldList.size(); i = i + 1)
        {
            Field field = fieldList.get(i);
            if (type.isAssignableFrom(field.getType()) == false)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                return field.get(host);
            }
            catch (Throwable ignored)
            {
            }
        }
        return null;
    }

    public static boolean holdsInt(Object host, int value)
    {
        if (host == null)
        {
            return false;
        }
        List<Field> fieldList = fields(host.getClass());
        for (int i = 0; i < fieldList.size(); i = i + 1)
        {
            Field field = fieldList.get(i);
            if (field.getType() != int.class)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                if (field.getInt(host) == value)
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

    public static Object reachable(Object host, Class<?> type)
    {
        if (host == null || type == null)
        {
            return null;
        }
        if (type.isInstance(host) == true)
        {
            return host;
        }
        List<Field> fieldList = fields(host.getClass());
        for (int i = 0; i < fieldList.size(); i = i + 1)
        {
            Field field = fieldList.get(i);
            String typeName = field.getType().getName();
            if (field.getType().isPrimitive() == true
                || typeName.startsWith("java.") == true
                || typeName.startsWith("android.") == true)
            {
                continue;
            }
            Object value;
            try
            {
                field.setAccessible(true);
                value = field.get(host);
            }
            catch (Throwable ignored)
            {
                continue;
            }
            if (value == null)
            {
                continue;
            }
            if (type.isInstance(value) == true)
            {
                return value;
            }
            Method[] methods = value.getClass().getMethods();
            for (int j = 0; j < methods.length; j = j + 1)
            {
                Method method = methods[j];
                if (method.getParameterCount() != 0 || method.getReturnType() != type)
                {
                    continue;
                }
                try
                {
                    method.setAccessible(true);
                    Object result = method.invoke(value);
                    if (result != null)
                    {
                        return result;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return null;
    }

    public static Object find(Object host, Class<?> type, int depth)
    {
        if (host == null || type == null)
        {
            return null;
        }
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        return find(host, type, depth, seen);
    }

    private static Object find(Object node, Class<?> type, int left, Set<Object> seen)
    {
        if (type.isInstance(node) == true)
        {
            return node;
        }
        if (left == 0 || seen.add(node) == false)
        {
            return null;
        }

        Method[] methods = node.getClass().getDeclaredMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method method = methods[i];
            if (Modifier.isStatic(method.getModifiers()) == true
                || method.getParameterCount() != 0
                || method.getReturnType() != type)
            {
                continue;
            }
            try
            {
                method.setAccessible(true);
                Object result = method.invoke(node);
                if (result != null)
                {
                    return result;
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        List<Field> fieldList = fields(node.getClass());
        for (int i = 0; i < fieldList.size(); i = i + 1)
        {
            Field field = fieldList.get(i);
            String name = field.getType().getName();
            if (field.getType().isPrimitive() == true
                || name.startsWith("java.") == true
                || name.startsWith("android.") == true
                || name.startsWith("kotlin.") == true)
            {
                continue;
            }
            Object value;
            try
            {
                field.setAccessible(true);
                value = field.get(node);
            }
            catch (Throwable ignored)
            {
                continue;
            }
            if (value == null)
            {
                continue;
            }
            Object result = find(value, type, left - 1, seen);
            if (result != null)
            {
                return result;
            }
        }
        return null;
    }
}
