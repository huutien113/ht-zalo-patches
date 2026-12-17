package io.github.huutien113.extension.zalo.chat;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class GroupAndChatExtrasHelper
{
    private static final String PASSCODE_PREF_KEY = "SaveActiveTimePasscodeSetting";
    private static final String PEER_JNI_CLASS = "com.vng.zing.vn.zrtc.PeerJNI";
    private static final long FIRST_DELAY_MS = 800L;
    private static final long SECOND_DELAY_MS = 2500L;
    private static final int STATE_ESTABLISHED = 5;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object TOKEN = new Object();

    private static volatile Field sMyUserIdField = null;

    private static volatile long sActiveHandle = 0L;
    private static volatile Method sPeerSetCallStateMethod = null;
    private static volatile Method sPeerEndCallMethod = null;
    private static volatile Method sPeerForceStopMethod = null;
    private static volatile Method sPeerDeleteMethod = null;
    private static volatile Method sPeerIsVideoCallMethod = null;

    private static volatile Method sUserInfoMethod = null;

    private static volatile Method sQmAddMethod = null;
    private static volatile Method sQmEditMethod = null;
    private static volatile Method sQmRemoveMethod = null;
    private static volatile Method sQmVersionMethod = null;
    private static volatile Field sQmVersionField = null;
    private static volatile boolean sQmResolved = false;
    private static long sLastQuickMessageId = 0L;

    private GroupAndChatExtrasHelper()
    {
    }

    private static ClassLoader getAppClassLoader()
    {
        ClassLoader loader = GroupAndChatExtrasHelper.class.getClassLoader();
        Context ctx = ZaloSignatureBypass.getAppContext();
        if (ctx != null && ctx.getClassLoader() != null)
        {
            loader = ctx.getClassLoader();
        }
        return loader;
    }

    private static String getCurrentUserId()
    {
        try
        {
            Field cached = sMyUserIdField;
            if (cached == null)
            {
                ClassLoader loader = getAppClassLoader();
                Class<?> coreUtility = Class.forName("com.zing.zalocore.CoreUtility", true, loader);
                Field[] fields = coreUtility.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    field.setAccessible(true);
                    if (Modifier.isStatic(field.getModifiers()) == false)
                    {
                        continue;
                    }
                    if (field.getType() == String.class)
                    {
                        Object raw = field.get(null);
                        if ((raw instanceof String) == true)
                        {
                            String value = (String) raw;
                            if (value.matches("\\d+") == true)
                            {
                                cached = field;
                                sMyUserIdField = field;
                                break;
                            }
                        }
                    }
                }
            }
            if (cached != null)
            {
                Object val = cached.get(null);
                if ((val instanceof String) == true)
                {
                    return (String) val;
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return "0";
    }

    public static boolean shouldOverrideTtl()
    {
        return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_TTL_OVERRIDE, false);
    }

    public static long getOverrideTtlMs()
    {
        return ZaloConfig.getMsgTtlMs();
    }

    public static int overridePasscodeGracePref(String key)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_PASSCODE_GRACE, false) == false)
        {
            return -1;
        }
        if (PASSCODE_PREF_KEY.equals(key) == false)
        {
            return -1;
        }
        return ZaloConfig.getPasscodeGraceMs();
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

    public static void onPeerCallState(long handle, int state)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_VIDEO_CALL_VOLUME, false) == false)
        {
            return;
        }
        sActiveHandle = handle;
        if (state == STATE_ESTABLISHED)
        {
            scheduleSpeakerReapply();
        }
    }

    public static void onPeerCallEnd()
    {
        onCallEnded();
    }

    private static void scheduleSpeakerReapply()
    {
        try
        {
            MAIN.removeCallbacksAndMessages(TOKEN);
            MAIN.postAtTime(new Runnable()
            {
                @Override
                public void run()
                {
                    reapplySpeakerRoute();
                }
            }, TOKEN, SystemClock.uptimeMillis() + FIRST_DELAY_MS);
            MAIN.postAtTime(new Runnable()
            {
                @Override
                public void run()
                {
                    reapplySpeakerRoute();
                }
            }, TOKEN, SystemClock.uptimeMillis() + SECOND_DELAY_MS);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void onCallEnded()
    {
        try
        {
            MAIN.removeCallbacksAndMessages(TOKEN);
            sActiveHandle = 0L;
        }
        catch (Throwable ignored)
        {
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void reapplySpeakerRoute()
    {
        try
        {
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_VIDEO_CALL_VOLUME, false) == false)
            {
                return;
            }
            if (sActiveHandle == 0L || PeerJniBridge.isInVideoCall(sActiveHandle) == false)
            {
                return;
            }
            if (headsetInUse() == true)
            {
                return;
            }

            SettingsRegistry.ensureRegistered();
            String routerClassName = SettingsBridge.getMeta("vcvRouterClass");
            String routeMethodName = SettingsBridge.getMeta("vcvRouteMethod");
            String routeEnumName = SettingsBridge.getMeta("vcvRouteEnum");
            String companionFieldName = SettingsBridge.getMeta("vcvCompanionField");
            String companionGetterName = SettingsBridge.getMeta("vcvCompanionGetter");
            if (routerClassName == null || routeMethodName == null || routeEnumName == null
                || companionFieldName == null || companionGetterName == null)
            {
                return;
            }

            ClassLoader loader = getAppClassLoader();
            Class<?> routerClass = Class.forName(routerClassName, false, loader);
            Class<? extends Enum> routeEnumClass = (Class<? extends Enum>) Class.forName(routeEnumName, false, loader);

            Field companionField = routerClass.getDeclaredField(companionFieldName);
            companionField.setAccessible(true);
            Object companionObj = companionField.get(null);
            if (companionObj == null)
            {
                return;
            }

            Method companionGetter = companionObj.getClass().getDeclaredMethod(companionGetterName);
            companionGetter.setAccessible(true);
            Object helper = null;
            if (Modifier.isStatic(companionGetter.getModifiers()) == true)
            {
                helper = companionGetter.invoke(null);
            }
            else
            {
                helper = companionGetter.invoke(companionObj);
            }
            if (helper == null)
            {
                return;
            }

            Enum<?> speaker = Enum.valueOf(routeEnumClass, "SPEAKER");
            Method routeMethod = routerClass.getDeclaredMethod(routeMethodName, routeEnumClass);
            routeMethod.setAccessible(true);
            routeMethod.invoke(helper, speaker);

            invokeNativeChangedStateApplication(loader, speaker);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void invokeNativeChangedStateApplication(ClassLoader loader, Object speaker)
    {
        try
        {
            String clsName = SettingsBridge.getMeta("vcvNativeStateClass");
            String methodName = SettingsBridge.getMeta("vcvNativeStateMethod");
            String paramCountStr = SettingsBridge.getMeta("vcvNativeStateParamCount");
            if (clsName == null || methodName == null || paramCountStr == null)
            {
                return;
            }
            int paramCount = Integer.parseInt(paramCountStr);
            Class<?> targetClass = Class.forName(clsName, false, loader);
            Method[] methods = targetClass.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if (methodName.equals(m.getName()) == false)
                {
                    continue;
                }
                if (Modifier.isStatic(m.getModifiers()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length != paramCount)
                {
                    continue;
                }
                m.setAccessible(true);
                if (paramCount == 0)
                {
                    m.invoke(null);
                    return;
                }
                if (paramCount == 1 && params[0].isInstance(speaker) == true)
                {
                    m.invoke(null, speaker);
                    return;
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static boolean isVideoCall()
    {
        try
        {
            Method m = sPeerIsVideoCallMethod;
            if (m == null)
            {
                m = resolvePeerMethod("zrtc_peer_is_in_video_call", new Class<?>[] { long.class });
                sPeerIsVideoCallMethod = m;
            }
            if (m == null)
            {
                return false;
            }
            Object result = m.invoke(null, Long.valueOf(sActiveHandle));
            if (Boolean.TRUE.equals(result) == true)
            {
                return true;
            }
            return false;
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private static boolean headsetInUse()
    {
        try
        {
            Context context = ZaloSignatureBypass.getAppContext();
            if (context == null)
            {
                return false;
            }
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null)
            {
                return false;
            }
            if (am.isBluetoothScoOn() == true || am.isWiredHeadsetOn() == true)
            {
                return true;
            }
            return false;
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static JSONArray optGroupJsonArray(JSONObject obj, String key)
    {
        if (obj == null)
        {
            return null;
        }
        JSONArray arr = obj.optJSONArray(key);
        if (arr == null)
        {
            return null;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_FAKE_GROUP_ROLE, false) == false)
        {
            return arr;
        }
        if (ZaloConfig.getFakeGroupRoleLevel() != 0)
        {
            return arr;
        }
        if ("adminIds".equals(key) == false && "admins".equals(key) == false)
        {
            return arr;
        }
        String userId = getCurrentUserId();
        if (userId.isEmpty() == true || "0".equals(userId) == true)
        {
            return arr;
        }
        if ("adminIds".equals(key) == true)
        {
            for (int i = 0; i < arr.length(); i = i + 1)
            {
                if (String.valueOf(arr.optLong(i)).equals(userId) == true)
                {
                    return arr;
                }
            }
            try
            {
                arr.put(Long.parseLong(userId));
            }
            catch (Throwable ignored)
            {
            }
            return arr;
        }
        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && String.valueOf(o.optLong("id")).equals(userId) == true)
            {
                return arr;
            }
        }
        JSONObject admin = buildAdminObject();
        if (admin != null)
        {
            arr.put(admin);
        }
        return arr;
    }

    private static JSONObject buildAdminObject()
    {
        try
        {
            String info = getCurrentUserInfoJson();
            if (info == null || info.isEmpty() == true)
            {
                return null;
            }
            JSONObject u = new JSONObject(info);
            JSONObject admin = new JSONObject();
            admin.put("id", u.optLong("uid", 0));
            admin.put("dName", u.optString("dpn", ""));
            admin.put("avatar", u.optString("avt", ""));
            admin.put("status", u.optString("stt", ""));
            admin.put("typeContact", 0);
            admin.put("proposalOwner", 1);
            admin.put("inviteInfo", JSONObject.NULL);
            admin.put("globalId", "");
            return admin;
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static String getCurrentUserInfoJson()
    {
        try
        {
            Method m = sUserInfoMethod;
            if (m == null)
            {
                SettingsRegistry.ensureRegistered();
                String clsName = SettingsBridge.getMeta("fgUserInfoClass");
                String methodName = SettingsBridge.getMeta("fgUserInfoMethod");
                if (clsName == null || methodName == null)
                {
                    return "";
                }
                Class<?> cls = Class.forName(clsName, false, getAppClassLoader());
                m = cls.getDeclaredMethod(methodName);
                m.setAccessible(true);
                sUserInfoMethod = m;
            }
            Object res = m.invoke(null);
            if (res != null)
            {
                return res.toString();
            }
        }
        catch (Throwable ignored)
        {
        }
        return "";
    }

    public static String rewriteCreatorIdJson(String jsonString)
    {
        if (jsonString == null)
        {
            return null;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_FAKE_GROUP_ROLE, false) == false)
        {
            return jsonString;
        }
        if (ZaloConfig.getFakeGroupRoleLevel() != 1)
        {
            return jsonString;
        }
        if (jsonString.contains("\"creatorId\":") == false)
        {
            return jsonString;
        }
        if (jsonString.contains(",\"ts\":") == false)
        {
            return jsonString;
        }
        String userId = getCurrentUserId();
        if (userId.isEmpty() == true || "0".equals(userId) == true)
        {
            return jsonString;
        }
        return jsonString.replaceAll("\"creatorId\":\\d+", "\"creatorId\":" + userId);
    }

    public static int getUnlimitedQuickMessageCount()
    {
        return Integer.MAX_VALUE;
    }

    public static boolean isQuickMessageFull()
    {
        return false;
    }

    public static boolean isQuickMessageFeatureEnabled()
    {
        return true;
    }

    private static synchronized void ensureQuickMessageHandlers()
    {
        if (sQmResolved == true)
        {
            return;
        }
        sQmResolved = true;
        try
        {
            SettingsRegistry.ensureRegistered();
            String handlerClassName = SettingsBridge.getMeta("qmHandlerClass");
            String addName = SettingsBridge.getMeta("qmAddMethod");
            String editName = SettingsBridge.getMeta("qmEditMethod");
            String removeName = SettingsBridge.getMeta("qmRemoveMethod");
            String versionName = SettingsBridge.getMeta("qmVersionMethod");
            String versionFieldName = SettingsBridge.getMeta("qmVersionField");
            if (handlerClassName == null || addName == null || editName == null
                || removeName == null || versionName == null || versionFieldName == null)
            {
                return;
            }

            ClassLoader loader = getAppClassLoader();
            Class<?> handlerClass = Class.forName(handlerClassName, false, loader);

            Method addMethod = handlerClass.getDeclaredMethod(addName, long.class, long.class, String.class, JSONObject.class);
            addMethod.setAccessible(true);

            Method editMethod = handlerClass.getDeclaredMethod(editName, long.class, JSONObject.class, long.class, long.class, String.class);
            editMethod.setAccessible(true);

            Method removeMethod = handlerClass.getDeclaredMethod(removeName, long.class, long.class, String.class, ArrayList.class);
            removeMethod.setAccessible(true);

            Method versionMethod = handlerClass.getDeclaredMethod(versionName);
            versionMethod.setAccessible(true);

            Field versionField = versionMethod.getReturnType().getDeclaredField(versionFieldName);
            versionField.setAccessible(true);

            sQmAddMethod = addMethod;
            sQmEditMethod = editMethod;
            sQmRemoveMethod = removeMethod;
            sQmVersionMethod = versionMethod;
            sQmVersionField = versionField;
        }
        catch (Throwable ignored)
        {
            sQmAddMethod = null;
            sQmEditMethod = null;
            sQmRemoveMethod = null;
            sQmVersionMethod = null;
            sQmVersionField = null;
        }
    }

    private static boolean isLocalHandlersReady()
    {
        ensureQuickMessageHandlers();
        if (sQmAddMethod != null && sQmEditMethod != null && sQmRemoveMethod != null
            && sQmVersionMethod != null && sQmVersionField != null)
        {
            return true;
        }
        return false;
    }

    private static Object[] getQuickMessageHead()
    {
        if (isLocalHandlersReady() == false)
        {
            return null;
        }
        try
        {
            Object store = sQmVersionMethod.invoke(null);
            if (store == null)
            {
                return null;
            }
            long value = sQmVersionField.getLong(store);
            String userId = getCurrentUserId();
            return new Object[] { Long.valueOf(value), Long.valueOf(value), userId };
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static synchronized long nextQuickMessageId()
    {
        long id = Math.max(System.currentTimeMillis(), sLastQuickMessageId + 1L);
        sLastQuickMessageId = id;
        return id;
    }

    private static JSONObject buildQuickMessageItem(long id, int type, String keyword, JSONObject message, JSONObject media, long created)
    {
        JSONObject item = new JSONObject();
        try
        {
            item.put("id", id);
            item.put("type", type);
            String kw = keyword;
            if (kw == null)
            {
                kw = "";
            }
            item.put("keyword", kw);
            if (message != null)
            {
                item.put("message", message);
            }
            if (media != null)
            {
                item.put("media", media);
            }
            item.put("createdTime", created);
            item.put("lastModified", System.currentTimeMillis());
        }
        catch (Throwable ignored)
        {
        }
        return item;
    }

    public static boolean handleQuickMessageCreate(String keyword, String text, Object callback)
    {
        Object[] head = getQuickMessageHead();
        if (head == null)
        {
            return false;
        }
        try
        {
            String kw = "";
            if (keyword != null)
            {
                kw = keyword;
            }
            String msgText = "";
            if (text != null)
            {
                msgText = text;
            }
            JSONObject message = new JSONObject();
            message.put("title", msgText);
            JSONObject item = buildQuickMessageItem(nextQuickMessageId(), 0, kw, message, null, System.currentTimeMillis());
            sQmAddMethod.invoke(null, head[0], head[1], head[2], item);
            saveQuickMessage(item);
            return true;
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static boolean handleQuickMessageUpdate(long id, Object rowArg, Object callback)
    {
        Object[] head = getQuickMessageHead();
        if (head == null)
        {
            return false;
        }
        try
        {
            JSONObject item = quickMessageFromRow(rowArg, id);
            if (item == null)
            {
                return false;
            }
            long itemId = item.optLong("id");
            sQmEditMethod.invoke(null, Long.valueOf(itemId), item, head[0], head[1], head[2]);
            saveQuickMessage(item);
            return true;
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static boolean handleQuickMessageDelete(long id, String sessionId)
    {
        Object[] head = getQuickMessageHead();
        if (head == null)
        {
            return false;
        }
        try
        {
            ArrayList<Long> ids = new ArrayList<Long>();
            ids.add(Long.valueOf(id));
            sQmRemoveMethod.invoke(null, head[0], head[1], head[2], ids);
            removeQuickMessage(id);
            return true;
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static boolean shouldSkipQuickMessageSync()
    {
        return isLocalHandlersReady();
    }

    private static JSONObject quickMessageFromRow(Object row, long id)
    {
        if (row == null)
        {
            return null;
        }
        int type = 0;
        String keyword = "";
        long created = 0L;
        JSONObject message = null;
        try
        {
            Class<?> typeClass = row.getClass();
            while (typeClass != null)
            {
                Field[] fields = typeClass.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    if (Modifier.isStatic(field.getModifiers()) == true)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    Object value = field.get(row);
                    Class<?> kind = field.getType();
                    if (kind == int.class && (value instanceof Number) == true)
                    {
                        type = ((Number) value).intValue();
                    }
                    else if (kind == long.class && (value instanceof Number) == true)
                    {
                        created = ((Number) value).longValue();
                    }
                    else if (kind == String.class && value != null)
                    {
                        keyword = value.toString();
                    }
                    else if (value != null && message == null)
                    {
                        message = rowFieldToJson(value);
                    }
                }
                typeClass = typeClass.getSuperclass();
            }
        }
        catch (Throwable ignored)
        {
            return null;
        }
        long time = created;
        if (time <= 0L)
        {
            time = System.currentTimeMillis();
        }
        return buildQuickMessageItem(id, type, keyword, message, null, time);
    }

    private static JSONObject rowFieldToJson(Object value)
    {
        Method[] methods = value.getClass().getMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method method = methods[i];
            if (method.getParameterCount() == 0 && method.getReturnType() == JSONObject.class)
            {
                try
                {
                    return (JSONObject) method.invoke(value);
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return null;
    }

    private static File quickMessageStoreFile()
    {
        Context ctx = ZaloSignatureBypass.getAppContext();
        if (ctx == null)
        {
            return null;
        }
        File filesDir = ctx.getFilesDir();
        if (filesDir == null)
        {
            return null;
        }
        return new File(filesDir, "quick_messages.json");
    }

    private static void saveQuickMessage(JSONObject item)
    {
        if (item == null)
        {
            return;
        }
        try
        {
            JSONArray items = readQuickMessages();
            long id = item.optLong("id");
            for (int i = 0; i < items.length(); i = i + 1)
            {
                JSONObject existing = items.optJSONObject(i);
                if (existing != null && existing.optLong("id") == id)
                {
                    items.put(i, item);
                    writeQuickMessages(items);
                    return;
                }
            }
            items.put(item);
            writeQuickMessages(items);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void removeQuickMessage(long id)
    {
        try
        {
            JSONArray items = readQuickMessages();
            JSONArray kept = new JSONArray();
            for (int i = 0; i < items.length(); i = i + 1)
            {
                JSONObject item = items.optJSONObject(i);
                if (item == null || item.optLong("id") != id)
                {
                    kept.put(item);
                }
            }
            writeQuickMessages(kept);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static JSONArray readQuickMessages()
    {
        File file = quickMessageStoreFile();
        if (file == null || file.exists() == false)
        {
            return new JSONArray();
        }
        BufferedReader reader = null;
        try
        {
            StringBuilder content = new StringBuilder();
            reader = new BufferedReader(new FileReader(file));
            String line = reader.readLine();
            while (line != null)
            {
                content.append(line);
                line = reader.readLine();
            }
            return new JSONArray(content.toString());
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (reader != null)
            {
                try
                {
                    reader.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return new JSONArray();
    }

    private static void writeQuickMessages(JSONArray items)
    {
        File file = quickMessageStoreFile();
        if (file == null)
        {
            return;
        }
        FileWriter writer = null;
        try
        {
            writer = new FileWriter(file);
            writer.write(items.toString());
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (writer != null)
            {
                try
                {
                    writer.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }
}
