package io.github.huutien113.extension.zalo.privacy;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;

public final class OnlineStatusHelper
{
    private static final String LOG_TAG = "HTZaloPatches";

    private static final Object ONLINE_LOCK = new Object();

    private static final Set<String> ONLINE_USERS = new HashSet<String>();

    private static final WeakHashMap<TextView, ChatPresence> CHAT_SUBTITLES = new WeakHashMap<TextView, ChatPresence>();

    private static final WeakHashMap<Object, String> CHAT_TARGETS = new WeakHashMap<Object, String>();

    private static final ThreadLocal<Boolean> CHAT_REFRESH = new ThreadLocal<Boolean>();

    private static long onlineObservedAt;

    private static long lastChatRefresh;

    private static long lastChatAttempt;

    private static String onlineAccount;

    private OnlineStatusHelper()
    {
    }

    private static String currentAccount()
    {
        try
        {
            Class<?> coreClass = Class.forName("com.zing.zalocore.CoreUtility");
            Field accountField = coreClass.getField("i");
            Object account = accountField.get(null);
            if ((account instanceof String) == true)
            {
                return (String) account;
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    public static boolean shouldFetchOnlineStatus()
    {
        if (isOnlineHidden() == true)
        {
            return true;
        }
        if (originalOnlineSharing() == true)
        {
            return true;
        }
        return false;
    }

    public static void traceOnlineResponse(JSONObject data)
    {
        try
        {
            JSONArray onlines = data.optJSONArray("onlines");
            boolean arrayPresent = false;
            int count = -1;
            if (onlines != null)
            {
                arrayPresent = true;
                count = onlines.length();
            }
            Log.i(LOG_TAG, "OnlineStatus onlineResponse sharing=" + originalOnlineSharing()
                + " hidden=" + isOnlineHidden()
                + " hasOnlines=" + data.has("onlines")
                + " arrayPresent=" + arrayPresent
                + " count=" + count);
        }
        catch (RuntimeException ignored)
        {
            Log.w(LOG_TAG, "OnlineStatus onlineResponse probe unavailable");
        }
    }

    public static void traceLastSeenResponse(JSONObject data)
    {
        try
        {
            boolean timestampPositive = false;
            if (data.optLong("timestamp") > 0L)
            {
                timestampPositive = true;
            }
            Log.i(LOG_TAG, "OnlineStatus lastSeenResponse sharing=" + originalOnlineSharing()
                + " hidden=" + isOnlineHidden()
                + " hasTimestamp=" + data.has("timestamp")
                + " timestampPositive=" + timestampPositive
                + " hasVisibility=" + data.has("settingOnlineStatus")
                + " visibility=" + data.optInt("settingOnlineStatus", -1));
        }
        catch (RuntimeException ignored)
        {
            Log.w(LOG_TAG, "OnlineStatus lastSeenResponse probe unavailable");
        }
    }

    public static void traceFriendListResponse(JSONObject data)
    {
        try
        {
            JSONArray onlines = data.optJSONArray("onlines");
            boolean arrayPresent = false;
            int count = -1;
            if (onlines != null)
            {
                arrayPresent = true;
                count = onlines.length();
            }
            Log.i(LOG_TAG, "OnlineStatus friendListResponse sharing=" + originalOnlineSharing()
                + " hidden=" + isOnlineHidden()
                + " arrayPresent=" + arrayPresent
                + " count=" + count);
        }
        catch (RuntimeException ignored)
        {
            Log.w(LOG_TAG, "OnlineStatus friendListResponse probe unavailable");
        }
    }

    public static void updateChatOnlineUsers(JSONObject data)
    {
        Set<String> onlineUsers = new HashSet<String>();
        JSONArray onlines = data.optJSONArray("onlines");
        if (onlines != null)
        {
            for (int index = 0; index < onlines.length(); index = index + 1)
            {
                JSONObject entry = onlines.optJSONObject(index);
                if (entry == null)
                {
                    continue;
                }
                String userId = entry.optString("userId");
                if (TextUtils.isEmpty(userId) == false)
                {
                    onlineUsers.add(userId);
                }
            }
        }
        ArrayList<TextView> views;
        synchronized (ONLINE_LOCK)
        {
            ONLINE_USERS.clear();
            ONLINE_USERS.addAll(onlineUsers);
            onlineObservedAt = SystemClock.elapsedRealtime();
            onlineAccount = currentAccount();
            views = new ArrayList<TextView>(CHAT_SUBTITLES.keySet());
        }
        for (int i = 0; i < views.size(); i = i + 1)
        {
            TextView view = views.get(i);
            ChatPresence presence;
            synchronized (ONLINE_LOCK)
            {
                presence = CHAT_SUBTITLES.get(view);
            }
            if (presence != null)
            {
                final ChatPresence targetPresence = presence;
                view.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        targetPresence.render();
                    }
                });
            }
        }
    }

    public static void setChatPresenceTarget(Object chatView, Bundle arguments)
    {
        String userId = null;
        if (arguments != null)
        {
            userId = arguments.getString("extra_chat_profile_uid");
        }
        synchronized (ONLINE_LOCK)
        {
            if (TextUtils.isEmpty(userId) == true)
            {
                CHAT_TARGETS.remove(chatView);
            }
            else
            {
                CHAT_TARGETS.put(chatView, userId);
            }
        }
    }

    public static void bindChatSubtitle(Object chatView, TextView subtitle)
    {
        if (subtitle == null)
        {
            return;
        }
        synchronized (ONLINE_LOCK)
        {
            String userId = CHAT_TARGETS.get(chatView);
            ChatPresence presence = CHAT_SUBTITLES.get(subtitle);
            if (presence == null)
            {
                presence = new ChatPresence(subtitle);
                CHAT_SUBTITLES.put(subtitle, presence);
            }
            presence.userId = userId;
            presence.start();
        }
    }

    public static boolean isChatOnlineRefresh()
    {
        if (Boolean.TRUE.equals(CHAT_REFRESH.get()) == true)
        {
            return true;
        }
        return false;
    }

    public static long onlineRefreshInterval()
    {
        if (isChatOnlineRefresh() == true)
        {
            return 10000L;
        }
        return 60000L;
    }

    public static void traceChatOnlineDispatch()
    {
        if (isChatOnlineRefresh() == true)
        {
            lastChatRefresh = SystemClock.elapsedRealtime();
            Log.i(LOG_TAG, "OnlineStatus chatRefresh dispatched");
        }
    }

    public static void traceChatOnlineGate(Object repository)
    {
        if (isChatOnlineRefresh() == false)
        {
            return;
        }
        try
        {
            boolean inFlight = repository.getClass().getField("n").getBoolean(repository);
            long requestedAt = repository.getClass().getField("l").getLong(repository);
            long elapsed = System.currentTimeMillis() - requestedAt;
            long remaining = Math.max(0L, onlineRefreshInterval() - elapsed);
            Log.i(LOG_TAG, "OnlineStatus chatRefresh gate inFlight=" + inFlight + " throttleRemainingMs=" + remaining);
        }
        catch (Throwable failure)
        {
            Log.w(LOG_TAG, "OnlineStatus Chat refresh gate unavailable", failure);
        }
    }

    public static boolean retainChatOnlineSubtitle(TextView subtitle)
    {
        ChatPresence presence;
        synchronized (ONLINE_LOCK)
        {
            presence = CHAT_SUBTITLES.get(subtitle);
        }
        if (presence != null)
        {
            if (presence.render(true) == true)
            {
                return true;
            }
        }
        return false;
    }

    private static final class ChatPresence implements Runnable, View.OnAttachStateChangeListener
    {
        private final WeakReference<TextView> view;
        private final Object marker = new Object();
        private String userId;
        private boolean scheduled;

        private ChatPresence(TextView subtitle)
        {
            view = new WeakReference<TextView>(subtitle);
            subtitle.addOnAttachStateChangeListener(this);
        }

        private void start()
        {
            TextView subtitle = view.get();
            if (subtitle == null)
            {
                return;
            }
            if (scheduled == true)
            {
                return;
            }
            if (subtitle.isAttachedToWindow() == false)
            {
                return;
            }
            scheduled = true;
            subtitle.post(this);
        }

        @Override
        public void onViewAttachedToWindow(View attachedView)
        {
            start();
        }

        @Override
        public void onViewDetachedFromWindow(View detachedView)
        {
            detachedView.removeCallbacks(this);
            scheduled = false;
        }

        private void render()
        {
            render(false);
        }

        private boolean render(boolean nativeClear)
        {
            TextView subtitle = view.get();
            if (subtitle == null)
            {
                return false;
            }
            boolean online = false;
            synchronized (ONLINE_LOCK)
            {
                String activeAccount = currentAccount();
                long age = SystemClock.elapsedRealtime() - onlineObservedAt;
                if (userId != null
                    && ONLINE_USERS.contains(userId) == true
                    && onlineObservedAt > 0L
                    && age < 90000L
                    && onlineAccount != null
                    && onlineAccount.equals(activeAccount) == true)
                {
                    online = true;
                }
            }
            CharSequence text = subtitle.getText();
            boolean managed = false;
            if ((text instanceof Spanned) == true)
            {
                Spanned spanned = (Spanned) text;
                if (spanned.getSpanStart(marker) >= 0)
                {
                    managed = true;
                }
            }
            boolean canReplace = false;
            if (nativeClear == true)
            {
                canReplace = true;
            }
            else if (TextUtils.isEmpty(text) == true)
            {
                canReplace = true;
            }
            else if (managed == true)
            {
                canReplace = true;
            }
            if (isOnlineHidden() == true && online == true && canReplace == true)
            {
                String labelText = "Đang hoạt động";
                if (ZaloStrings.isEnglish(subtitle.getContext()) == true)
                {
                    labelText = "Online";
                }
                SpannableString label = new SpannableString(labelText);
                label.setSpan(marker, 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (managed == false)
                {
                    subtitle.setText(label, TextView.BufferType.SPANNABLE);
                }
                subtitle.setVisibility(View.VISIBLE);
                return true;
            }
            else if (managed == true)
            {
                subtitle.setText("");
                subtitle.setVisibility(View.GONE);
            }
            return false;
        }

        @Override
        public void run()
        {
            TextView subtitle = view.get();
            if (subtitle == null)
            {
                return;
            }
            render();
            if (subtitle.isAttachedToWindow() == false)
            {
                scheduled = false;
                return;
            }
            if (TextUtils.isEmpty(userId) == false
                && isOnlineHidden() == true
                && subtitle.getWindowVisibility() == View.VISIBLE
                && subtitle.hasWindowFocus() == true
                && subtitle.getRootView().isShown() == true)
            {
                long now = SystemClock.elapsedRealtime();
                boolean refreshReady = false;
                if (lastChatRefresh == 0L || now - lastChatRefresh > 10000L)
                {
                    refreshReady = true;
                }
                boolean attemptReady = false;
                if (lastChatAttempt == 0L || now - lastChatAttempt > 5000L)
                {
                    attemptReady = true;
                }
                if (refreshReady == true && attemptReady == true)
                {
                    lastChatAttempt = now;
                    CHAT_REFRESH.set(Boolean.TRUE);
                    try
                    {
                        Log.i(LOG_TAG, "OnlineStatus chatRefresh attempt");
                        requestChatOnlineList();
                    }
                    catch (Throwable failure)
                    {
                        Log.w(LOG_TAG, "OnlineStatus Chat online refresh unavailable", failure);
                    }
                    finally
                    {
                        CHAT_REFRESH.remove();
                    }
                }
            }
            scheduled = true;
            subtitle.postDelayed(this, 2000L);
        }
    }

    public static int mapOnlineState(int state)
    {
        Context context = ZaloSignatureBypass.getAppContext();
        boolean hidden = isOnlineHidden();
        int mapped = state;
        if (state == 103 && hidden == true)
        {
            mapped = 102;
        }
        boolean contextAvailable = false;
        if (context != null)
        {
            contextAvailable = true;
        }
        Log.d(LOG_TAG, "OnlineStatus socketState=" + state + " mapped=" + mapped
            + " hidden=" + hidden + " contextAvailable=" + contextAvailable);
        return mapped;
    }

    public static void requestChatOnlineList()
    {
        throw new IllegalStateException("Chat online request bridge was not patched");
    }

    static boolean isOnlineHidden()
    {
        if (ZaloConfig.isEffectiveViewOnlinePrivately() == true)
        {
            return true;
        }
        if (ZaloConfig.getBoolean("hide_online_status_privately", false) == true)
        {
            return true;
        }
        return false;
    }

    public static void publishOnlineState(int state)
    {
        throw new IllegalStateException("Online state bridge was not patched");
    }

    public static boolean originalOnlineSharing()
    {
        return false;
    }

    public static void applyOriginalOnlineSharing(boolean enabled)
    {
        throw new IllegalStateException("Online sharing setter bridge was not patched");
    }

    public static boolean isOnlinePatchAvailable()
    {
        return false;
    }
}
