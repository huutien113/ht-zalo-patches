package io.github.huutien113.extension.zalo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ZaloConfig
{
    public interface OnConfigChangedListener
    {
        void onConfigChanged(String key);
    }

    public static final String PREF_NAME = "ht_zalo_patches";

    public static final String KEY_SILENT_TYPING = "silent_typing";
    public static final String KEY_BLOCK_SEND_SEEN = "block_send_seen";
    public static final String KEY_HIDE_DELIVERY_RECEIPTS = "hide_delivery_receipts";
    public static final String KEY_VIEW_STORIES_ANONYMOUSLY = "view_stories_anonymously";

    public static final String KEY_NIGHT_OWL_ENABLED = "night_owl_enabled";
    public static final String KEY_NIGHT_OWL_START_MINUTES = "night_owl_start_minutes";
    public static final String KEY_NIGHT_OWL_END_MINUTES = "night_owl_end_minutes";
    public static final String KEY_NIGHT_OWL_SILENT_TYPING = "night_owl_silent_typing";
    public static final String KEY_NIGHT_OWL_BLOCK_SEEN = "night_owl_block_seen";
    public static final String KEY_NIGHT_OWL_HIDE_DELIVERY = "night_owl_hide_delivery";
    public static final String KEY_NIGHT_OWL_HIDE_ONLINE = "night_owl_hide_online";
    public static final String KEY_NIGHT_OWL_ANON_STORY = "night_owl_anon_story";
    public static final String KEY_ONLINE_PRIVACY_PREV_SERVER_VALUE = "online_privacy_prev_server_value";

    public static final String KEY_ENABLE_ANTI_RECALL = "enable_anti_recall";
    public static final String KEY_ENABLE_ANTI_DELETE = "enable_anti_delete";
    public static final String KEY_ANTI_RECALL_INCLUDE_ME = "anti_recall_include_me";
    public static final String KEY_ANTI_DELETE_INCLUDE_MY_DELETION = "anti_delete_include_my_deletion";

    public static final String KEY_INBOX_FILTER_CHIPS = "inbox_filter_chips";

    public static final String KEY_NATIVE_RECALL_CONFIRM = "native_recall_confirm";
    public static final String KEY_HIDE_QUICK_HEART = "hide_quick_heart";
    public static final String KEY_OPEN_LINKS_EXTERNALLY = "open_links_externally";

    public static final String KEY_HIDE_MYCLOUD_ICON = "hide_mycloud_icon";
    public static final String KEY_HIDE_OA_ICON = "hide_oa_icon";
    public static final String KEY_HIDE_MUTE_ICON = "hide_mute_icon";
    public static final String KEY_STRIP_EMOJI = "strip_emoji";

    public static final String KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW = "enable_customize_bottom_row";
    public static final String KEY_HIDE_DISCOVERY_TAB = "hide_discovery_tab";
    public static final String KEY_HIDE_NEWS_FEED_TAB = "hide_news_feed_tab";
    public static final String KEY_SHOW_GROUPS_TAB = "show_groups_tab";
    public static final String KEY_SHOW_MORE_TAB = "show_more_tab";

    public static final String KEY_DEFAULT_ORIGINAL_QUALITY = "default_original_quality";
    public static final String KEY_DEFAULT_ORIGINAL_QUALITY_PASTED = "default_original_quality_pasted";
    public static final String KEY_DEFAULT_ORIGINAL_QUALITY_SHARE = "default_original_quality_share";
    public static final String KEY_DEFAULT_ORIGINAL_QUALITY_CAMERA = "default_original_quality_camera";
    public static final String KEY_ENABLE_BACKUP_INTERVAL = "enable_backup_interval";
    public static final String KEY_BACKUP_INTERVAL_HOURS = "backup_interval_hours";
    public static final String KEY_SHOW_EXACT_LAST_SEEN = "show_exact_last_seen";
    public static final String KEY_MUTE_MENTION_ALL = "mute_mention_all";
    public static final String KEY_ENABLE_PROMO_NOTIFICATION_FILTER = "enable_promo_notification_filter";
    public static final String KEY_STRANGER_NOTIFICATIONS = "stranger_notifications";
    public static final String KEY_HIDE_CALL_HANGUP_TOAST = "hide_call_hangup_toast";
    public static final String KEY_MARK_RECALLED = "mark_recalled";
    public static final String KEY_HIDE_CONTACTS_TAB = "hide_contacts_tab";
    public static final String KEY_HIDE_TIMELINE_TAB = "hide_timeline_tab";
    public static final String KEY_ENABLE_TTL_OVERRIDE = "enable_msg_ttl_override";
    public static final String KEY_MSG_TTL = "msg_ttl_value";
    public static final String KEY_PASSCODE_GRACE = "enable_passcode_grace";
    public static final String KEY_PASSCODE_GRACE_MS = "passcode_grace_ms";
    public static final String KEY_ENABLE_VIDEO_CALL_VOLUME = "enable_video_call_volume";
    public static final String KEY_ENABLE_FAKE_GROUP_ROLE = "enable_fake_group_role";
    public static final String KEY_FAKE_GROUP_ROLE_LEVEL = "fake_group_role_level";
    public static final String KEY_ENABLE_EXTENDED_GRID_MENU = "enable_extended_grid_menu";
    public static final String KEY_ENABLE_EXTENDED_GROUP_RIGHT_MENU = "enable_extended_group_right_menu";
    public static final String KEY_ENABLE_EXTENDED_GROUP_SETTING_MENU = "enable_extended_group_setting_menu";

    public static final String KEY_ENABLE_DOWNLOAD = "enable_download";
    public static final String KEY_ENABLE_HLS_DOWNLOAD = "enable_hls_download";
    public static final String KEY_ENABLE_EXTENDED_MEDIA_SAVE = "enable_extended_media_save";
    public static final String KEY_ENABLE_NOTIFICATION_MARK_READ = "enable_notification_mark_read";
    public static final String KEY_ENABLE_AMOLED_THEME = "enable_amoled_theme";
    public static final String KEY_ACCENT_COLOR = "accent_color";
    public static final String KEY_ENABLE_LIQUID_GLASS_TABBAR = "enable_liquid_glass_tabbar";
    public static final String KEY_LIQUID_GLASS_BUBBLE = "liquid_glass_bubble";
    public static final String KEY_LIQUID_GLASS_THEME = "liquid_glass_theme";
    public static final String KEY_ENABLE_TEXT_REACTIONS = "enable_text_reactions";
    public static final String KEY_SEND_PHOTO_AS_STICKER = "send_photo_as_sticker";
    public static final String KEY_ENABLE_BACKGROUND = "enable_bg";
    public static final String KEY_SELECTED_BACKGROUND = "selected_bg";
    public static final String KEY_BACKGROUND_OPACITY = "background_opacity";
    public static final String KEY_BACKGROUND_BLUR = "background_blur";
    public static final String KEY_ENABLE_CUSTOM_RINGTONE = "enable_custom_ringtone";
    public static final String KEY_SELECTED_RINGTONE = "selected_ringtone";
    public static final String KEY_ENABLE_CALL_RECORDING = "enable_call_recording";
    public static final String KEY_ENABLE_GROUP_CALL_RECORDING = "enable_group_call_recording";
    public static final String KEY_HIDE_FEED_ZALO_VIDEO = "hide_feed_zalo_video";
    public static final String KEY_CAMERA_REAL_PHOTO = "camera_real_photo";
    public static final String KEY_CAMERA_MAX_QUALITY = "camera_max_quality";
    public static final String KEY_NOTIFICATION_COOLDOWN_SECONDS = "notification_cooldown_seconds";
    public static final String KEY_HIDE_ALL_OA = "hide_all_oa";
    public static final String KEY_MUTE_OA_NOTIFICATIONS = "mute_oa_notifications";
    public static final String KEY_OA_BLOCKED_UIDS = "oa_blocked_uids";
    public static final String KEY_OA_WHITELIST_UIDS = "oa_whitelist_uids";
    public static final String KEY_OA_KNOWN_UIDS = "oa_known_uids";
    public static final String KEY_OA_KNOWN_NAMES = "oa_known_names";
    public static final String KEY_ENABLE_MULTI_SELECT_LIMIT = "enable_multi_select_limit";
    public static final String KEY_MAX_PHOTO_SELECT_LIMIT = "max_photo_select_limit";
    public static final String KEY_MAX_MESSAGE_SELECT_LIMIT = "max_message_select_limit";
    public static final String KEY_STRIP_EXIF_LOSSLESS = "strip_exif_lossless";
    public static final String KEY_MAX_VIDEO_QUALITY = "max_video_quality";
    public static final String KEY_ENABLE_RICH_TEXT_FORMATTING = "enable_rich_text_formatting";
    public static final String KEY_HIDE_PROMO_ZCLOUD = "hide_promo_zcloud";
    public static final String KEY_HIDE_PROMO_ZSTYLE = "hide_promo_zstyle";
    public static final String KEY_HIDE_PROMO_BA = "hide_promo_ba";
    public static final String KEY_HIDE_ONLINE_PRIVATELY = "hide_online_status_privately";
    public static final String KEY_PAUSE_ALL_PATCHES = "ht_pause_all_patches";

    private static final CopyOnWriteArrayList<OnConfigChangedListener> LISTENERS = new CopyOnWriteArrayList<OnConfigChangedListener>();
    private static volatile boolean sRestartRequired = false;

    private ZaloConfig()
    {
    }

    public static void addListener(OnConfigChangedListener listener)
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

    private static void notifyChanged(String key)
    {
        for (int i = 0; i < LISTENERS.size(); i = i + 1)
        {
            OnConfigChangedListener listener = LISTENERS.get(i);
            if (listener == null)
            {
                continue;
            }
            try
            {
                listener.onConfigChanged(key);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static SharedPreferences prefs(Context context)
    {
        Context target = context;
        if (target == null)
        {
            target = ZaloSignatureBypass.getAppContext();
        }
        if (target == null)
        {
            return null;
        }
        return target.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    private static boolean shouldBypassPause(String key)
    {
        if (key == null)
        {
            return false;
        }
        if (KEY_PAUSE_ALL_PATCHES.equals(key) == true)
        {
            return true;
        }
        if ("rich_text_toolbar_open".equals(key) == true)
        {
            return true;
        }
        if ("ht_language".equals(key) == true)
        {
            return true;
        }
        return false;
    }

    public static boolean isPaused()
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return false;
        }
        return sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false);
    }

    public static boolean isPaused(Context context)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return false;
        }
        return sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false);
    }

    public static boolean getBooleanRaw(Context context, String key, boolean defaultValue)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return defaultValue;
        }
        return sp.getBoolean(key, defaultValue);
    }

    public static boolean getBoolean(String key, boolean defaultValue)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return false;
        }
        return sp.getBoolean(key, defaultValue);
    }

    public static boolean getBoolean(Context context, String key, boolean defaultValue)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return false;
        }
        return sp.getBoolean(key, defaultValue);
    }

    public static void setBoolean(String key, boolean value)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putBoolean(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static void setBoolean(Context context, String key, boolean value)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putBoolean(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static int getInt(String key, int defaultValue)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return defaultValue;
        }
        return sp.getInt(key, defaultValue);
    }

    public static int getInt(Context context, String key, int defaultValue)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return defaultValue;
        }
        return sp.getInt(key, defaultValue);
    }

    public static void setInt(String key, int value)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putInt(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static void setInt(Context context, String key, int value)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putInt(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static long getLong(String key, long defaultValue)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return defaultValue;
        }
        return sp.getLong(key, defaultValue);
    }

    public static long getLong(Context context, String key, long defaultValue)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return defaultValue;
        }
        return sp.getLong(key, defaultValue);
    }

    public static void setLong(String key, long value)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putLong(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static void setLong(Context context, String key, long value)
    {
        SharedPreferences sp = prefs(context);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putLong(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static String getString(String key, String defaultValue)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return defaultValue;
        }
        if (shouldBypassPause(key) == false && sp.getBoolean(KEY_PAUSE_ALL_PATCHES, false) == true)
        {
            return defaultValue;
        }
        return sp.getString(key, defaultValue);
    }

    public static void setString(String key, String value)
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.putString(key, value);
        editor.apply();
        notifyChanged(key);
    }

    public static boolean isRestartRequired()
    {
        return sRestartRequired;
    }

    public static void markRestartRequired()
    {
        sRestartRequired = true;
    }

    public static int normalizeMinutes(int minutes)
    {
        int m = minutes % 1440;
        if (m < 0)
        {
            m = m + 1440;
        }
        return m;
    }

    public static String formatMinutesHHmm(int totalMinutes)
    {
        int norm = normalizeMinutes(totalMinutes);
        int hours = norm / 60;
        int minutes = norm % 60;
        return String.format(Locale.US, "%02d:%02d", Integer.valueOf(hours), Integer.valueOf(minutes));
    }

    public static int getNightOwlStartMinutes()
    {
        return normalizeMinutes(getInt(KEY_NIGHT_OWL_START_MINUTES, 1380));
    }

    public static void setNightOwlStartMinutes(int minutes)
    {
        setInt(KEY_NIGHT_OWL_START_MINUTES, normalizeMinutes(minutes));
    }

    public static int getNightOwlEndMinutes()
    {
        return normalizeMinutes(getInt(KEY_NIGHT_OWL_END_MINUTES, 360));
    }

    public static void setNightOwlEndMinutes(int minutes)
    {
        setInt(KEY_NIGHT_OWL_END_MINUTES, normalizeMinutes(minutes));
    }

    public static int getOnlinePrivacyPrevServerValue()
    {
        int val = getInt(KEY_ONLINE_PRIVACY_PREV_SERVER_VALUE, -1);
        if (val == 0 || val == 1)
        {
            return val;
        }
        return -1;
    }

    public static void setOnlinePrivacyPrevServerValue(int value)
    {
        if (value == 0 || value == 1)
        {
            setInt(KEY_ONLINE_PRIVACY_PREV_SERVER_VALUE, value);
            return;
        }
        setInt(KEY_ONLINE_PRIVACY_PREV_SERVER_VALUE, -1);
    }

    public static boolean isNightOwlActiveNow()
    {
        if (getBoolean(KEY_NIGHT_OWL_ENABLED, false) == false)
        {
            return false;
        }
        int start = getNightOwlStartMinutes();
        int end = getNightOwlEndMinutes();
        if (start == end)
        {
            return true;
        }
        Calendar cal = Calendar.getInstance();
        int now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        if (start < end)
        {
            if (now >= start && now < end)
            {
                return true;
            }
            return false;
        }
        if (now >= start || now < end)
        {
            return true;
        }
        return false;
    }

    public static boolean isEffectiveSilentTyping()
    {
        if (getBoolean(KEY_SILENT_TYPING, false) == true)
        {
            return true;
        }
        if (isNightOwlActiveNow() == true && getBoolean(KEY_NIGHT_OWL_SILENT_TYPING, true) == true)
        {
            return true;
        }
        return false;
    }

    public static boolean shouldBlockGroupTyping(boolean isStopTyping)
    {
        if (isEffectiveSilentTyping() == false)
        {
            return false;
        }
        if (isStopTyping == false)
        {
            return true;
        }
        return false;
    }

    public static boolean isEffectiveBlockSendSeen()
    {
        if (getBoolean(KEY_BLOCK_SEND_SEEN, false) == true)
        {
            return true;
        }
        if (isNightOwlActiveNow() == true && getBoolean(KEY_NIGHT_OWL_BLOCK_SEEN, true) == true)
        {
            return true;
        }
        return false;
    }

    public static boolean isEffectiveHideDeliveryReceipts()
    {
        if (getBoolean(KEY_HIDE_DELIVERY_RECEIPTS, false) == true)
        {
            return true;
        }
        if (isNightOwlActiveNow() == true && getBoolean(KEY_NIGHT_OWL_HIDE_DELIVERY, true) == true)
        {
            return true;
        }
        return false;
    }

    public static boolean isEffectiveViewOnlinePrivately()
    {
        if (isNightOwlActiveNow() == true && getBoolean(KEY_NIGHT_OWL_HIDE_ONLINE, true) == true)
        {
            return true;
        }
        return false;
    }

    public static boolean isEffectiveViewStoriesAnonymously()
    {
        if (getBoolean(KEY_VIEW_STORIES_ANONYMOUSLY, false) == true)
        {
            return true;
        }
        if (isNightOwlActiveNow() == true && getBoolean(KEY_NIGHT_OWL_ANON_STORY, true) == true)
        {
            return true;
        }
        return false;
    }

    public static long getBackupIntervalHours()
    {
        int value = getInt(KEY_BACKUP_INTERVAL_HOURS, 24);
        if (value < 1)
        {
            return 1L;
        }
        return (long) value;
    }

    public static void setBackupIntervalHours(int value)
    {
        int clamped = value;
        if (clamped < 1)
        {
            clamped = 1;
        }
        setInt(KEY_BACKUP_INTERVAL_HOURS, clamped);
    }

    public static long getMsgTtlMs()
    {
        long value = getLong(KEY_MSG_TTL, 0L);
        if (value < 0L)
        {
            return 0L;
        }
        return value;
    }

    public static void setMsgTtlMs(long value)
    {
        long clamped = value;
        if (clamped < 0L)
        {
            clamped = 0L;
        }
        setLong(KEY_MSG_TTL, clamped);
    }

    public static int getPasscodeGraceMs()
    {
        int value = getInt(KEY_PASSCODE_GRACE_MS, 300000);
        if (value < 0)
        {
            return 0;
        }
        return value;
    }

    public static void setPasscodeGraceMs(int value)
    {
        int clamped = value;
        if (clamped < 0)
        {
            clamped = 0;
        }
        setInt(KEY_PASSCODE_GRACE_MS, clamped);
    }

    public static int getFakeGroupRoleLevel()
    {
        int value = getInt(KEY_FAKE_GROUP_ROLE_LEVEL, 0);
        if (value == 1)
        {
            return 1;
        }
        return 0;
    }

    public static void setFakeGroupRoleLevel(int value)
    {
        if (value == 1)
        {
            setInt(KEY_FAKE_GROUP_ROLE_LEVEL, 1);
            return;
        }
        setInt(KEY_FAKE_GROUP_ROLE_LEVEL, 0);
    }

    public static int getBackgroundOpacity()
    {
        int value = getInt(KEY_BACKGROUND_OPACITY, 15);
        if (value < 0)
        {
            return 0;
        }
        if (value > 100)
        {
            return 100;
        }
        return value;
    }

    public static void setBackgroundOpacity(int value)
    {
        int clamped = value;
        if (clamped < 0)
        {
            clamped = 0;
        }
        if (clamped > 100)
        {
            clamped = 100;
        }
        setInt(KEY_BACKGROUND_OPACITY, clamped);
    }

    public static int getBackgroundBlur()
    {
        int value = getInt(KEY_BACKGROUND_BLUR, 0);
        if (value < 0)
        {
            return 0;
        }
        if (value > 25)
        {
            return 25;
        }
        return value;
    }

    public static void setBackgroundBlur(int value)
    {
        int clamped = value;
        if (clamped < 0)
        {
            clamped = 0;
        }
        if (clamped > 25)
        {
            clamped = 25;
        }
        setInt(KEY_BACKGROUND_BLUR, clamped);
    }

    public static int getLiquidGlassTheme()
    {
        int value = getInt(KEY_LIQUID_GLASS_THEME, 0);
        if (value < 0 || value > 2)
        {
            return 0;
        }
        return value;
    }

    public static void setLiquidGlassTheme(int value)
    {
        int clamped = value;
        if (clamped < 0 || clamped > 2)
        {
            clamped = 0;
        }
        setInt(KEY_LIQUID_GLASS_THEME, clamped);
    }

    public static int getNotificationCooldownSeconds()
    {
        int value = getInt(KEY_NOTIFICATION_COOLDOWN_SECONDS, 0);
        if (value < 0)
        {
            return 0;
        }
        return value;
    }

    public static void setNotificationCooldownSeconds(int value)
    {
        int clamped = value;
        if (clamped < 0)
        {
            clamped = 0;
        }
        setInt(KEY_NOTIFICATION_COOLDOWN_SECONDS, clamped);
    }

    public static int getMaxPhotoSelectLimit()
    {
        int value = getInt(KEY_MAX_PHOTO_SELECT_LIMIT, 100);
        if (value < 1)
        {
            return 1;
        }
        if (value > 1000)
        {
            return 1000;
        }
        return value;
    }

    public static void setMaxPhotoSelectLimit(int value)
    {
        int clamped = value;
        if (clamped < 1)
        {
            clamped = 1;
        }
        if (clamped > 1000)
        {
            clamped = 1000;
        }
        setInt(KEY_MAX_PHOTO_SELECT_LIMIT, clamped);
    }

    public static int getMaxMessageSelectLimit()
    {
        int value = getInt(KEY_MAX_MESSAGE_SELECT_LIMIT, 200);
        if (value < 1)
        {
            return 1;
        }
        if (value > 1000)
        {
            return 1000;
        }
        return value;
    }

    public static void setMaxMessageSelectLimit(int value)
    {
        int clamped = value;
        if (clamped < 1)
        {
            clamped = 1;
        }
        if (clamped > 1000)
        {
            clamped = 1000;
        }
        setInt(KEY_MAX_MESSAGE_SELECT_LIMIT, clamped);
    }

    public static String exportToJsonString()
    {
        try
        {
            SharedPreferences sp = prefs(null);
            if (sp == null)
            {
                return "{}";
            }
            JSONObject obj = new JSONObject();
            Map<String, ?> all = sp.getAll();
            if (all != null)
            {
                Iterator<?> it = all.entrySet().iterator();
                while (it.hasNext() == true)
                {
                    Map.Entry<?, ?> entry = (Map.Entry<?, ?>) it.next();
                    Object keyObj = entry.getKey();
                    Object v = entry.getValue();
                    if (keyObj instanceof String && v != null)
                    {
                        obj.putOpt((String) keyObj, v);
                    }
                }
            }
            return obj.toString(4);
        }
        catch (Throwable ignored)
        {
        }
        return "{}";
    }

    public static boolean importFromStream(InputStream inputStream)
    {
        if (inputStream == null)
        {
            return false;
        }
        BufferedReader reader = null;
        try
        {
            reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line = reader.readLine();
            while (line != null)
            {
                sb.append(line).append("\n");
                line = reader.readLine();
            }
            JSONObject obj = new JSONObject(sb.toString());
            SharedPreferences sp = prefs(null);
            if (sp == null)
            {
                return false;
            }
            SharedPreferences.Editor editor = sp.edit();
            editor.clear();
            Iterator<String> keys = obj.keys();
            while (keys.hasNext() == true)
            {
                String k = keys.next();
                Object val = obj.opt(k);
                if ((val instanceof Boolean) == true)
                {
                    editor.putBoolean(k, ((Boolean) val).booleanValue());
                }
                else if ((val instanceof Integer) == true)
                {
                    editor.putInt(k, ((Integer) val).intValue());
                }
                else if ((val instanceof Long) == true)
                {
                    editor.putLong(k, ((Long) val).longValue());
                }
                else if ((val instanceof Number) == true)
                {
                    long numVal = ((Number) val).longValue();
                    if (numVal >= Integer.MIN_VALUE && numVal <= Integer.MAX_VALUE)
                    {
                        editor.putInt(k, (int) numVal);
                    }
                    else
                    {
                        editor.putLong(k, numVal);
                    }
                }
                else if ((val instanceof String) == true)
                {
                    editor.putString(k, (String) val);
                }
            }
            editor.apply();
            markRestartRequired();
            return true;
        }
        catch (Throwable ignored)
        {
            return false;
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
    }

    public static void resetAll()
    {
        SharedPreferences sp = prefs(null);
        if (sp == null)
        {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        editor.clear();
        editor.apply();
        markRestartRequired();
        notifyChanged(null);
    }
}
