package io.github.huutien113.extension.zalo.media;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.File;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.chat.PeerJniBridge;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;

public final class CallRecorderHelper
{
    private static final int CALL_STATE_CONFIRMED = 5;
    private static final long WAV_READY_TIMEOUT_MS = 5000L;
    private static final long WAV_READY_POLL_MS = 120L;

    private static final Map<Long, Session> SESSIONS = new ConcurrentHashMap<Long, Session>();
    private static final Map<Object, Long> CALLBACK_HANDLES = Collections.synchronizedMap(new WeakHashMap<Object, Long>());
    private static final ExecutorService FINALIZER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ThreadLocal<Object> PENDING_CB_TARGET = new ThreadLocal<Object>();
    private static final ThreadLocal<Integer> PENDING_CB_STATE = new ThreadLocal<Integer>();
    private static volatile boolean sInitialized = false;
    private static volatile Context sContext = null;

    private static final class Session
    {
        final long peerHandle;
        volatile String direction = "unknown";
        volatile String partnerName = "";
        volatile long startTime = 0L;
        volatile File file = null;
        volatile boolean started = false;

        Session(long peerHandle)
        {
            this.peerHandle = peerHandle;
        }
    }

    private CallRecorderHelper()
    {
    }

    public static synchronized void init()
    {
        init(null);
    }

    public static synchronized void init(Context context)
    {
        if (context != null)
        {
            sContext = context;
        }
        if (sInitialized == true)
        {
            return;
        }
        sInitialized = true;
        PeerJniBridge.registerListener(new PeerJniBridge.PeerJniListener()
        {
            @Override
            public void onMakeCall(long handle, long callerId, String info)
            {
                if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CALL_RECORDING, false) == true)
                {
                    Session session = getOrCreateSession(handle);
                    session.direction = "outgoing";
                }
            }

            @Override
            public void onIncomingCall(long handle, long peerId, long callId, String name, String avatar, String extra)
            {
                if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CALL_RECORDING, false) == true)
                {
                    Session session = getOrCreateSession(handle);
                    session.direction = "incoming";
                }
            }

            @Override
            public void onRegisterCallback(long handle, Object callback)
            {
                if (callback != null)
                {
                    CALLBACK_HANDLES.put(callback, Long.valueOf(handle));
                }
            }

            @Override
            public void onSetCallState(long handle, int state)
            {
                if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CALL_RECORDING, false) == true && state == CALL_STATE_CONFIRMED)
                {
                    start(handle);
                }
            }

            @Override
            public void onBeforeCallEnd(long handle)
            {
                if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CALL_RECORDING, false) == true)
                {
                    stop(handle);
                }
            }

            @Override
            public void onAfterCallEnd(long handle)
            {
            }
        });
    }

    public static void onCallbackCallStateEnter(Object callback, int state)
    {
        PENDING_CB_TARGET.set(callback);
        PENDING_CB_STATE.set(Integer.valueOf(state));
    }

    public static void onCallbackCallStateExit()
    {
        Object callback = PENDING_CB_TARGET.get();
        Integer stateObj = PENDING_CB_STATE.get();
        PENDING_CB_TARGET.remove();
        PENDING_CB_STATE.remove();
        if (callback != null && stateObj != null)
        {
            onCallbackCallState(callback, stateObj.intValue());
        }
    }

    public static void onCallbackCallState(Object callback, int state)
    {
        init(null);
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CALL_RECORDING, false) == false || callback == null)
        {
            return;
        }
        Long handle = CALLBACK_HANDLES.get(callback);
        if (handle != null && state == CALL_STATE_CONFIRMED)
        {
            start(handle.longValue());
        }
    }

    private static Session getOrCreateSession(long peerHandle)
    {
        Session session = SESSIONS.get(Long.valueOf(peerHandle));
        if (session == null)
        {
            Session newSession = new Session(peerHandle);
            Session existing = SESSIONS.putIfAbsent(Long.valueOf(peerHandle), newSession);
            if (existing != null)
            {
                return existing;
            }
            return newSession;
        }
        return session;
    }

    private static ClassLoader getAppClassLoader()
    {
        ClassLoader loader = CallRecorderHelper.class.getClassLoader();
        Context ctx = getContext();
        if (ctx != null && ctx.getClassLoader() != null)
        {
            loader = ctx.getClassLoader();
        }
        return loader;
    }

    private static String getPartnerName()
    {
        String metaVoip = SettingsBridge.getMeta("callRecorderVoipClass");
        String metaGetInst = SettingsBridge.getMeta("callRecorderGetInstanceMethod");
        String metaGetInfo = SettingsBridge.getMeta("callRecorderGetInfoMethod");
        String metaGetName = SettingsBridge.getMeta("callRecorderGetNameMethod");
        if (metaVoip != null && metaVoip.length() > 0 &&
            metaGetInst != null && metaGetInst.length() > 0 &&
            metaGetInfo != null && metaGetInfo.length() > 0)
        {
            String name = getPartnerNameFromClass(metaVoip, metaGetInst, metaGetInfo, metaGetName);
            if (name.isEmpty() == false)
            {
                return name;
            }
        }
        String fallback1 = getPartnerNameFromClass("v2w", "d", "c", "d");
        if (fallback1.isEmpty() == false)
        {
            return fallback1;
        }
        return getPartnerNameFromClass("vsv", "d", "c", "d");
    }

    private static String getPartnerNameFromClass(String className, String getInstanceName, String getInfoName, String getNameMethod)
    {
        ClassLoader loader = getAppClassLoader();
        if (loader == null)
        {
            return "";
        }
        try
        {
            Class<?> voipClass = Class.forName(className, false, loader);
            Method instMethod = voipClass.getDeclaredMethod(getInstanceName);
            instMethod.setAccessible(true);
            Object voipInstance = instMethod.invoke(null);
            if (voipInstance == null)
            {
                return "";
            }
            Method infoMethod = voipClass.getDeclaredMethod(getInfoName);
            infoMethod.setAccessible(true);
            Object umsInstance = infoMethod.invoke(voipInstance);
            if (umsInstance == null)
            {
                return "";
            }
            if (getNameMethod != null && getNameMethod.length() > 0)
            {
                try
                {
                    Method nameM = umsInstance.getClass().getDeclaredMethod(getNameMethod);
                    nameM.setAccessible(true);
                    Object nameObj = nameM.invoke(umsInstance);
                    if ((nameObj instanceof String) == true)
                    {
                        String nameStr = ((String) nameObj).trim();
                        if (nameStr.isEmpty() == false)
                        {
                            return nameStr;
                        }
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            try
            {
                Method dMethodUms = umsInstance.getClass().getDeclaredMethod("d");
                dMethodUms.setAccessible(true);
                Object nameObj = dMethodUms.invoke(umsInstance);
                if ((nameObj instanceof String) == true)
                {
                    String nameStr = ((String) nameObj).trim();
                    if (nameStr.isEmpty() == false)
                    {
                        return nameStr;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
            try
            {
                Field gField = umsInstance.getClass().getDeclaredField("g");
                gField.setAccessible(true);
                Object gObj = gField.get(umsInstance);
                if ((gObj instanceof String) == true)
                {
                    String gStr = ((String) gObj).trim();
                    if (gStr.isEmpty() == false)
                    {
                        return gStr;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        catch (Throwable ignored)
        {
        }
        return "";
    }

    private static Context getContext()
    {
        if (sContext != null)
        {
            return sContext;
        }
        Context ctx = ZaloSignatureBypass.getAppContext();
        if (ctx != null)
        {
            return ctx;
        }
        try
        {
            Class<?> clazz = Class.forName("android.app.ActivityThread");
            Method method = clazz.getMethod("currentApplication");
            return (Context) method.invoke(null);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static void start(long peerHandle)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CALL_RECORDING, false) == false)
        {
            return;
        }
        Session session = getOrCreateSession(peerHandle);
        synchronized (session)
        {
            if (session.started == true)
            {
                return;
            }
            Context context = getContext();
            if (context == null)
            {
                return;
            }
            File directory = CallRecordingStore.directory(context);
            if (directory.exists() == false && directory.mkdirs() == false)
            {
                return;
            }
            if (session.partnerName == null || session.partnerName.isEmpty() == true)
            {
                String currentPartner = getPartnerName();
                if (currentPartner.isEmpty() == false)
                {
                    session.partnerName = currentPartner;
                }
            }
            if (session.startTime == 0L)
            {
                session.startTime = System.currentTimeMillis();
            }
            String filePartner = session.partnerName;
            if (filePartner == null || filePartner.isEmpty() == true)
            {
                filePartner = "Unknown";
            }
            session.file = CallRecordingStore.newRecordingFile(context, filePartner, session.startTime);
            try
            {
                PeerJniBridge.startRecordAudio(peerHandle, true, session.file.getAbsolutePath());
                session.started = true;
            }
            catch (Throwable ignored)
            {
                if (session.file != null)
                {
                    session.file.delete();
                }
                session.file = null;
            }
        }
    }

    private static void stop(long peerHandle)
    {
        Session session = SESSIONS.remove(Long.valueOf(peerHandle));
        if (session == null)
        {
            return;
        }
        File file = null;
        String partnerName = "";
        long startTime = 0L;
        synchronized (session)
        {
            if (session.started == false)
            {
                return;
            }
            session.started = false;
            file = session.file;
            partnerName = session.partnerName;
            startTime = session.startTime;
            session.file = null;
            try
            {
                String filePath = "";
                if (file != null)
                {
                    filePath = file.getAbsolutePath();
                }
                PeerJniBridge.startRecordAudio(peerHandle, false, filePath);
            }
            catch (Throwable ignored)
            {
            }
        }
        if (partnerName == null || partnerName.isEmpty() == true || "unknown".equalsIgnoreCase(partnerName) == true)
        {
            String currentPartner = getPartnerName();
            if (currentPartner.isEmpty() == false)
            {
                partnerName = currentPartner;
            }
        }
        if (file != null)
        {
            final File recorded = file;
            final String finalPartner = partnerName;
            final long finalStartTime = startTime;
            FINALIZER.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    finalizeRecording(recorded, finalPartner, finalStartTime);
                }
            });
        }
    }

    private static void finalizeRecording(File source, String partnerName, long startTime)
    {
        if (awaitNativeWav(source) == false)
        {
            source.delete();
            return;
        }
        String finalName = partnerName;
        if (finalName == null || finalName.isEmpty() == true || "unknown".equalsIgnoreCase(finalName) == true)
        {
            String current = getPartnerName();
            if (current.isEmpty() == false)
            {
                finalName = current;
            }
        }
        if (finalName == null || finalName.isEmpty() == true)
        {
            finalName = "Unknown";
        }
        long timestamp = startTime;
        if (timestamp == 0L)
        {
            timestamp = System.currentTimeMillis();
        }
        String targetName = "Zalo_" + CallRecordingStore.safeName(finalName) + "_" + CallRecordingStore.formatDate(timestamp) + ".wav";
        File targetFile = new File(source.getParentFile(), targetName);
        if (targetFile.getAbsolutePath().equals(source.getAbsolutePath()) == false && targetFile.exists() == false)
        {
            source.renameTo(targetFile);
        }
        MAIN_HANDLER.post(new Runnable()
        {
            @Override
            public void run()
            {
                Context context = getContext();
                if (context != null)
                {
                    String msg = "Đã ghi âm cuộc gọi";
                    if (ZaloStrings.isEnglish(context) == true)
                    {
                        msg = "Call recorded";
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private static boolean awaitNativeWav(File file)
    {
        long deadline = System.currentTimeMillis() + WAV_READY_TIMEOUT_MS;
        long previous = -1L;
        int stable = 0;
        while (System.currentTimeMillis() <= deadline)
        {
            long length = -1L;
            if (file.isFile() == true)
            {
                length = file.length();
            }
            if (length > 44L)
            {
                if (length == previous)
                {
                    stable = stable + 1;
                    if (stable >= 2)
                    {
                        break;
                    }
                }
                else
                {
                    stable = 0;
                }
            }
            previous = length;
            try
            {
                Thread.sleep(WAV_READY_POLL_MS);
            }
            catch (InterruptedException interrupted)
            {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        if (file.isFile() == false || file.length() <= 44L)
        {
            return false;
        }
        repairWavHeader(file);
        return true;
    }

    private static void repairWavHeader(File file)
    {
        RandomAccessFile raf = null;
        try
        {
            raf = new RandomAccessFile(file, "rw");
            if (raf.length() < 44L)
            {
                raf.close();
                return;
            }
            byte[] header = new byte[44];
            raf.readFully(header);
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F' ||
                header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E')
            {
                raf.close();
                return;
            }
            int riffSize = (int) (raf.length() - 8L);
            int dataSize = (int) (raf.length() - 44L);
            writeLittleEndian(header, 4, riffSize);
            writeLittleEndian(header, 40, dataSize);
            raf.seek(0L);
            raf.write(header);
            raf.close();
        }
        catch (Throwable ignored)
        {
            if (raf != null)
            {
                try
                {
                    raf.close();
                }
                catch (Throwable ignored2)
                {
                }
            }
        }
    }

    private static void writeLittleEndian(byte[] target, int offset, int value)
    {
        target[offset] = (byte) (value & 0xff);
        target[offset + 1] = (byte) ((value >> 8) & 0xff);
        target[offset + 2] = (byte) ((value >> 16) & 0xff);
        target[offset + 3] = (byte) ((value >> 24) & 0xff);
    }
}
