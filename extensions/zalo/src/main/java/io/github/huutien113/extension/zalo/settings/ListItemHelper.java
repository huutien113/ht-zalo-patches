package io.github.huutien113.extension.zalo.settings;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

public final class ListItemHelper
{
    public interface BooleanCallback
    {
        void onChanged(boolean value);
    }

    private static Class<?> sListItemSettingClass = null;
    private static Class<?> sListItemClass = null;
    private static Class<?> sZButtonClass = null;

    private ListItemHelper()
    {
    }

    private static void ensureClasses(ClassLoader loader) throws ClassNotFoundException
    {
        if (sListItemSettingClass == null)
        {
            sListItemSettingClass = Class.forName("com.zing.zalo.ui.settings.widget.ListItemSetting", false, loader);
        }
        if (sListItemClass == null)
        {
            sListItemClass = Class.forName("com.zing.zalo.zdesign.component.ListItem", false, loader);
        }
        if (sZButtonClass == null)
        {
            sZButtonClass = Class.forName("com.zing.zalo.zdesign.component.Button", false, loader);
        }
    }

    public static RelativeLayout createListItem(Context context) throws Exception
    {
        ensureClasses(context.getClassLoader());
        Constructor<?> ctor = sListItemSettingClass.getConstructor(Context.class);
        RelativeLayout item = (RelativeLayout) ctor.newInstance(context);
        Method onFinishInflate = sListItemSettingClass.getDeclaredMethod("onFinishInflate");
        onFinishInflate.setAccessible(true);
        onFinishInflate.invoke(item);
        setIdTracking(item, "");
        return item;
    }

    public static void setTitle(RelativeLayout item, String title) throws Exception
    {
        Method m = item.getClass().getMethod("setTitle", CharSequence.class);
        m.invoke(item, title);
    }

    public static void setSubtitle(RelativeLayout item, String subtitle) throws Exception
    {
        Method m = item.getClass().getMethod("setSubtitle", CharSequence.class);
        m.invoke(item, subtitle);
    }

    public static void setIdTracking(RelativeLayout item, String tracking) throws Exception
    {
        Method m = item.getClass().getMethod("setIdTracking", String.class);
        m.invoke(item, tracking);
    }

    public static void setSwitch(RelativeLayout item, boolean checked) throws Exception
    {
        Method m = item.getClass().getMethod("setSwitch", boolean.class);
        m.invoke(item, Boolean.valueOf(checked));
    }

    public static void setCheckedChangeListener(RelativeLayout item, final BooleanCallback callback) throws Exception
    {
        Method[] methods = item.getClass().getMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method m = methods[i];
            if ("setCheckedChangeListener".equals(m.getName()) == false)
            {
                continue;
            }
            Class<?>[] params = m.getParameterTypes();
            if (params.length != 1)
            {
                continue;
            }
            Class<?> listenerType = params[0];
            InvocationHandler handler = new InvocationHandler()
            {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) throws Throwable
                {
                    if (args == null)
                    {
                        return null;
                    }
                    for (int j = 0; j < args.length; j = j + 1)
                    {
                        Object arg = args[j];
                        if ((arg instanceof Boolean) == true)
                        {
                            boolean val = ((Boolean) arg).booleanValue();
                            if (callback != null)
                            {
                                callback.onChanged(val);
                            }
                            break;
                        }
                    }
                    return null;
                }
            };
            Object proxy = Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[] { listenerType }, handler);
            m.invoke(item, proxy);
            return;
        }
    }

    public static void setOnClickListener(RelativeLayout item, View.OnClickListener listener) throws Exception
    {
        Method m = item.getClass().getMethod("setOnClickListener", View.OnClickListener.class);
        m.invoke(item, listener);
    }

    public static void setShowChevronRight(RelativeLayout item, boolean show) throws Exception
    {
        Method m = item.getClass().getMethod("setShowChevronRight", boolean.class);
        m.invoke(item, Boolean.valueOf(show));
    }

    public static void setDividerVisible(RelativeLayout item, boolean visible) throws Exception
    {
        ensureClasses(item.getContext().getClassLoader());
        Method getDivider = sListItemClass.getMethod("getDivider");
        Object obj = getDivider.invoke(item);
        if ((obj instanceof LinearLayout) == true)
        {
            LinearLayout divider = (LinearLayout) obj;
            if (visible == true)
            {
                divider.setVisibility(View.VISIBLE);
            }
            else
            {
                divider.setVisibility(View.GONE);
            }
        }
    }

    public static View createButton(Context context, String text, View.OnClickListener listener) throws Exception
    {
        ensureClasses(context.getClassLoader());
        Constructor<?> ctor = sZButtonClass.getConstructor(Context.class);
        Object btnObj = ctor.newInstance(context);
        Method setText = sZButtonClass.getMethod("setText", CharSequence.class);
        setText.invoke(btnObj, text);
        Method setClick = sZButtonClass.getMethod("setOnClickListener", View.OnClickListener.class);
        setClick.invoke(btnObj, listener);
        return (View) btnObj;
    }
}
