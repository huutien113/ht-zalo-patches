package io.github.huutien113.extension.zalo.privacy;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class PrivacyHookHelper
{
    public static final int ACTION_ALLOW = 0;
    public static final int ACTION_BLOCK = 1;
    public static final int ACTION_FORCE_UNSEEN = 2;

    private static final String LOG_TAG = "HTZaloPatches";

    private static final int CMD_ACK_DIRECT = 102;
    private static final int CMD_ACK_BATCH = 123;
    private static final int CMD_ACK_GROUP = 202;
    private static final int CMD_ACK_DIRECT_V2 = 10113;
    private static final int CMD_ACK_GROUP_V2 = 10213;
    private static final int CMD_SEEN_DIRECT = 107;
    private static final int CMD_SEEN_GROUP = 203;
    private static final int PRIVACY_SETTING_ONLINE_STATUS = 27;
    private static final int SOCKET_TYPE_CHAT = 2000;
    private static final int SOCKET_STATE_AUTHENTICATED = 3;
    private static final long SCHEDULE_SYNC_INTERVAL_MS = 10000L;

    private static final Object ONLINE_LOCK = new Object();
    private static final Object SEARCH_BAR_LOCK = new Object();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ThreadLocal<int[]> SOCKET_STATE_ARGS = new ThreadLocal<int[]>();
    private static final WeakHashMap<Object, List<?>> SEARCH_BAR_ORIGINAL_PROMPTS = new WeakHashMap<Object, List<?>>();
    private static final WeakHashMap<Object, Boolean> SEARCH_BAR_FOCUS_HOOKED = new WeakHashMap<Object, Boolean>();

    private static volatile boolean sInitialized = false;
    private static volatile boolean sSocketReady = false;
    private static volatile boolean sReadingRealLocalOnline = false;
    private static volatile int sLastSentServerOnlineValue = -1;
    private static volatile long sLastSyncAttemptMs = 0L;

    private static volatile Method sSetPrivacyMethod = null;
    private static volatile Method sGetLocalOnlineMethod = null;
    private static volatile Method sSetLocalOnlineMethod = null;
    private static volatile Method sSearchBarApplyMethod = null;

    private static final Runnable NIGHT_OWL_BOUNDARY_RUNNABLE = new Runnable()
    {
        @Override
        public void run()
        {
            refreshNightOwlSearchBars();
            syncServerOnlinePrivacyIfNeeded(false);
        }
    };

    private PrivacyHookHelper()
    {
    }

    public static int handleAckSend(boolean seenFlag, int cmd)
    {
        if (cmd == CMD_SEEN_DIRECT || cmd == CMD_SEEN_GROUP)
        {
            if (ZaloConfig.isEffectiveBlockSendSeen() == true)
            {
                return ACTION_BLOCK;
            }
            return ACTION_ALLOW;
        }
        if (cmd == CMD_ACK_DIRECT || cmd == CMD_ACK_GROUP || cmd == CMD_ACK_DIRECT_V2 || cmd == CMD_ACK_GROUP_V2)
        {
            if (ZaloConfig.isEffectiveHideDeliveryReceipts() == true)
            {
                Log.i(LOG_TAG, "HideDelivery blocked handleAckSend cmd=" + cmd);
                return ACTION_BLOCK;
            }
            if (ZaloConfig.isEffectiveBlockSendSeen() == true && seenFlag == true)
            {
                return ACTION_FORCE_UNSEEN;
            }
        }
        return ACTION_ALLOW;
    }

    public static boolean shouldBlockDeliveryReceipt(String source)
    {
        if (ZaloConfig.isEffectiveHideDeliveryReceipts() == true)
        {
            Log.i(LOG_TAG, "HideDelivery blocked at " + source);
            return true;
        }
        return false;
    }

    public static boolean shouldSpoofLocalOnline()
    {
        ensureInitialized();
        if (sReadingRealLocalOnline == true)
        {
            return false;
        }
        return ZaloConfig.isEffectiveViewOnlinePrivately();
    }

    public static boolean shouldBlockSetLocalOnline(int settingId, int value)
    {
        ensureInitialized();
        if (settingId == PRIVACY_SETTING_ONLINE_STATUS && value == 0 && ZaloConfig.isEffectiveViewOnlinePrivately() == true)
        {
            return true;
        }
        return false;
    }

    public static void onSocketStateEnter(int type, int state)
    {
        SOCKET_STATE_ARGS.set(new int[] { type, state });
    }

    public static void onSocketStateExit()
    {
        int[] args = SOCKET_STATE_ARGS.get();
        SOCKET_STATE_ARGS.remove();
        if (args == null || args.length < 2)
        {
            return;
        }
        int type = args[0];
        int state = args[1];
        if (type == SOCKET_TYPE_CHAT && state == SOCKET_STATE_AUTHENTICATED)
        {
            sSocketReady = true;
            ensureInitialized();
            syncServerOnlinePrivacyIfNeeded(true);
        }
    }

    public static boolean onBeforeSocketSend(int type, int cmd)
    {
        onNativeSendRequest(type);
        if (ZaloConfig.isEffectiveHideDeliveryReceipts() == true)
        {
            if (cmd == CMD_ACK_DIRECT || cmd == CMD_ACK_BATCH || cmd == CMD_ACK_GROUP || cmd == CMD_ACK_DIRECT_V2 || cmd == CMD_ACK_GROUP_V2)
            {
                Log.i(LOG_TAG, "HideDelivery blocked socket cmd=" + cmd + " type=" + type);
                return true;
            }
            if (type == SOCKET_TYPE_CHAT && cmd != 1)
            {
                Log.i(LOG_TAG, "HideDelivery allowed chat socket cmd=" + cmd);
            }
        }
        if (ZaloConfig.isEffectiveBlockSendSeen() == true)
        {
            if (cmd == CMD_SEEN_DIRECT || cmd == CMD_SEEN_GROUP)
            {
                return true;
            }
        }
        return false;
    }

    public static void onNativeSendRequest(int type)
    {
        if (type == SOCKET_TYPE_CHAT)
        {
            sSocketReady = true;
        }
        ensureInitialized();
        long now = System.currentTimeMillis();
        if (now - sLastSyncAttemptMs >= SCHEDULE_SYNC_INTERVAL_MS)
        {
            sLastSyncAttemptMs = now;
            syncServerOnlinePrivacyIfNeeded(false);
        }
    }

    public static void syncServerOnlinePrivacyIfNeeded(boolean force)
    {
        if (sSocketReady == false)
        {
            return;
        }
        Method setPrivacyMethod = resolveSetPrivacyMethod();
        if (setPrivacyMethod == null)
        {
            return;
        }
        boolean nowPrivate = ZaloConfig.isEffectiveViewOnlinePrivately();
        int valueToSend = -1;
        synchronized (ONLINE_LOCK)
        {
            int prev = ZaloConfig.getOnlinePrivacyPrevServerValue();
            if (nowPrivate == true)
            {
                if (prev == -1)
                {
                    boolean wasOn = readLocalShowOnlineStatus();
                    if (wasOn == true)
                    {
                        prev = 1;
                    }
                    else
                    {
                        prev = 0;
                    }
                    ZaloConfig.setOnlinePrivacyPrevServerValue(prev);
                }
                if (prev == 1)
                {
                    if (force == true || sLastSentServerOnlineValue != 0)
                    {
                        sLastSentServerOnlineValue = 0;
                        valueToSend = 0;
                    }
                }
                else
                {
                    sLastSentServerOnlineValue = 0;
                }
            }
            else
            {
                if (prev == 1)
                {
                    ZaloConfig.setOnlinePrivacyPrevServerValue(-1);
                    sLastSentServerOnlineValue = 1;
                    valueToSend = 1;
                }
                else if (prev == 0)
                {
                    ZaloConfig.setOnlinePrivacyPrevServerValue(-1);
                    sLastSentServerOnlineValue = 0;
                }
            }
        }
        if (valueToSend == -1)
        {
            return;
        }
        final int finalValue = valueToSend;
        final Method targetSetPrivacy = setPrivacyMethod;
        Thread syncThread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    Constructor<?> ctor = targetSetPrivacy.getDeclaringClass().getDeclaredConstructor();
                    ctor.setAccessible(true);
                    Object apiInstance = ctor.newInstance();
                    targetSetPrivacy.setAccessible(true);
                    targetSetPrivacy.invoke(apiInstance, Integer.valueOf(PRIVACY_SETTING_ONLINE_STATUS), Integer.valueOf(finalValue), "");
                    if (finalValue == 1)
                    {
                        Method localSetter = resolveSetLocalOnlineMethod();
                        if (localSetter != null)
                        {
                            try
                            {
                                localSetter.setAccessible(true);
                                localSetter.invoke(null, Integer.valueOf(PRIVACY_SETTING_ONLINE_STATUS), Integer.valueOf(finalValue));
                            }
                            catch (Throwable ignored)
                            {
                            }
                        }
                    }
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "syncServerOnlinePrivacyIfNeeded failed", t);
                }
            }
        });
        syncThread.setDaemon(true);
        syncThread.start();
    }

    public static List<?> onSearchBarPrompts(Object searchBarView, List<?> prompts)
    {
        ensureInitialized();
        Context ctx = resolveContext(searchBarView);
        if (searchBarView != null)
        {
            if (prompts != null && isNightOwlPromptList(ctx, prompts) == false)
            {
                ArrayList<Object> snapshot = new ArrayList<Object>(prompts);
                synchronized (SEARCH_BAR_LOCK)
                {
                    SEARCH_BAR_ORIGINAL_PROMPTS.put(searchBarView, snapshot);
                }
            }
            attachWindowFocusRefreshIfNeeded(searchBarView);
        }
        scheduleNextNightOwlBoundaryRefresh();
        if (ZaloConfig.isNightOwlActiveNow() == true)
        {
            return Collections.singletonList(ZaloStrings.tr(ctx, "nightOwlSearchBarPrompt"));
        }
        return null;
    }

    public static void refreshNightOwlSearchBars()
    {
        MAIN_HANDLER.post(new Runnable()
        {
            @Override
            public void run()
            {
                String methodName = SettingsBridge.getMeta("searchBarApplyMethod");
                if (methodName == null || methodName.length() == 0)
                {
                    return;
                }
                ArrayList<Object> bars = new ArrayList<Object>();
                ArrayList<List<?>> origLists = new ArrayList<List<?>>();
                synchronized (SEARCH_BAR_LOCK)
                {
                    Iterator<Map.Entry<Object, List<?>>> iter = SEARCH_BAR_ORIGINAL_PROMPTS.entrySet().iterator();
                    while (iter.hasNext() == true)
                    {
                        Map.Entry<Object, List<?>> entry = iter.next();
                        bars.add(entry.getKey());
                        origLists.add(entry.getValue());
                    }
                }
                boolean active = ZaloConfig.isNightOwlActiveNow();
                for (int i = 0; i < bars.size(); i = i + 1)
                {
                    Object bar = bars.get(i);
                    if (bar == null)
                    {
                        continue;
                    }
                    Method applyMethod = resolveSearchBarApplyMethod(bar, methodName);
                    if (applyMethod == null)
                    {
                        continue;
                    }
                    List<?> orig = origLists.get(i);
                    if (orig == null || orig.isEmpty() == true)
                    {
                        if (active == true)
                        {
                            try
                            {
                                Context barCtx = resolveContext(bar);
                                List<String> promptList = Collections.singletonList(ZaloStrings.tr(barCtx, "nightOwlSearchBarPrompt"));
                                applyMethod.invoke(bar, promptList, Boolean.FALSE);
                            }
                            catch (Throwable t)
                            {
                                Log.e(LOG_TAG, "refreshNightOwlSearchBars active fallback failed", t);
                            }
                        }
                        continue;
                    }
                    try
                    {
                        applyMethod.invoke(bar, new ArrayList<Object>(orig), Boolean.TRUE);
                    }
                    catch (Throwable t)
                    {
                        Log.e(LOG_TAG, "refreshNightOwlSearchBars invoke failed", t);
                    }
                }
                scheduleNextNightOwlBoundaryRefresh();
            }
        });
    }

    public static synchronized void ensureInitialized()
    {
        if (sInitialized == true)
        {
            return;
        }
        sInitialized = true;
        SettingsRegistry.ensureRegistered();
        ZaloConfig.addListener(new ZaloConfig.OnConfigChangedListener()
        {
            @Override
            public void onConfigChanged(String key)
            {
                if (key != null && key.startsWith("night_owl_") == true)
                {
                    syncServerOnlinePrivacyIfNeeded(true);
                    refreshNightOwlSearchBars();
                    scheduleNextNightOwlBoundaryRefresh();
                }
            }
        });
        MAIN_HANDLER.post(new Runnable()
        {
            @Override
            public void run()
            {
                scheduleNextNightOwlBoundaryRefresh();
            }
        });
    }

    private static Context resolveContext(Object viewObj)
    {
        if ((viewObj instanceof View) == true)
        {
            Context viewCtx = ((View) viewObj).getContext();
            if (viewCtx != null)
            {
                return viewCtx;
            }
        }
        return ZaloSignatureBypass.getAppContext();
    }

    private static boolean isNightOwlPromptList(Context ctx, List<?> prompts)
    {
        if (prompts == null || prompts.size() != 1)
        {
            return false;
        }
        Object first = prompts.get(0);
        if (first == null)
        {
            return false;
        }
        String currentPrompt = ZaloStrings.tr(ctx, "nightOwlSearchBarPrompt");
        if (currentPrompt.equals(first) == true)
        {
            return true;
        }
        if ("Night Owl mode".equals(first) == true)
        {
            return true;
        }
        if ("Chế độ cú đêm".equals(first) == true)
        {
            return true;
        }
        return false;
    }

    private static ClassLoader resolveAppClassLoader()
    {
        Context ctx = ZaloSignatureBypass.getAppContext();
        if (ctx != null && ctx.getClassLoader() != null)
        {
            return ctx.getClassLoader();
        }
        return PrivacyHookHelper.class.getClassLoader();
    }

    private static Method resolveSetPrivacyMethod()
    {
        if (sSetPrivacyMethod != null)
        {
            return sSetPrivacyMethod;
        }
        String className = SettingsBridge.getMeta("setPrivacyClass");
        String methodName = SettingsBridge.getMeta("setPrivacyMethod");
        if (className == null || methodName == null)
        {
            return null;
        }
        try
        {
            ClassLoader loader = resolveAppClassLoader();
            Class<?> cls = Class.forName(className, false, loader);
            Method m = cls.getDeclaredMethod(methodName, int.class, int.class, String.class);
            m.setAccessible(true);
            sSetPrivacyMethod = m;
            return m;
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "resolveSetPrivacyMethod failed", t);
        }
        return null;
    }

    private static Method resolveGetLocalOnlineMethod()
    {
        if (sGetLocalOnlineMethod != null)
        {
            return sGetLocalOnlineMethod;
        }
        String className = SettingsBridge.getMeta("getLocalOnlineClass");
        String methodName = SettingsBridge.getMeta("getLocalOnlineMethod");
        if (className == null || methodName == null)
        {
            return null;
        }
        try
        {
            ClassLoader loader = resolveAppClassLoader();
            Class<?> cls = Class.forName(className, false, loader);
            Method m = cls.getDeclaredMethod(methodName);
            m.setAccessible(true);
            sGetLocalOnlineMethod = m;
            return m;
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "resolveGetLocalOnlineMethod failed", t);
        }
        return null;
    }

    private static Method resolveSetLocalOnlineMethod()
    {
        if (sSetLocalOnlineMethod != null)
        {
            return sSetLocalOnlineMethod;
        }
        String className = SettingsBridge.getMeta("setLocalOnlineClass");
        String methodName = SettingsBridge.getMeta("setLocalOnlineMethod");
        if (className == null || methodName == null)
        {
            return null;
        }
        try
        {
            ClassLoader loader = resolveAppClassLoader();
            Class<?> cls = Class.forName(className, false, loader);
            Method m = cls.getDeclaredMethod(methodName, int.class, int.class);
            m.setAccessible(true);
            sSetLocalOnlineMethod = m;
            return m;
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static Method resolveSearchBarApplyMethod(Object bar, String methodName)
    {
        if (sSearchBarApplyMethod != null)
        {
            return sSearchBarApplyMethod;
        }
        try
        {
            Method m = bar.getClass().getDeclaredMethod(methodName, List.class, boolean.class);
            m.setAccessible(true);
            sSearchBarApplyMethod = m;
            return m;
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "resolveSearchBarApplyMethod failed", t);
        }
        return null;
    }

    private static boolean readLocalShowOnlineStatus()
    {
        Method method = resolveGetLocalOnlineMethod();
        if (method != null)
        {
            sReadingRealLocalOnline = true;
            try
            {
                method.setAccessible(true);
                Object res = method.invoke(null);
                if ((res instanceof Boolean) == true)
                {
                    return ((Boolean) res).booleanValue();
                }
            }
            catch (Throwable ignored)
            {
            }
            finally
            {
                sReadingRealLocalOnline = false;
            }
        }
        return true;
    }

    private static void attachWindowFocusRefreshIfNeeded(Object bar)
    {
        if ((bar instanceof View) == false)
        {
            return;
        }
        synchronized (SEARCH_BAR_LOCK)
        {
            if (SEARCH_BAR_FOCUS_HOOKED.containsKey(bar) == true)
            {
                return;
            }
            SEARCH_BAR_FOCUS_HOOKED.put(bar, Boolean.TRUE);
        }
        final View view = (View) bar;
        final ViewTreeObserver.OnWindowFocusChangeListener focusListener = new ViewTreeObserver.OnWindowFocusChangeListener()
        {
            @Override
            public void onWindowFocusChanged(boolean hasFocus)
            {
                if (hasFocus == true)
                {
                    refreshNightOwlSearchBars();
                    syncServerOnlinePrivacyIfNeeded(false);
                }
            }
        };
        if (view.isAttachedToWindow() == true)
        {
            ViewTreeObserver vto = view.getViewTreeObserver();
            if (vto != null && vto.isAlive() == true)
            {
                vto.addOnWindowFocusChangeListener(focusListener);
            }
        }
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener()
        {
            @Override
            public void onViewAttachedToWindow(View attachedView)
            {
                ViewTreeObserver vto = attachedView.getViewTreeObserver();
                if (vto != null && vto.isAlive() == true)
                {
                    vto.removeOnWindowFocusChangeListener(focusListener);
                    vto.addOnWindowFocusChangeListener(focusListener);
                }
                refreshNightOwlSearchBars();
            }

            @Override
            public void onViewDetachedFromWindow(View detachedView)
            {
                ViewTreeObserver vto = detachedView.getViewTreeObserver();
                if (vto != null && vto.isAlive() == true)
                {
                    vto.removeOnWindowFocusChangeListener(focusListener);
                }
            }
        });
    }

    private static void scheduleNextNightOwlBoundaryRefresh()
    {
        MAIN_HANDLER.removeCallbacks(NIGHT_OWL_BOUNDARY_RUNNABLE);
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_NIGHT_OWL_ENABLED, false) == false)
        {
            return;
        }
        int start = ZaloConfig.getNightOwlStartMinutes();
        int end = ZaloConfig.getNightOwlEndMinutes();
        if (start == end)
        {
            return;
        }
        Calendar cal = Calendar.getInstance();
        int nowSec = cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND);
        int nowMs = cal.get(Calendar.MILLISECOND);
        int targetMin = start;
        if (ZaloConfig.isNightOwlActiveNow() == true)
        {
            targetMin = end;
        }
        int diffSec = targetMin * 60 - nowSec;
        if (diffSec <= 0)
        {
            diffSec = diffSec + 86400;
        }
        long delayMs = (long) diffSec * 1000L - (long) nowMs + 500L;
        if (delayMs < 1000L)
        {
            delayMs = 1000L;
        }
        MAIN_HANDLER.postDelayed(NIGHT_OWL_BOUNDARY_RUNNABLE, delayMs);
    }
}
