package io.github.huutien113.extension.zalo.notifications;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.chat.AntiRecallHelper;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class NotificationHelper
{
    private static final String LOG_TAG = "HTZaloPatches";
    private static final String ACTION_MARK_READ = "io.github.huutien113.extension.zalo.action.MARK_READ";
    private static final String ACTION_MARK_ALL_READ = "io.github.huutien113.extension.zalo.action.MARK_ALL_READ";
    private static final String RECEIVER = "com.zing.zalo.receiver.ZaloReceiver";
    private static final String KEY_TYPE = "EXTRA_KEY_TYPE";
    private static final String KEY_SUB_TYPE = "EXTRA_KEY_SUB_TYPE";

    private static final String EXTRA_CONV_ID = "io.github.huutien113.extension.zalo.extra.CONV_ID";
    private static final String EXTRA_TYPE = "io.github.huutien113.extension.zalo.extra.TYPE";
    private static final String EXTRA_SUB_TYPE = "io.github.huutien113.extension.zalo.extra.SUB_TYPE";
    private static final String EXTRA_NOTIFICATION_ID = "io.github.huutien113.extension.zalo.extra.NOTIFICATION_ID";
    private static final String EXTRA_ACCOUNT = "io.github.huutien113.extension.zalo.extra.ACCOUNT";
    private static final String ACTION_MARKER = "io.github.huutien113.extension.zalo.extra.MARK_READ_ACTION";

    private static final int REQUEST_CODE_SALT = 0x4E5A4D52;
    private static final int REQUEST_CODE_MARK_ALL = 0x4E5A4D41;

    private static final Set<String> CONVERSATION_TYPES = new HashSet<String>(Arrays.asList(
        "chat_1_1", "chat_group", "hidden", "chat_reaction", "group_reaction", "message_error",
        "miss_call_zalo", "miss_call_stranger_zalo"));
    private static final Set<String> GROUP_EVENT_TYPES = new HashSet<String>(Arrays.asList(
        "change_background", "change_group_info", "create_poll", "add_member", "set_admin"));

    private static final ThreadLocal<Long> LAST_SEEN_TS = new ThreadLocal<Long>();
    private static final Map<String, Long> LAST_ALERT_TIME_MS = new LinkedHashMap<String, Long>();

    private NotificationHelper()
    {
    }

    public static void onExactLastSeenEnter(long ts)
    {
        LAST_SEEN_TS.set(Long.valueOf(ts));
    }

    public static String onExactLastSeenExit(String original)
    {
        Long tsObj = LAST_SEEN_TS.get();
        LAST_SEEN_TS.remove();
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_SHOW_EXACT_LAST_SEEN, false) == false)
        {
            return original;
        }
        if (tsObj == null)
        {
            return original;
        }
        long lastSeenMs = tsObj.longValue();
        if (lastSeenMs <= 0L)
        {
            return original;
        }
        try
        {
            long nowMs = System.currentTimeMillis();
            Calendar lastCal = Calendar.getInstance();
            lastCal.setTimeInMillis(lastSeenMs);
            Calendar nowCal = Calendar.getInstance();
            nowCal.setTimeInMillis(nowMs);

            boolean sameDay = false;
            if (lastCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
                && lastCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR))
            {
                sameDay = true;
            }

            if (sameDay == true)
            {
                long diffMs = nowMs - lastSeenMs;
                if (diffMs < 3600000L)
                {
                    return original;
                }
                String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(lastSeenMs));
                if (ZaloStrings.isEnglish(null) == true)
                {
                    return "Last seen at " + timeStr + " today";
                }
                return "Truy cập lúc " + timeStr + " hôm nay";
            }

            Calendar yesterdayCal = Calendar.getInstance();
            yesterdayCal.setTimeInMillis(nowMs);
            yesterdayCal.add(Calendar.DAY_OF_YEAR, -1);

            boolean isYesterday = false;
            if (lastCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR)
                && lastCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR))
            {
                isYesterday = true;
            }

            if (isYesterday == true)
            {
                String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(lastSeenMs));
                if (ZaloStrings.isEnglish(null) == true)
                {
                    return "Last seen at " + timeStr + " yesterday";
                }
                return "Truy cập lúc " + timeStr + " hôm qua";
            }

            String dateTimeStr = new SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.getDefault()).format(new Date(lastSeenMs));
            if (ZaloStrings.isEnglish(null) == true)
            {
                return "Last seen " + dateTimeStr;
            }
            return "Truy cập " + dateTimeStr;
        }
        catch (Throwable ignored)
        {
            return original;
        }
    }

    public static boolean shouldBlockMentionAll(Object arg0, Object arg1)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_MUTE_MENTION_ALL, false) == false)
        {
            return false;
        }
        try
        {
            if (isBlockedInputHolder(arg0) == true)
            {
                return true;
            }
            if (isBlockedInputHolder(arg1) == true)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static boolean isBlockedInputHolder(Object argument)
    {
        if (argument == null)
        {
            return false;
        }
        String text = String.valueOf(argument);
        if (text.startsWith("InputDataHolder(") == false)
        {
            return false;
        }
        boolean mentionAll = hasTrueFlag(text, "isMentionAll");
        boolean mentionMe = hasTrueFlag(text, "isMentionMe");
        boolean muted = hasTrueFlag(text, "isMutedChat");
        boolean allowed = hasTrueFlag(text, "isAllowedByMuteMentionException");
        if (mentionAll == true && mentionMe == true && (muted == true || allowed == true))
        {
            return true;
        }
        return false;
    }

    private static boolean hasTrueFlag(String text, String name)
    {
        String marker = name + "=";
        int start = text.indexOf(marker);
        if (start < 0)
        {
            return false;
        }
        start = start + marker.length();
        return text.startsWith("true", start);
    }

    public static boolean shouldBlockPromoChannel(Object channel)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_PROMO_NOTIFICATION_FILTER, false) == false)
        {
            return false;
        }
        if (channel == null)
        {
            return false;
        }
        if ((channel instanceof Enum) == true)
        {
            String name = ((Enum<?>) channel).name();
            if ("SOCIAL_STORY".equals(name) == true || "ZALO_VIDEO".equals(name) == true)
            {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldBlockPromoNotification(Notification notification)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_PROMO_NOTIFICATION_FILTER, false) == false)
        {
            return false;
        }
        if (notification == null)
        {
            return false;
        }
        try
        {
            if (Build.VERSION.SDK_INT >= 26)
            {
                String channelId = notification.getChannelId();
                if (channelId != null)
                {
                    String lowerChannel = channelId.toLowerCase(Locale.ROOT);
                    if (lowerChannel.contains("social_story") == true || lowerChannel.contains("zalo_video") == true)
                    {
                        return true;
                    }
                }
            }
            Bundle extras = notification.extras;
            if (extras != null)
            {
                String type = extras.getString("EXTRA_KEY_TYPE");
                if (type != null)
                {
                    String lowerType = type.toLowerCase(Locale.ROOT);
                    if ("zalo_video".equals(lowerType) == true
                        || "zalo_video_reminder".equals(lowerType) == true
                        || "new_story".equals(lowerType) == true
                        || "story_reaction".equals(lowerType) == true
                        || "story_archive".equals(lowerType) == true
                        || "like_comment".equals(lowerType) == true
                        || "like".equals(lowerType) == true
                        || "comment".equals(lowerType) == true
                        || "new_feed".equals(lowerType) == true
                        || "birthday".equals(lowerType) == true
                        || "memory".equals(lowerType) == true
                        || "miss_multiple_feeds".equals(lowerType) == true
                        || "music_profile".equals(lowerType) == true)
                    {
                        return true;
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static boolean shouldShowStrangerNotifications()
    {
        return ZaloConfig.getBoolean(ZaloConfig.KEY_STRANGER_NOTIFICATIONS, false);
    }

    public static boolean shouldHideCallHangupToast()
    {
        return ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_CALL_HANGUP_TOAST, false);
    }

    public static void applyCooldown(int id, Notification notification)
    {
        int cooldownSeconds = ZaloConfig.getNotificationCooldownSeconds();
        if (cooldownSeconds <= 0)
        {
            return;
        }
        if (notification == null)
        {
            return;
        }
        try
        {
            if (isCallAlert(notification) == true)
            {
                return;
            }
            Bundle extras = notification.extras;
            String convId = conversationId(extras);
            if (convId == null || convId.isEmpty() == true)
            {
                return;
            }
            long nowMs = System.currentTimeMillis();
            long cooldownMs = (long) cooldownSeconds * 1000L;
            boolean shouldMute = false;
            synchronized (LAST_ALERT_TIME_MS)
            {
                Long prevObj = LAST_ALERT_TIME_MS.get(convId);
                if (prevObj != null)
                {
                    long elapsed = nowMs - prevObj.longValue();
                    if (elapsed >= 0L && elapsed < cooldownMs)
                    {
                        shouldMute = true;
                    }
                }
                if (shouldMute == false)
                {
                    LAST_ALERT_TIME_MS.put(convId, Long.valueOf(nowMs));
                }
            }
            if (shouldMute == true)
            {
                notification.sound = null;
                notification.vibrate = null;
                notification.defaults = notification.defaults & ~(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE);
                notification.flags = notification.flags | Notification.FLAG_ONLY_ALERT_ONCE;
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static boolean isCallAlert(Notification notification)
    {
        if (Notification.CATEGORY_CALL.equals(notification.category) == true)
        {
            return true;
        }
        Bundle extras = notification.extras;
        if (extras != null)
        {
            String type = extras.getString(KEY_TYPE);
            if (type != null)
            {
                String lower = type.toLowerCase(Locale.ROOT);
                if (lower.contains("call") == true && lower.contains("miss_call") == false)
                {
                    return true;
                }
            }
        }
        return false;
    }

    public static void decorateMarkRead(int id, Notification notification)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_NOTIFICATION_MARK_READ, false) == false)
        {
            return;
        }
        try
        {
            if (notification == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N)
            {
                return;
            }
            Bundle extras = notification.extras;
            String convId = conversationId(extras);
            if (convId == null)
            {
                return;
            }
            Context context = ZaloSignatureBypass.getAppContext();
            if (context == null)
            {
                return;
            }

            String type = extras.getString(KEY_TYPE);
            String subType = extras.getString(KEY_SUB_TYPE);
            String account = AntiRecallHelper.getCurrentUserId();

            Intent one = receiverIntent(context, ACTION_MARK_READ, account)
                .putExtra(EXTRA_CONV_ID, convId)
                .putExtra(EXTRA_TYPE, type)
                .putExtra(EXTRA_SUB_TYPE, subType)
                .putExtra(EXTRA_NOTIFICATION_ID, id);
            boolean vietnamese = ZaloStrings.isEnglish(context) == false;
            Notification.Action markRead = buildMarkReadAction(
                context,
                markReadLabel(vietnamese, false),
                PendingIntent.getBroadcast(context, id ^ REQUEST_CODE_SALT, one, pendingIntentFlags()),
                true
            );
            if (markRead == null)
            {
                return;
            }

            Notification.Action markAll = null;
            if (activeConversationCount(context, id, convId) >= 2)
            {
                Intent all = receiverIntent(context, ACTION_MARK_ALL_READ, account);
                markAll = buildMarkReadAction(
                    context,
                    markReadLabel(vietnamese, true),
                    PendingIntent.getBroadcast(context, REQUEST_CODE_MARK_ALL, all, pendingIntentFlags()),
                    false
                );
            }

            List<Notification.Action> replies = new ArrayList<Notification.Action>();
            List<Notification.Action> others = new ArrayList<Notification.Action>();
            if (notification.actions != null)
            {
                for (int i = 0; i < notification.actions.length; i = i + 1)
                {
                    Notification.Action existing = notification.actions[i];
                    if (existing == null || isOurMarkReadAction(existing) == true)
                    {
                        continue;
                    }
                    boolean reply = existing.getRemoteInputs() != null && existing.getRemoteInputs().length > 0;
                    if (reply == true)
                    {
                        replies.add(existing);
                    }
                    else
                    {
                        others.add(existing);
                    }
                }
            }
            List<Notification.Action> result = new ArrayList<Notification.Action>(replies);
            result.add(markRead);
            if (markAll != null)
            {
                result.add(markAll);
            }
            result.addAll(others);
            notification.actions = result.toArray(new Notification.Action[0]);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "decorateMarkRead failed", t);
        }
    }

    public static boolean handleMarkReadReceiver(Context context, final Intent intent)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_NOTIFICATION_MARK_READ, false) == false)
        {
            return false;
        }
        final String action;
        try
        {
            if (intent == null)
            {
                action = null;
            }
            else
            {
                action = intent.getAction();
            }
            if (ACTION_MARK_READ.equals(action) == false && ACTION_MARK_ALL_READ.equals(action) == false)
            {
                return false;
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "handleMarkReadReceiver action check failed", t);
            return false;
        }
        try
        {
            final Context app;
            if (context != null && context.getApplicationContext() != null)
            {
                app = context.getApplicationContext();
            }
            else if (context != null)
            {
                app = context;
            }
            else
            {
                app = ZaloSignatureBypass.getAppContext();
            }
            if (app == null)
            {
                return true;
            }
            final boolean isAll = ACTION_MARK_ALL_READ.equals(action);
            Runnable work = new Runnable()
            {
                @Override
                public void run()
                {
                    processMarkRead(app, intent, isAll);
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper())
            {
                new Thread(work, "notification-mark-read").start();
            }
            else
            {
                work.run();
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "handleMarkReadReceiver dispatch failed", t);
        }
        return true;
    }

    private static void processMarkRead(Context context, Intent intent, boolean all)
    {
        try
        {
            LinkedHashSet<String> convIds = new LinkedHashSet<String>();
            Map<String, Object[]> dismiss = new LinkedHashMap<String, Object[]>();
            if (all == true)
            {
                StatusBarNotification[] active = activeNotifications(context);
                for (int i = 0; i < active.length; i = i + 1)
                {
                    StatusBarNotification sbn = active[i];
                    Bundle sbnExtras = null;
                    if (sbn.getNotification() != null)
                    {
                        sbnExtras = sbn.getNotification().extras;
                    }
                    String convId = conversationId(sbnExtras);
                    if (convId == null)
                    {
                        continue;
                    }
                    convIds.add(convId);
                    dismiss.put(sbn.getTag() + "|" + sbn.getId(), new Object[] { sbn.getTag(), Integer.valueOf(sbn.getId()) });
                }
            }
            else
            {
                String convId = intent.getStringExtra(EXTRA_CONV_ID);
                if (TextUtils.isEmpty(convId) == false)
                {
                    convIds.add(convId);
                }
                int id = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0);
                if (id != 0)
                {
                    dismiss.put("null|" + id, new Object[] { null, Integer.valueOf(id) });
                }
                String type = intent.getStringExtra(EXTRA_TYPE);
                String subType = intent.getStringExtra(EXTRA_SUB_TYPE);
                if (type != null)
                {
                    int hashed = Objects.hash(type, subType);
                    dismiss.put("null|" + hashed, new Object[] { null, Integer.valueOf(hashed) });
                }
            }

            String tappedAccount = intent.getStringExtra(EXTRA_ACCOUNT);
            String account = AntiRecallHelper.getCurrentUserId();
            boolean sameAccount = tappedAccount == null || account == null || tappedAccount.equals(account) == true;
            if (sameAccount == false)
            {
                Log.i(LOG_TAG, "Account changed since notification was posted; dismiss only");
            }
            else if (convIds.isEmpty() == false)
            {
                markRead(context, new ArrayList<String>(convIds));
            }

            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null)
            {
                return;
            }
            Iterator<Object[]> it = dismiss.values().iterator();
            while (it.hasNext() == true)
            {
                Object[] entry = it.next();
                try
                {
                    manager.cancel((String) entry[0], ((Integer) entry[1]).intValue());
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "Notification cancel failed", t);
                }
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "processMarkRead failed", t);
        }
    }

    private static void markRead(Context context, ArrayList<String> ids) throws Exception
    {
        SettingsRegistry.ensureRegistered();
        ClassLoader loader = NotificationHelper.class.getClassLoader();
        if (context != null && context.getClassLoader() != null)
        {
            loader = context.getClassLoader();
        }
        String factoryClass = SettingsBridge.getMeta("markReadFactoryClass");
        String factoryMethod = SettingsBridge.getMeta("markReadFactoryMethod");
        String requestClass = SettingsBridge.getMeta("markReadRequestClass");
        String execMethod = SettingsBridge.getMeta("markReadExecMethod");
        String execParamType = SettingsBridge.getMeta("markReadExecParamType");

        if (factoryClass != null && factoryMethod != null && requestClass != null && execMethod != null
            && factoryClass.isEmpty() == false && factoryMethod.isEmpty() == false
            && requestClass.isEmpty() == false && execMethod.isEmpty() == false)
        {
            Object useCase = Class.forName(factoryClass, false, loader).getMethod(factoryMethod).invoke(null);
            Constructor<?> ctor = Class.forName(requestClass, false, loader).getConstructor(List.class);
            ctor.setAccessible(true);
            Object request = ctor.newInstance(ids);
            Class<?> paramCls = Object.class;
            if (execParamType != null && execParamType.isEmpty() == false)
            {
                try
                {
                    paramCls = Class.forName(execParamType, false, loader);
                }
                catch (Throwable ignored)
                {
                    paramCls = Object.class;
                }
            }
            Method targetMethod = findMethodByNameAndSingleParam(useCase.getClass(), execMethod, paramCls);
            if (targetMethod != null)
            {
                targetMethod.setAccessible(true);
                targetMethod.invoke(useCase, request);
                return;
            }
        }

        String singleClass = SettingsBridge.getMeta("markReadSingleHelperClass");
        String singleMethod = SettingsBridge.getMeta("markReadSingleHelperMethod");
        if (singleClass != null && singleMethod != null
            && singleClass.isEmpty() == false && singleMethod.isEmpty() == false)
        {
            Method m = Class.forName(singleClass, false, loader).getDeclaredMethod(singleMethod, String.class);
            m.setAccessible(true);
            for (int i = 0; i < ids.size(); i = i + 1)
            {
                m.invoke(null, ids.get(i));
            }
        }
    }

    private static Method findMethodByNameAndSingleParam(Class<?> cls, String name, Class<?> paramType)
    {
        try
        {
            return cls.getMethod(name, paramType);
        }
        catch (Throwable ignored)
        {
        }
        Class<?> current = cls;
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if (name.equals(m.getName()) == true && m.getParameterCount() == 1)
                {
                    if (m.getParameterTypes()[0].isAssignableFrom(paramType) == true || m.getParameterTypes()[0] == Object.class)
                    {
                        return m;
                    }
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static String conversationId(Bundle extras)
    {
        if (extras == null)
        {
            return null;
        }
        String type = extras.getString(KEY_TYPE);
        String subType = extras.getString(KEY_SUB_TYPE);
        if (type == null || TextUtils.isEmpty(subType) == true)
        {
            return null;
        }
        if (CONVERSATION_TYPES.contains(type) == true)
        {
            return subType;
        }
        if (GROUP_EVENT_TYPES.contains(type) == true && subType.startsWith("group_") == true)
        {
            return subType;
        }
        return null;
    }

    private static int activeConversationCount(Context context, int postingId, String postingConvId)
    {
        Set<String> convIds = new HashSet<String>();
        convIds.add(postingConvId);
        StatusBarNotification[] active = activeNotifications(context);
        for (int i = 0; i < active.length; i = i + 1)
        {
            StatusBarNotification sbn = active[i];
            if (sbn.getId() == postingId && sbn.getTag() == null)
            {
                continue;
            }
            Bundle sbnExtras = null;
            if (sbn.getNotification() != null)
            {
                sbnExtras = sbn.getNotification().extras;
            }
            String convId = conversationId(sbnExtras);
            if (convId != null)
            {
                convIds.add(convId);
            }
        }
        return convIds.size();
    }

    private static StatusBarNotification[] activeNotifications(Context context)
    {
        try
        {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            StatusBarNotification[] active = null;
            if (manager != null)
            {
                active = manager.getActiveNotifications();
            }
            if (active != null)
            {
                return active;
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "activeNotifications failed", t);
        }
        return new StatusBarNotification[0];
    }

    private static Intent receiverIntent(Context context, String action, String account)
    {
        Intent intent = new Intent(action).setComponent(new ComponentName(context.getPackageName(), RECEIVER));
        if (account != null)
        {
            intent.putExtra(EXTRA_ACCOUNT, account);
        }
        return intent;
    }

    private static int pendingIntentFlags()
    {
        return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    }

    private static String markReadLabel(boolean vietnamese, boolean all)
    {
        if (all == true)
        {
            if (vietnamese == true)
            {
                return "Đánh dấu tất cả đã đọc";
            }
            return "Mark all as read";
        }
        if (vietnamese == true)
        {
            return "Đánh dấu đã đọc";
        }
        return "Mark as read";
    }

    private static Notification.Action buildMarkReadAction(Context context, String label, PendingIntent intent, boolean markRead)
    {
        try
        {
            Icon icon = actionIcon(context);
            if (icon == null)
            {
                icon = Icon.createWithResource(context, android.R.drawable.checkbox_on_background);
            }
            Notification.Action.Builder builder = new Notification.Action.Builder(icon, label, intent);
            Bundle extras = new Bundle();
            extras.putBoolean(ACTION_MARKER, true);
            builder.addExtras(extras);
            if (markRead == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            {
                builder.setSemanticAction(Notification.Action.SEMANTIC_ACTION_MARK_AS_READ);
            }
            return builder.build();
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "buildMarkReadAction failed", t);
            return null;
        }
    }

    private static boolean isOurMarkReadAction(Notification.Action action)
    {
        Bundle extras = action.getExtras();
        if (extras != null && extras.getBoolean(ACTION_MARKER, false) == true)
        {
            return true;
        }
        return false;
    }

    private static Icon actionIcon(Context context)
    {
        try
        {
            int size = Math.round(24f * context.getResources().getDisplayMetrics().density);
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(0xFF979797);
            fill.setStyle(Paint.Style.FILL);
            canvas.drawCircle(size / 2f, size / 2f, size * 0.44f, fill);

            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setColor(Color.WHITE);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(size * 0.09f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            Path check = new Path();
            check.moveTo(size * 0.29f, size * 0.52f);
            check.lineTo(size * 0.45f, size * 0.68f);
            check.lineTo(size * 0.73f, size * 0.36f);
            canvas.drawPath(check, stroke);
            return Icon.createWithBitmap(bitmap);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "actionIcon failed", t);
            return null;
        }
    }
}
