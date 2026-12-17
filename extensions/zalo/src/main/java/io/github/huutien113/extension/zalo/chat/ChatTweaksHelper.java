package io.github.huutien113.extension.zalo.chat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.BaseBundle;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class ChatTweaksHelper
{
    private static final String KEY_SOURCE_LINK = "EXTRA_SOURCE_LINK";
    private static final String KEY_FROM_MINI_APP = "EXTRA_OPEN_FROM_MINI_APP";
    private static final String KEY_OA_H5 = "extra_oa_id_open_h5";
    private static final String KEY_PREVENT_SCREENSHOT = "EXTRA_SHOULD_PREVENT_SCREENSHOT";

    private static final ThreadLocal<Boolean> BYPASS_RECALL = new ThreadLocal<Boolean>();
    private static volatile Field sCachedViewField = null;
    private static volatile Method sCachedGetContextMethod = null;
    private static volatile Object sFalseFlow = null;

    private ChatTweaksHelper()
    {
    }

    public static boolean shouldInterceptRecall(final Object presenter, final Object msg)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_NATIVE_RECALL_CONFIRM, false) == false)
        {
            return false;
        }
        Boolean bypass = BYPASS_RECALL.get();
        if (bypass != null && bypass.booleanValue() == true)
        {
            return false;
        }
        if (presenter == null || msg == null)
        {
            return false;
        }

        SettingsRegistry.ensureRegistered();
        final Method recallMethod = resolveRecallMethod(presenter.getClass(), msg.getClass());
        if (recallMethod == null)
        {
            return false;
        }

        final Activity host = resolvePresenterActivity(presenter);
        if (host == null || host.isFinishing() == true)
        {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 17 && host.isDestroyed() == true)
        {
            return false;
        }

        final Runnable confirmAction = new Runnable()
        {
            @Override
            public void run()
            {
                BYPASS_RECALL.set(Boolean.TRUE);
                try
                {
                    recallMethod.setAccessible(true);
                    recallMethod.invoke(presenter, msg);
                }
                catch (Throwable ignored)
                {
                }
                finally
                {
                    BYPASS_RECALL.set(Boolean.FALSE);
                }
            }
        };

        if (Looper.myLooper() == Looper.getMainLooper())
        {
            showRecallConfirmation(host, confirmAction);
        }
        else
        {
            host.runOnUiThread(new Runnable()
            {
                @Override
                public void run()
                {
                    showRecallConfirmation(host, confirmAction);
                }
            });
        }
        return true;
    }

    private static Method resolveRecallMethod(Class<?> presenterClass, Class<?> msgClass)
    {
        String methodName = SettingsBridge.getMeta("recallMethodName");
        if (methodName == null || methodName.length() == 0)
        {
            return null;
        }

        Class<?> current = presenterClass;
        while (current != null && current != Object.class)
        {
            try
            {
                Method exact = current.getDeclaredMethod(methodName, msgClass);
                exact.setAccessible(true);
                return exact;
            }
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }

        current = presenterClass;
        Method fallback = null;
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if (methodName.equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length != 1)
                {
                    continue;
                }
                if (params[0].isAssignableFrom(msgClass) == true)
                {
                    m.setAccessible(true);
                    return m;
                }
                if (fallback == null)
                {
                    fallback = m;
                }
            }
            current = current.getSuperclass();
        }

        if (fallback != null)
        {
            fallback.setAccessible(true);
        }
        return fallback;
    }

    private static Activity resolvePresenterActivity(Object presenter)
    {
        try
        {
            Field viewField = sCachedViewField;
            Method getCtxMethod = sCachedGetContextMethod;
            if (viewField != null)
            {
                Class<?> declaring = viewField.getDeclaringClass();
                if (declaring.isInstance(presenter) == true)
                {
                    Object cachedView = viewField.get(presenter);
                    if (cachedView != null)
                    {
                        Activity act = unwrapContextValue(cachedView, getCtxMethod);
                        if (act != null)
                        {
                            return act;
                        }
                    }
                }
            }

            List<Class<?>> hierarchy = new ArrayList<Class<?>>();
            Class<?> current = presenter.getClass();
            while (current != null && current != Object.class)
            {
                hierarchy.add(0, current);
                current = current.getSuperclass();
            }

            for (int c = 0; c < hierarchy.size(); c = c + 1)
            {
                Class<?> cls = hierarchy.get(c);
                Field[] fields = cls.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    if (Modifier.isStatic(field.getModifiers()) == true)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    Object val = field.get(presenter);
                    if (val == null)
                    {
                        continue;
                    }
                    if ((val instanceof Context) == true)
                    {
                        Activity act = unwrapToActivity((Context) val);
                        if (act != null)
                        {
                            sCachedViewField = field;
                            sCachedGetContextMethod = null;
                            return act;
                        }
                    }
                    Method ctxMethod = findContextGetterMethod(val.getClass());
                    if (ctxMethod != null)
                    {
                        Activity act = unwrapContextValue(val, ctxMethod);
                        if (act != null)
                        {
                            sCachedViewField = field;
                            sCachedGetContextMethod = ctxMethod;
                            return act;
                        }
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static Method findContextGetterMethod(Class<?> clazz)
    {
        try
        {
            Method named = clazz.getMethod("getContext");
            if (Modifier.isStatic(named.getModifiers()) == false)
            {
                Class<?> retType = named.getReturnType();
                if (Context.class.isAssignableFrom(retType) == true)
                {
                    named.setAccessible(true);
                    return named;
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        Method[] methods = clazz.getMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method method = methods[i];
            if (Modifier.isStatic(method.getModifiers()) == true)
            {
                continue;
            }
            if (method.getParameterCount() != 0)
            {
                continue;
            }
            Class<?> retType = method.getReturnType();
            if (Context.class.isAssignableFrom(retType) == true)
            {
                method.setAccessible(true);
                return method;
            }
        }
        return null;
    }

    private static Activity unwrapContextValue(Object target, Method getContextMethod)
    {
        try
        {
            if (getContextMethod == null)
            {
                if ((target instanceof Context) == true)
                {
                    return unwrapToActivity((Context) target);
                }
                return null;
            }
            Object ctxObj = getContextMethod.invoke(target);
            if ((ctxObj instanceof Context) == true)
            {
                return unwrapToActivity((Context) ctxObj);
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static Activity unwrapToActivity(Context context)
    {
        Context current = context;
        for (int i = 0; i < 16; i = i + 1)
        {
            if ((current instanceof Activity) == true)
            {
                break;
            }
            if ((current instanceof ContextWrapper) == false)
            {
                break;
            }
            ContextWrapper wrapper = (ContextWrapper) current;
            Context base = wrapper.getBaseContext();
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

    private static void showRecallConfirmation(Activity host, final Runnable confirmed)
    {
        final AtomicBoolean accepted = new AtomicBoolean(false);
        final Runnable acceptOnce = new Runnable()
        {
            @Override
            public void run()
            {
                if (accepted.compareAndSet(false, true) == true)
                {
                    confirmed.run();
                }
            }
        };

        String title = ZaloStrings.tr(host, "recallConfirmDialogTitle");
        String message = ZaloStrings.tr(host, "recallConfirmDialogMsg");
        String positive = ZaloStrings.tr(host, "recallConfirmPositive");
        String negative = ZaloStrings.tr(host, "recallConfirmNegative");

        if (tryShowZaloNativeDialog(host, title, message, positive, negative, acceptOnce) == true)
        {
            return;
        }

        try
        {
            AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(host);
            dialogBuilder.setTitle(title);
            dialogBuilder.setMessage(message);
            dialogBuilder.setNegativeButton(negative, null);
            dialogBuilder.setPositiveButton(positive, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    acceptOnce.run();
                }
            });
            dialogBuilder.show();
        }
        catch (Throwable ignored)
        {
        }
    }

    private static boolean tryShowZaloNativeDialog(
        Activity host,
        String title,
        String message,
        String positive,
        String negative,
        final Runnable acceptOnce
    )
    {
        try
        {
            String builderClassName = SettingsBridge.getMeta("zaloDialogBuilderClass");
            String showMethodName = SettingsBridge.getMeta("zaloDialogShowMethod");
            if (builderClassName == null || builderClassName.length() == 0)
            {
                return false;
            }
            if (showMethodName == null || showMethodName.length() == 0)
            {
                return false;
            }

            ClassLoader loader = host.getClassLoader();
            if (loader == null)
            {
                loader = ChatTweaksHelper.class.getClassLoader();
            }
            Class<?> builderClass = Class.forName(builderClassName, false, loader);
            Method showMethod = findNoArgMethod(builderClass, showMethodName);
            if (showMethod == null)
            {
                return false;
            }

            Constructor<?> ctor = builderClass.getDeclaredConstructor(Context.class);
            ctor.setAccessible(true);
            Object builder = ctor.newInstance(host);

            Object paramsObj = findParamsObject(builder, builderClass);
            if (paramsObj == null)
            {
                return false;
            }

            List<Field> charSeqFields = new ArrayList<Field>();
            List<Field> listenerFields = new ArrayList<Field>();
            Class<?> paramsClass = paramsObj.getClass();
            Field[] paramFields = paramsClass.getDeclaredFields();
            for (int i = 0; i < paramFields.length; i = i + 1)
            {
                Field field = paramFields[i];
                if (Modifier.isStatic(field.getModifiers()) == true)
                {
                    continue;
                }
                Class<?> fieldType = field.getType();
                if (fieldType == CharSequence.class)
                {
                    field.setAccessible(true);
                    charSeqFields.add(field);
                }
                else if (fieldType.isInterface() == true)
                {
                    Method[] ifaceMethods = fieldType.getDeclaredMethods();
                    if (ifaceMethods.length == 1)
                    {
                        Class<?>[] ifaceParams = ifaceMethods[0].getParameterTypes();
                        if (ifaceParams.length == 2 && ifaceParams[0] == Integer.TYPE)
                        {
                            field.setAccessible(true);
                            listenerFields.add(field);
                        }
                    }
                }
            }

            if (charSeqFields.size() < 4 || listenerFields.size() < 2)
            {
                return false;
            }

            Field titleField = charSeqFields.get(0);
            Field messageField = charSeqFields.get(1);
            Field positiveField = charSeqFields.get(2);
            Field negativeField = charSeqFields.get(3);
            titleField.set(paramsObj, title);
            messageField.set(paramsObj, message);
            positiveField.set(paramsObj, positive);
            negativeField.set(paramsObj, negative);

            Field firstListenerField = listenerFields.get(0);
            Field secondListenerField = listenerFields.get(1);
            Class<?> listenerType = firstListenerField.getType();
            Object listenerProxy = Proxy.newProxyInstance(
                listenerType.getClassLoader(),
                new Class<?>[] { listenerType },
                new InvocationHandler()
                {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args)
                    {
                        if (method.getDeclaringClass() == Object.class)
                        {
                            String name = method.getName();
                            if ("hashCode".equals(name) == true)
                            {
                                return Integer.valueOf(System.identityHashCode(proxy));
                            }
                            if ("equals".equals(name) == true)
                            {
                                boolean same = false;
                                if (args != null && args.length == 1 && proxy == args[0])
                                {
                                    same = true;
                                }
                                return Boolean.valueOf(same);
                            }
                            if ("toString".equals(name) == true)
                            {
                                return "ZaloMorpheRecallConfirm";
                            }
                            return null;
                        }
                        if (args != null && args.length >= 1)
                        {
                            Integer minusOne = Integer.valueOf(-1);
                            if (minusOne.equals(args[0]) == true)
                            {
                                acceptOnce.run();
                            }
                        }
                        return null;
                    }
                }
            );

            firstListenerField.set(paramsObj, listenerProxy);
            secondListenerField.set(paramsObj, listenerProxy);

            showMethod.setAccessible(true);
            showMethod.invoke(builder);
            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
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
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Object findParamsObject(Object builder, Class<?> builderClass) throws IllegalAccessException
    {
        Field[] builderFields = builderClass.getDeclaredFields();
        for (int i = 0; i < builderFields.length; i = i + 1)
        {
            Field field = builderFields[i];
            if (Modifier.isStatic(field.getModifiers()) == true)
            {
                continue;
            }
            field.setAccessible(true);
            Object val = field.get(builder);
            if (val == null || (val instanceof Context) == true)
            {
                continue;
            }
            Class<?> valClass = val.getClass();
            String typeName = valClass.getName();
            if (typeName.startsWith("java.") == true || typeName.startsWith("android.") == true)
            {
                continue;
            }
            return val;
        }
        return null;
    }

    public static boolean shouldHideQuickHeart()
    {
        return ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_QUICK_HEART, false);
    }

    public static boolean isOpenLinksExternallyEnabled()
    {
        return ZaloConfig.getBoolean(ZaloConfig.KEY_OPEN_LINKS_EXTERNALLY, false);
    }

    public static boolean tryOpenExternalLink(Object viewOrHost, String url, Bundle bundle)
    {
        if (isOpenLinksExternallyEnabled() == false)
        {
            return false;
        }
        if (bundle == null || url == null)
        {
            return false;
        }
        if (bundle.containsKey(KEY_SOURCE_LINK) == false)
        {
            return false;
        }
        if (bundle.getBoolean(KEY_FROM_MINI_APP, false) == true)
        {
            return false;
        }
        if (bundle.containsKey(KEY_OA_H5) == true)
        {
            return false;
        }
        if (isWebUrl(url) == false || isZaloOwnedUrl(url) == true)
        {
            return false;
        }

        Context context = resolveContext(viewOrHost);
        if (context == null)
        {
            return false;
        }

        try
        {
            String trimmed = url.trim();
            Uri uri = Uri.parse(trimmed);
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            if ((context instanceof Activity) == false)
            {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static boolean isWebUrl(String url)
    {
        if (url == null)
        {
            return false;
        }
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") == true || lower.startsWith("https://") == true)
        {
            return true;
        }
        return false;
    }

    private static boolean isZaloOwnedUrl(String url)
    {
        try
        {
            String trimmed = url.trim();
            Uri parsed = Uri.parse(trimmed);
            String host = parsed.getHost();
            if (host == null)
            {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            if (lower.endsWith("zalo.me") == true
                || lower.endsWith("zaloapp.com") == true
                || lower.endsWith("zing.vn") == true
                || lower.endsWith("zdn.vn") == true)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static Context resolveContext(Object viewOrHost)
    {
        if ((viewOrHost instanceof Context) == true)
        {
            return (Context) viewOrHost;
        }
        if ((viewOrHost instanceof View) == true)
        {
            View view = (View) viewOrHost;
            Context viewCtx = view.getContext();
            if (viewCtx != null)
            {
                return viewCtx;
            }
        }
        if (viewOrHost != null)
        {
            try
            {
                Class<?> hostClass = viewOrHost.getClass();
                Method getContextMethod = hostClass.getMethod("getContext");
                Object res = getContextMethod.invoke(viewOrHost);
                if ((res instanceof Context) == true)
                {
                    return (Context) res;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return ZaloSignatureBypass.getAppContext();
    }

    public static void putBooleanNoScreenshot(BaseBundle bundle, String key, boolean value)
    {
        if (bundle == null)
        {
            return;
        }
        if (KEY_PREVENT_SCREENSHOT.equals(key) == true)
        {
            bundle.putBoolean(key, false);
        }
        else
        {
            bundle.putBoolean(key, value);
        }
    }

    public static boolean shouldBlockFullscreenEffect(String effectId)
    {
        if ("12030".equals(effectId) == true || "12022".equals(effectId) == true)
        {
            return true;
        }
        return false;
    }

    public static Object getFalseFlow()
    {
        if (sFalseFlow != null)
        {
            return sFalseFlow;
        }
        try
        {
            ClassLoader loader = ChatTweaksHelper.class.getClassLoader();
            Context ctx = ZaloSignatureBypass.getAppContext();
            if (ctx != null)
            {
                ClassLoader ctxLoader = ctx.getClassLoader();
                if (ctxLoader != null)
                {
                    loader = ctxLoader;
                }
            }
            Class<?> flowKt = Class.forName("kotlinx.coroutines.flow.FlowKt", false, loader);
            Method[] methods = flowKt.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method method = methods[i];
                if ("flowOf".equals(method.getName()) == false)
                {
                    continue;
                }
                if (method.getParameterCount() != 1)
                {
                    continue;
                }
                method.setAccessible(true);
                Class<?>[] paramTypes = method.getParameterTypes();
                Class<?> paramType = paramTypes[0];
                if (paramType.isArray() == false && paramType.isPrimitive() == true)
                {
                    continue;
                }
                Object argument;
                if (paramType.isArray() == true)
                {
                    argument = new Object[] { Boolean.FALSE };
                }
                else
                {
                    argument = Boolean.FALSE;
                }
                Object value = method.invoke(null, argument);
                if (value != null)
                {
                    sFalseFlow = value;
                    return value;
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return sFalseFlow;
    }
}
