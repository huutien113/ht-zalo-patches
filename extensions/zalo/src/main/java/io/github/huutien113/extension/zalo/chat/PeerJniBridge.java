package io.github.huutien113.extension.zalo.chat;

import android.content.Context;

import java.lang.reflect.Method;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class PeerJniBridge
{
    public interface PeerJniListener
    {
        void onMakeCall(long handle, long callerId, String info);

        void onIncomingCall(long handle, long peerId, long callId, String name, String avatar, String extra);

        void onRegisterCallback(long handle, Object callback);

        void onSetCallState(long handle, int state);

        void onBeforeCallEnd(long handle);

        void onAfterCallEnd(long handle);
    }

    private static final String PEER_JNI_CLASS = "com.vng.zing.vn.zrtc.PeerJNI";
    private static final CopyOnWriteArrayList<PeerJniListener> LISTENERS = new CopyOnWriteArrayList<PeerJniListener>();

    private static volatile Method sMakeCallMethod = null;
    private static volatile Method sIncomingCallMethod = null;
    private static volatile Method sRegisterCallbackMethod = null;
    private static volatile Method sSetCallStateMethod = null;
    private static volatile Method sEndCallMethod = null;
    private static volatile Method sForceStopMethod = null;
    private static volatile Method sDeleteMethod = null;
    private static volatile Method sIsVideoCallMethod = null;
    private static volatile Method sStartRecordMethod = null;

    private PeerJniBridge()
    {
    }

    private static ClassLoader getAppClassLoader()
    {
        ClassLoader loader = PeerJniBridge.class.getClassLoader();
        Context ctx = ZaloSignatureBypass.getAppContext();
        if (ctx != null && ctx.getClassLoader() != null)
        {
            loader = ctx.getClassLoader();
        }
        return loader;
    }

    public static void registerListener(PeerJniListener listener)
    {
        if (listener == null)
        {
            return;
        }
        if (LISTENERS.contains(listener) == false)
        {
            LISTENERS.add(listener);
        }
    }

    private static Method resolvePeerMethod(String name, Class<?>[] paramTypes)
    {
        try
        {
            Class<?> peerClass = Class.forName(PEER_JNI_CLASS, false, getAppClassLoader());
            Method method = peerClass.getDeclaredMethod(name, paramTypes);
            method.setAccessible(true);
            return method;
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    public static boolean isInVideoCall(long handle)
    {
        try
        {
            Method m = sIsVideoCallMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_is_in_video_call", new Class<?>[] { long.class });
                sIsVideoCallMethod = m;
            }
            if (m == null)
            {
                return false;
            }
            Object result = m.invoke(null, Long.valueOf(handle));
            if ((result instanceof Boolean) == true)
            {
                return ((Boolean) result).booleanValue();
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static void startRecordAudio(long handle, boolean enable, String path)
    {
        try
        {
            Method m = sStartRecordMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_start_record_audio", new Class<?>[] { long.class, boolean.class, String.class });
                sStartRecordMethod = m;
            }
            if (m != null)
            {
                m.invoke(null, Long.valueOf(handle), Boolean.valueOf(enable), path);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static boolean wrapMakeCall(long handle, long targetId, String extra)
    {
        SettingsRegistry.ensureRegistered();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onMakeCall(handle, targetId, extra);
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            Method m = sMakeCallMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_make_call", new Class<?>[] { long.class, long.class, String.class });
                sMakeCallMethod = m;
            }
            if (m != null)
            {
                Object res = m.invoke(null, Long.valueOf(handle), Long.valueOf(targetId), extra);
                if ((res instanceof Boolean) == true)
                {
                    return ((Boolean) res).booleanValue();
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static boolean wrapIncomingCall(long handle, long peerId, long callId, String name, String avatar, String extra)
    {
        SettingsRegistry.ensureRegistered();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onIncomingCall(handle, peerId, callId, name, avatar, extra);
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            Method m = sIncomingCallMethod;
            if (m == null)
            {
                m = resolvePeerMethod(
                    "zrtc_peer_incoming_call",
                    new Class<?>[] { long.class, long.class, long.class, String.class, String.class, String.class }
                );
                sIncomingCallMethod = m;
            }
            if (m != null)
            {
                Object res = m.invoke(
                    null,
                    Long.valueOf(handle),
                    Long.valueOf(peerId),
                    Long.valueOf(callId),
                    name,
                    avatar,
                    extra
                );
                if ((res instanceof Boolean) == true)
                {
                    return ((Boolean) res).booleanValue();
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static void wrapRegisterCallback(long handle, Object callback)
    {
        SettingsRegistry.ensureRegistered();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onRegisterCallback(handle, callback);
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            Method m = sRegisterCallbackMethod;
            if (m == null)
            {
                Class<?> cbClass = Class.forName("com.vng.zing.vn.zrtc.CallCallback", false, getAppClassLoader());
                m = resolvePeerMethod("zrtc_peer_register_callback", new Class<?>[] { long.class, cbClass });
                sRegisterCallbackMethod = m;
            }
            if (m != null)
            {
                m.invoke(null, Long.valueOf(handle), callback);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void wrapSetCallState(long handle, int state)
    {
        SettingsRegistry.ensureRegistered();
        try
        {
            Method m = sSetCallStateMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_set_call_state", new Class<?>[] { long.class, int.class });
                sSetCallStateMethod = m;
            }
            if (m != null)
            {
                m.invoke(null, Long.valueOf(handle), Integer.valueOf(state));
            }
        }
        catch (Throwable ignored)
        {
        }
        GroupAndChatExtrasHelper.onPeerCallState(handle, state);
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onSetCallState(handle, state);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public static void wrapEndCall(long handle, boolean flag)
    {
        SettingsRegistry.ensureRegistered();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onBeforeCallEnd(handle);
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            Method m = sEndCallMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_end_call", new Class<?>[] { long.class, boolean.class });
                sEndCallMethod = m;
            }
            if (m != null)
            {
                m.invoke(null, Long.valueOf(handle), Boolean.valueOf(flag));
            }
        }
        catch (Throwable ignored)
        {
        }
        GroupAndChatExtrasHelper.onPeerCallEnd();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onAfterCallEnd(handle);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public static void wrapForceStop(long handle)
    {
        SettingsRegistry.ensureRegistered();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onBeforeCallEnd(handle);
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            Method m = sForceStopMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_force_stop", new Class<?>[] { long.class });
                sForceStopMethod = m;
            }
            if (m != null)
            {
                m.invoke(null, Long.valueOf(handle));
            }
        }
        catch (Throwable ignored)
        {
        }
        GroupAndChatExtrasHelper.onPeerCallEnd();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onAfterCallEnd(handle);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public static void wrapDeleteCall(long handle)
    {
        SettingsRegistry.ensureRegistered();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onBeforeCallEnd(handle);
            }
            catch (Throwable ignored)
            {
            }
        }
        try
        {
            Method m = sDeleteMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_delete", new Class<?>[] { long.class });
                sDeleteMethod = m;
            }
            if (m != null)
            {
                m.invoke(null, Long.valueOf(handle));
            }
        }
        catch (Throwable ignored)
        {
        }
        GroupAndChatExtrasHelper.onPeerCallEnd();
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            try
            {
                LISTENERS.get(i).onAfterCallEnd(handle);
            }
            catch (Throwable ignored)
            {
            }
        }
    }
}
