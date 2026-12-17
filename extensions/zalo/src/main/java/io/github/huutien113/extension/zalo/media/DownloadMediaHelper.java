package io.github.huutien113.extension.zalo.media;

import android.content.Context;
import android.content.res.Resources;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.ActivityResultBridge;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class DownloadMediaHelper
{
    private static final String LOG_TAG = "HTZaloPatches";

    private static final int ALL_ITEM_ID = 20057;
    private static final int STORY_SHEET_ITEM_ID = 20058;
    private static final int PHOTO_DOWNLOAD_ID = 23;
    private static final int VIDEO_DOWNLOAD_ID = 28;
    private static final int PHOTO_SHEET = 6;
    private static final int VIDEO_SHEET = 7;
    private static final int STORY_SHEET = 11;

    private static final int SHORT_VIDEO_ROW_ID = 9001;

    private static final String DOWNLOAD_ICON = "ic_bottom_sheet_story_download";
    private static final String DOWNLOAD_TITLE = "str_bottom_sheet_story_download_tittle";
    private static final String MEDIA_ICON = "ic_bottom_sheet_menu_download";
    private static final String PHOTO_TITLE = "str_bottom_sheet_menu_photo_download";
    private static final String VIDEO_TITLE = "str_bottom_sheet_menu_video_download";

    private static final String SHORT_CONTENT_CLASS = "com.zing.zalo.shortvideo.domain.entity.content.Content";
    private static final String SHORT_VIDEO_CLASS = "com.zing.zalo.shortvideo.domain.entity.content.Video";

    private static final ThreadLocal<Object> CURRENT_MENU_VIEW = new ThreadLocal<Object>();
    private static final ThreadLocal<Object> CURRENT_SHORT_SHEET = new ThreadLocal<Object>();

    private static final Map<Object, Object> STORIES = Collections.synchronizedMap(new WeakHashMap<Object, Object>());
    private static final Map<Object, FeedMedia> FEEDS = Collections.synchronizedMap(new WeakHashMap<Object, FeedMedia>());
    private static final Map<Object, List<String>> STREAM_MAP = Collections.synchronizedMap(new WeakHashMap<Object, List<String>>());

    private static volatile Method sPresenterGetter = null;
    private static volatile Field sPresenterBundleField = null;
    private static volatile Field sPresenterItemsField = null;
    private static volatile Field sSheetTypeField = null;
    private static volatile Class<?> sStoryClass = null;
    private static volatile Method sStoryJsonMethod = null;
    private static volatile Class<?> sFeedClass = null;
    private static volatile Method sFeedJsonMethod = null;

    private DownloadMediaHelper()
    {
    }

    public static void onBottomSheetMenuEnter(Object view)
    {
        CURRENT_MENU_VIEW.set(view);
    }

    public static void onBottomSheetMenuExit()
    {
        Object view = CURRENT_MENU_VIEW.get();
        CURRENT_MENU_VIEW.remove();
        if (view == null)
        {
            return;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_DOWNLOAD, true) == false)
        {
            return;
        }
        injectBottomSheetItems(view);
    }

    public static boolean onBottomSheetMenuClick(Object view, Object item)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_DOWNLOAD, true) == false)
        {
            return false;
        }
        if (item == null)
        {
            return false;
        }
        Object story = STORIES.get(item);
        if (story != null)
        {
            Context context = resolveAppContext();
            if (context != null)
            {
                saveStory(context, story);
            }
            if (closeSheet(view) == true)
            {
                return true;
            }
            return false;
        }
        FeedMedia media = FEEDS.get(item);
        if (media != null)
        {
            Context context = resolveAppContext();
            if (context != null)
            {
                saveFeed(context, media, STREAM_MAP.get(item));
            }
            if (closeSheet(view) == true)
            {
                return true;
            }
        }
        return false;
    }

    public static void onShortVideoBuildEnter(Object sheet)
    {
        CURRENT_SHORT_SHEET.set(sheet);
    }

    public static void onShortVideoBuildExit()
    {
        CURRENT_SHORT_SHEET.remove();
    }

    @SuppressWarnings("unchecked")
    public static void onShortListBuilt(Object listObj)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_MEDIA_SAVE, true) == false)
        {
            return;
        }
        Object sheet = CURRENT_SHORT_SHEET.get();
        if (sheet == null || (listObj instanceof List) == false)
        {
            return;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            Object video = shortVideo(sheet);
            if (isDownloadableShortVideo(video) == true)
            {
                addShortRow((List<Object>) listObj);
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Cannot add short video save row", t);
        }
    }

    public static boolean onShortVideoRowClick(Object sheet, Object item)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_EXTENDED_MEDIA_SAVE, true) == false)
        {
            return false;
        }
        SettingsRegistry.ensureRegistered();
        if (isShortRow(item) == false)
        {
            return false;
        }
        Object video = shortVideo(sheet);
        String directUrl = resolveShortDirectUrl(video);
        String hlsUrl = resolveShortHlsUrl(video);
        dismissShortSheet(sheet);
        Context context = resolveAppContext();
        if (context != null && (directUrl != null || hlsUrl != null))
        {
            String name = "zalo_video_" + stamp();
            try
            {
                if (directUrl != null)
                {
                    MediaSaver.save(context, directUrl, name);
                }
                else
                {
                    MediaSaver.saveHlsForce(context, hlsUrl, name);
                }
            }
            catch (Throwable t)
            {
                Log.e(LOG_TAG, "Short video save failed", t);
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void injectBottomSheetItems(Object view)
    {
        try
        {
            SettingsRegistry.ensureRegistered();
            if (resolveBottomSheetReflection(view) == false)
            {
                return;
            }
            Object presenter = sPresenterGetter.invoke(view);
            if (presenter == null)
            {
                return;
            }
            Object bundleData = sPresenterBundleField.get(presenter);
            Object itemsObject = sPresenterItemsField.get(presenter);
            if (bundleData == null || (itemsObject instanceof List) == false)
            {
                return;
            }
            List<Object> items = (List<Object>) itemsObject;
            if (items.isEmpty() == true)
            {
                return;
            }
            Object sampleItem = items.get(0);
            Context context = resolveAppContext();
            if (context == null)
            {
                return;
            }

            int icon = resId(context, MEDIA_ICON, "drawable");
            if (icon == 0)
            {
                icon = resId(context, DOWNLOAD_ICON, "drawable");
            }
            if (icon == 0 && sampleItem != null)
            {
                String iconFieldName = SettingsBridge.getMeta("dmItemIconField");
                if (iconFieldName == null || iconFieldName.isEmpty() == true)
                {
                    iconFieldName = "c";
                }
                icon = intField(sampleItem, iconFieldName, 0);
            }

            int sheet = sSheetTypeField.getInt(bundleData);
            int nativeId = 0;
            String nativeTitle = null;
            if (sheet == PHOTO_SHEET)
            {
                nativeId = PHOTO_DOWNLOAD_ID;
                nativeTitle = PHOTO_TITLE;
            }
            else if (sheet == VIDEO_SHEET)
            {
                nativeId = VIDEO_DOWNLOAD_ID;
                nativeTitle = VIDEO_TITLE;
            }
            else if (sheet == 8)
            {
                nativeId = PHOTO_DOWNLOAD_ID;
                nativeTitle = PHOTO_TITLE;
            }

            if (nativeId != 0)
            {
                String idFieldName = SettingsBridge.getMeta("dmItemIdField");
                if (idFieldName == null || idFieldName.isEmpty() == true)
                {
                    idFieldName = "a";
                }
                boolean exists = false;
                for (int i = 0; i < items.size(); i = i + 1)
                {
                    Object item = items.get(i);
                    if (item == null)
                    {
                        continue;
                    }
                    int itemId = intField(item, idFieldName, -1);
                    if (itemId == nativeId)
                    {
                        exists = true;
                        break;
                    }
                    if (itemId == -1 && ZaloModel.holdsInt(item, nativeId) == true)
                    {
                        exists = true;
                        break;
                    }
                }
                if (exists == false)
                {
                    String titleStr = "Lưu về máy";
                    if (ZaloStrings.isEnglish(context) == true)
                    {
                        titleStr = "Save";
                    }
                    if (nativeTitle != null)
                    {
                        int titleId = resId(context, nativeTitle, "string");
                        if (titleId != 0)
                        {
                            titleStr = context.getResources().getString(titleId);
                        }
                    }
                    Object newItem = createMenuItem(sampleItem, nativeId, icon, titleStr);
                    if (newItem != null)
                    {
                        items.add(0, newItem);
                        sPresenterItemsField.set(presenter, items);
                    }
                }
            }
            else if (sheet == STORY_SHEET && sStoryClass != null && sStoryJsonMethod != null)
            {
                Object story = ZaloModel.find(bundleData, sStoryClass, 3);
                if (story != null)
                {
                    String titleStr = "Lưu về máy";
                    if (ZaloStrings.isEnglish(context) == true)
                    {
                        titleStr = "Save";
                    }
                    int titleId = resId(context, DOWNLOAD_TITLE, "string");
                    if (titleId != 0)
                    {
                        titleStr = context.getResources().getString(titleId);
                    }
                    int storyIcon = resId(context, DOWNLOAD_ICON, "drawable");
                    if (storyIcon == 0)
                    {
                        storyIcon = icon;
                    }
                    Object newItem = createMenuItem(sampleItem, STORY_SHEET_ITEM_ID, storyIcon, titleStr);
                    if (newItem != null)
                    {
                        STORIES.put(newItem, story);
                        items.add(0, newItem);
                        sPresenterItemsField.set(presenter, items);
                    }
                }
            }
            else if (sFeedClass != null && sFeedJsonMethod != null)
            {
                Object feed = ZaloModel.find(bundleData, sFeedClass, 3);
                FeedMedia media = null;
                if (feed != null)
                {
                    media = FeedMedia.of(sFeedJsonMethod, feed);
                }
                List<String> streams = null;
                if (feed != null && ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_HLS_DOWNLOAD, false) == true)
                {
                    streams = collectStreamUrls(sFeedJsonMethod, feed);
                }
                boolean hasUrls = media != null && media.getUrls().isEmpty() == false;
                boolean hasStreams = media != null && streams != null && streams.isEmpty() == false;
                if (hasUrls == true || hasStreams == true)
                {
                    int urlCount = media.getUrls().size();
                    int streamCount = 0;
                    if (streams != null)
                    {
                        streamCount = streams.size();
                    }
                    int totalDownloadable = urlCount + streamCount;
                    boolean single = false;
                    if (totalDownloadable == 1 && media.getMissing() == 0)
                    {
                        single = true;
                    }
                    String title = "Lưu về máy";
                    if (single == false)
                    {
                        int count = totalDownloadable + media.getMissing();
                        if (ZaloStrings.isEnglish(context) == true)
                        {
                            title = "Download all (" + count + ")";
                        }
                        else
                        {
                            title = "Tải tất cả (" + count + ")";
                        }
                    }
                    else
                    {
                        String rawTitle = PHOTO_TITLE;
                        if (media.getVideos() > 0 || streamCount > 0)
                        {
                            rawTitle = VIDEO_TITLE;
                        }
                        int titleId = resId(context, rawTitle, "string");
                        if (titleId != 0)
                        {
                            title = context.getResources().getString(titleId);
                        }
                        else if (ZaloStrings.isEnglish(context) == true)
                        {
                            title = "Save";
                        }
                    }
                    if (title.isEmpty() == false)
                    {
                        Object newItem = createMenuItem(sampleItem, ALL_ITEM_ID, icon, title);
                        if (newItem != null)
                        {
                            FEEDS.put(newItem, media);
                            if (streams != null && streams.isEmpty() == false)
                            {
                                STREAM_MAP.put(newItem, streams);
                            }
                            items.add(0, newItem);
                            sPresenterItemsField.set(presenter, items);
                        }
                    }
                }
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Cannot add photo/video download item", t);
        }
    }

    private static synchronized boolean resolveBottomSheetReflection(Object view)
    {
        if (sPresenterGetter != null
            && sPresenterBundleField != null
            && sPresenterItemsField != null
            && sSheetTypeField != null)
        {
            return true;
        }
        try
        {
            ClassLoader loader = view.getClass().getClassLoader();
            String getterName = SettingsBridge.getMeta("dmPresenterGetter");
            String bundleFieldName = SettingsBridge.getMeta("dmPresenterBundleField");
            String itemsFieldName = SettingsBridge.getMeta("dmPresenterItemsField");
            String sheetFieldName = SettingsBridge.getMeta("dmSheetTypeField");
            if (getterName == null || bundleFieldName == null || itemsFieldName == null || sheetFieldName == null)
            {
                return false;
            }

            Method getter = view.getClass().getDeclaredMethod(getterName);
            getter.setAccessible(true);
            Class<?> presenterClass = getter.getReturnType();
            Field bundleField = presenterClass.getDeclaredField(bundleFieldName);
            bundleField.setAccessible(true);
            Field itemsField = presenterClass.getDeclaredField(itemsFieldName);
            itemsField.setAccessible(true);
            Field sheetField = bundleField.getType().getDeclaredField(sheetFieldName);
            sheetField.setAccessible(true);

            sPresenterGetter = getter;
            sPresenterBundleField = bundleField;
            sPresenterItemsField = itemsField;
            sSheetTypeField = sheetField;

            String storyClassName = SettingsBridge.getMeta("dmStoryClass");
            String storyMethodName = SettingsBridge.getMeta("dmStoryJsonMethod");
            if (storyClassName != null && storyMethodName != null && storyClassName.isEmpty() == false)
            {
                Class<?> storyCls = Class.forName(storyClassName, false, loader);
                Method storyMethod = storyCls.getDeclaredMethod(storyMethodName);
                storyMethod.setAccessible(true);
                sStoryClass = storyCls;
                sStoryJsonMethod = storyMethod;
            }

            String feedClassName = SettingsBridge.getMeta("dmFeedClass");
            String feedMethodName = SettingsBridge.getMeta("dmFeedJsonMethod");
            if (feedClassName != null && feedMethodName != null && feedClassName.isEmpty() == false)
            {
                Class<?> feedCls = Class.forName(feedClassName, false, loader);
                Method feedMethod = feedCls.getDeclaredMethod(feedMethodName);
                feedMethod.setAccessible(true);
                sFeedClass = feedCls;
                sFeedJsonMethod = feedMethod;
            }
            return true;
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Cannot resolve BottomSheetMenuView reflection", t);
            return false;
        }
    }

    private static Object createMenuItem(Object sampleItem, int id, int icon, String title)
    {
        if (sampleItem == null)
        {
            return null;
        }
        try
        {
            Class<?> itemClass = sampleItem.getClass();

            try
            {
                Field compField = itemClass.getDeclaredField("Companion");
                compField.setAccessible(true);
                Object companion = compField.get(null);
                if (companion != null)
                {
                    String factoryMethodName = SettingsBridge.getMeta("dmItemFactoryMethod");
                    Method[] methods = companion.getClass().getDeclaredMethods();
                    for (int i = 0; i < methods.length; i = i + 1)
                    {
                        Method method = methods[i];
                        if (Modifier.isStatic(method.getModifiers()) == false || method.getParameterCount() != 10)
                        {
                            continue;
                        }
                        if (factoryMethodName != null && factoryMethodName.isEmpty() == false && factoryMethodName.equals(method.getName()) == false)
                        {
                            continue;
                        }
                        method.setAccessible(true);
                        Object[] args = new Object[10];
                        args[0] = companion;
                        args[1] = Integer.valueOf(id);
                        args[2] = Integer.valueOf(icon);
                        args[3] = title;
                        args[4] = "";
                        args[5] = Boolean.FALSE;
                        args[6] = null;
                        args[7] = "";
                        args[8] = null;
                        args[9] = Integer.valueOf(496);
                        Object created = method.invoke(null, args);
                        if (created != null)
                        {
                            return created;
                        }
                    }
                }
            }
            catch (Throwable ignored)
            {
            }

            Constructor<?> chosenCtor = null;
            Constructor<?>[] ctors = itemClass.getDeclaredConstructors();
            for (int i = 0; i < ctors.length; i = i + 1)
            {
                Constructor<?> ctor = ctors[i];
                ctor.setAccessible(true);
                if (ctor.getParameterCount() == 1 && ctor.getParameterTypes()[0] == int.class)
                {
                    chosenCtor = ctor;
                    break;
                }
            }
            if (chosenCtor == null && ctors.length > 0)
            {
                ctors[0].setAccessible(true);
                chosenCtor = ctors[0];
            }
            if (chosenCtor == null)
            {
                return null;
            }

            Object newItem = null;
            if (chosenCtor.getParameterCount() == 1)
            {
                newItem = chosenCtor.newInstance(Integer.valueOf(3));
            }
            else if (chosenCtor.getParameterCount() == 0)
            {
                newItem = chosenCtor.newInstance();
            }
            if (newItem == null)
            {
                return null;
            }

            Field[] publicFields = itemClass.getFields();
            for (int i = 0; i < publicFields.length; i = i + 1)
            {
                Field field = publicFields[i];
                try
                {
                    if (Modifier.isStatic(field.getModifiers()) == true || Modifier.isFinal(field.getModifiers()) == true)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    Object val = field.get(sampleItem);
                    field.set(newItem, val);
                }
                catch (Throwable ignored)
                {
                }
            }

            String idFieldName = nonEmptyOrDefault(SettingsBridge.getMeta("dmItemIdField"), "a");
            String iconFieldName = nonEmptyOrDefault(SettingsBridge.getMeta("dmItemIconField"), "c");
            String titleFieldName = nonEmptyOrDefault(SettingsBridge.getMeta("dmItemTitleField"), "e");
            String subtitleFieldName = nonEmptyOrDefault(SettingsBridge.getMeta("dmItemSubtitleField"), "f");
            String modeFieldName = nonEmptyOrDefault(SettingsBridge.getMeta("dmItemModeField"), "g");

            Class<?> cur = itemClass;
            while (cur != null && cur != Object.class)
            {
                Field[] declaredFields = cur.getDeclaredFields();
                for (int i = 0; i < declaredFields.length; i = i + 1)
                {
                    Field field = declaredFields[i];
                    if (Modifier.isStatic(field.getModifiers()) == true || Modifier.isFinal(field.getModifiers()) == true)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    if (idFieldName.equals(field.getName()) == true && field.getType() == int.class)
                    {
                        field.setInt(newItem, id);
                    }
                    else if (iconFieldName.equals(field.getName()) == true && field.getType() == int.class)
                    {
                        field.setInt(newItem, icon);
                    }
                    else if (titleFieldName.equals(field.getName()) == true && field.getType() == String.class)
                    {
                        field.set(newItem, title);
                    }
                    else if (subtitleFieldName.equals(field.getName()) == true && field.getType() == String.class)
                    {
                        field.set(newItem, "");
                    }
                    else if (modeFieldName.equals(field.getName()) == true && field.getType() == int.class)
                    {
                        field.setInt(newItem, 2);
                    }
                }
                cur = cur.getSuperclass();
            }
            return newItem;
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Cannot create menu item", t);
            return null;
        }
    }

    private static void saveFeed(Context context, FeedMedia media, List<String> streams)
    {
        String name = "zalo_" + media.getId();
        List<String> urls = new ArrayList<String>(media.getUrls());
        if (streams != null)
        {
            for (int i = 0; i < streams.size(); i = i + 1)
            {
                String stream = streams.get(i);
                if (stream != null && stream.isEmpty() == false && urls.contains(stream) == false)
                {
                    urls.add(stream);
                }
            }
        }
        if (urls.isEmpty() == true)
        {
            return;
        }
        boolean single = false;
        if (urls.size() == 1 && media.getMissing() == 0 && urls.get(0).contains(".m3u8") == false)
        {
            single = true;
        }
        if (single == true)
        {
            MediaSaver.save(context, urls.get(0), name);
        }
        else
        {
            int skipped = media.getStreams();
            if (streams != null && streams.isEmpty() == false)
            {
                skipped = 0;
            }
            MediaSaver.saveAll(context, urls, name, media.getMissing(), skipped);
        }
    }

    private static List<String> collectStreamUrls(Method feedJsonMethod, Object feed)
    {
        List<String> urls = new ArrayList<String>();
        try
        {
            Object value = feedJsonMethod.invoke(feed);
            if ((value instanceof JSONObject) == false)
            {
                return urls;
            }
            JSONObject content = ((JSONObject) value).optJSONObject("content");
            if (content != null)
            {
                walkStreams(content, urls);
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Cannot collect HLS URLs", t);
        }
        return urls;
    }

    private static void walkStreams(Object node, List<String> urls)
    {
        if ((node instanceof JSONObject) == true)
        {
            JSONObject object = (JSONObject) node;
            String rawOrigin = object.optString("origin");
            boolean hasProgressiveOrigin = false;
            if (rawOrigin != null && rawOrigin.startsWith("http") == true && rawOrigin.contains(".m3u8") == false)
            {
                hasProgressiveOrigin = true;
            }
            if (hasProgressiveOrigin == false)
            {
                String hls = streamLink(object.optString("hls"));
                if (hls != null && urls.contains(hls) == false)
                {
                    urls.add(hls);
                }
                String origin = streamLink(rawOrigin);
                if (origin != null && urls.contains(origin) == false)
                {
                    urls.add(origin);
                }
            }
            Iterator<String> keys = object.keys();
            while (keys.hasNext() == true)
            {
                walkStreams(object.opt(keys.next()), urls);
            }
        }
        else if ((node instanceof JSONArray) == true)
        {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i = i + 1)
            {
                walkStreams(array.opt(i), urls);
            }
        }
    }

    private static String streamLink(String value)
    {
        if (value == null || value.startsWith("http") == false)
        {
            return null;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains(".m3u8") == false && lower.contains("m3u8?") == false)
        {
            return null;
        }
        return value;
    }

    private static void saveStory(Context context, Object story)
    {
        try
        {
            Object value = sStoryJsonMethod.invoke(story);
            if ((value instanceof JSONObject) == false)
            {
                MediaSaver.toast(context, MediaSaver.text(ZaloStrings.isEnglish(context),
                    "No downloadable media found.", "Không tìm thấy media có thể tải."));
                return;
            }
            JSONObject json = (JSONObject) value;
            String url = json.optString("url");
            String hls = json.optString("urlHls");
            String owner = FeedMedia.sanitize(json.optString("ownerId"));
            if (owner.isEmpty() == true)
            {
                owner = "user";
            }
            String id = FeedMedia.sanitize(json.optString("id"));
            if (id.isEmpty() == true)
            {
                id = String.valueOf(System.currentTimeMillis());
            }
            if (url != null && url.startsWith("http") == true && url.contains(".m3u8") == false)
            {
                MediaSaver.save(context, url, "zalo_story_" + owner + "_" + id);
                return;
            }
            String stream = "";
            if (url != null && url.contains(".m3u8") == true)
            {
                stream = url;
            }
            else if (hls != null && hls.startsWith("http") == true)
            {
                stream = hls;
            }
            if (stream.isEmpty() == false && ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_HLS_DOWNLOAD, false) == true)
            {
                MediaSaver.saveHls(context, stream, "zalo_story_" + owner + "_" + id);
                return;
            }
            boolean hasStream = hls != null && hls.isEmpty() == false;
            if (hasStream == true)
            {
                MediaSaver.toast(context, MediaSaver.text(ZaloStrings.isEnglish(context),
                    "This story only provides an HLS stream.", "Story này chỉ có luồng HLS."));
            }
            else
            {
                MediaSaver.toast(context, MediaSaver.text(ZaloStrings.isEnglish(context),
                    "No downloadable media found.", "Không tìm thấy media có thể tải."));
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Cannot save story", t);
        }
    }

    private static boolean closeSheet(Object sheet)
    {
        if (sheet == null)
        {
            return false;
        }
        String closeName = nonEmptyOrDefault(SettingsBridge.getMeta("dmCloseMethod"), "close");
        Class<?> current = sheet.getClass();
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method method = methods[i];
                if (closeName.equals(method.getName()) == false || method.getParameterCount() != 0)
                {
                    continue;
                }
                try
                {
                    method.setAccessible(true);
                    method.invoke(sheet);
                    return true;
                }
                catch (Throwable ignored)
                {
                    return false;
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }

    private static Constructor<?> findShortRowConstructor(Class<?> rowType)
    {
        if (rowType == null)
        {
            return null;
        }
        Constructor<?>[] constructors = rowType.getDeclaredConstructors();
        for (int i = 0; i < constructors.length; i = i + 1)
        {
            Constructor<?> constructor = constructors[i];
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length == 6 && types[0] == int.class && types[2] == Integer.class
                && types[3] == String.class && types[4] == String.class && types[5] == String.class)
            {
                constructor.setAccessible(true);
                return constructor;
            }
        }
        Constructor<?> best = null;
        int bestLength = -1;
        for (int i = 0; i < constructors.length; i = i + 1)
        {
            Constructor<?> constructor = constructors[i];
            if (constructor.isSynthetic() == true)
            {
                continue;
            }
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length < 4)
            {
                continue;
            }
            String lastName = types[types.length - 1].getName();
            if (lastName.endsWith("DefaultConstructorMarker") == true)
            {
                continue;
            }
            boolean hasInt = false;
            boolean hasString = false;
            for (int j = 0; j < types.length; j = j + 1)
            {
                if (types[j] == int.class)
                {
                    hasInt = true;
                }
                else if (types[j] == String.class)
                {
                    hasString = true;
                }
            }
            if (hasInt == true && hasString == true && types.length > bestLength)
            {
                best = constructor;
                bestLength = types.length;
            }
        }
        if (best != null)
        {
            best.setAccessible(true);
        }
        return best;
    }

    private static Object[] buildShortRowArgs(Class<?>[] types, int icon, String label, boolean fillExtraStringsEmpty)
    {
        boolean hasIntegerParam = false;
        for (int i = 0; i < types.length; i = i + 1)
        {
            if (types[i] == Integer.class)
            {
                hasIntegerParam = true;
                break;
            }
        }
        Object[] args = new Object[types.length];
        boolean usedRowId = false;
        boolean usedIcon = false;
        boolean usedLabel = false;
        for (int i = 0; i < types.length; i = i + 1)
        {
            Class<?> t = types[i];
            if (t == int.class)
            {
                if (usedRowId == false)
                {
                    args[i] = Integer.valueOf(SHORT_VIDEO_ROW_ID);
                    usedRowId = true;
                }
                else if (hasIntegerParam == false && usedIcon == false)
                {
                    args[i] = Integer.valueOf(icon);
                    usedIcon = true;
                }
                else
                {
                    args[i] = Integer.valueOf(0);
                }
            }
            else if (t == Integer.class)
            {
                if (usedIcon == false)
                {
                    args[i] = Integer.valueOf(icon);
                    usedIcon = true;
                }
                else
                {
                    args[i] = null;
                }
            }
            else if (t == String.class)
            {
                if (usedLabel == false)
                {
                    args[i] = label;
                    usedLabel = true;
                }
                else if (fillExtraStringsEmpty == true)
                {
                    args[i] = "";
                }
                else
                {
                    args[i] = null;
                }
            }
            else if (t == boolean.class || t == Boolean.class)
            {
                args[i] = Boolean.FALSE;
            }
            else if (t == long.class || t == Long.class)
            {
                args[i] = Long.valueOf(0L);
            }
            else if (t == float.class || t == Float.class)
            {
                args[i] = Float.valueOf(0.0f);
            }
            else if (t == double.class || t == Double.class)
            {
                args[i] = Double.valueOf(0.0d);
            }
            else
            {
                args[i] = null;
            }
        }
        return args;
    }

    private static void addShortRow(List<Object> items)
    {
        try
        {
            String rowClassName = SettingsBridge.getMeta("svRowClass");
            Class<?> rowType = null;
            Context context = resolveAppContext();
            if (context == null)
            {
                return;
            }
            if (rowClassName != null && rowClassName.isEmpty() == false)
            {
                rowType = Class.forName(rowClassName, false, context.getClassLoader());
            }
            else if (items.isEmpty() == false && items.get(0) != null)
            {
                rowType = items.get(0).getClass();
            }
            Constructor<?> constructor = findShortRowConstructor(rowType);
            if (constructor == null)
            {
                Log.e(LOG_TAG, "Extended media save: video row constructor not found");
                return;
            }
            int icon = resId(context, MEDIA_ICON, "drawable");
            if (icon == 0)
            {
                icon = resId(context, DOWNLOAD_ICON, "drawable");
            }
            if (icon == 0)
            {
                icon = android.R.drawable.stat_sys_download;
            }
            String label = MediaSaver.text(ZaloStrings.isEnglish(context), "Download video", "Tải video về máy");
            Class<?>[] paramTypes = constructor.getParameterTypes();
            Object[] args = buildShortRowArgs(paramTypes, icon, label, false);
            try
            {
                items.add(constructor.newInstance(args));
            }
            catch (Throwable firstError)
            {
                Object[] fallbackArgs = buildShortRowArgs(paramTypes, icon, label, true);
                items.add(constructor.newInstance(fallbackArgs));
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Extended media save: cannot add video row", t);
        }
    }

    private static boolean isShortRow(Object item)
    {
        if (item == null)
        {
            return false;
        }
        String rowClassName = SettingsBridge.getMeta("svRowClass");
        if (rowClassName != null && rowClassName.isEmpty() == false)
        {
            if (rowClassName.equals(item.getClass().getName()) == false)
            {
                return false;
            }
        }
        else if (findShortRowConstructor(item.getClass()) == null)
        {
            return false;
        }
        String idField = nonEmptyOrDefault(SettingsBridge.getMeta("svRowIdField"), "a");
        return intField(item, idField, -1) == SHORT_VIDEO_ROW_ID;
    }

    private static Object shortVideo(Object sheet)
    {
        try
        {
            if (sheet == null)
            {
                return null;
            }
            ClassLoader loader = sheet.getClass().getClassLoader();
            Class<?> contentClass = Class.forName(SHORT_CONTENT_CLASS, false, loader);
            Class<?> videoClass = Class.forName(SHORT_VIDEO_CLASS, false, loader);
            String handlerField = SettingsBridge.getMeta("svHandlerField");
            Object preferred = null;
            if (handlerField != null && handlerField.isEmpty() == false)
            {
                preferred = objectField(sheet, handlerField);
                Object found = findVideoInHandler(preferred, contentClass, videoClass);
                if (found != null)
                {
                    return found;
                }
            }
            List<Field> fieldList = ZaloModel.fields(sheet.getClass());
            for (int i = 0; i < fieldList.size(); i = i + 1)
            {
                Field field = fieldList.get(i);
                Class<?> type = field.getType();
                String typeName = type.getName();
                if (type.isPrimitive() == true || typeName.startsWith("java.") == true
                    || typeName.startsWith("android.") == true || typeName.startsWith("kotlin.") == true)
                {
                    continue;
                }
                field.setAccessible(true);
                Object candidate = field.get(sheet);
                if (candidate == null || candidate == preferred)
                {
                    continue;
                }
                Object found = findVideoInHandler(candidate, contentClass, videoClass);
                if (found != null)
                {
                    return found;
                }
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Extended media save: video lookup failed", t);
        }
        return null;
    }

    private static Object findVideoInHandler(Object handler, Class<?> contentClass, Class<?> videoClass) throws IllegalAccessException
    {
        if (handler == null)
        {
            return null;
        }
        Class<?> c = handler.getClass();
        while (c != null && c != Object.class)
        {
            Field[] fields = c.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true)
                {
                    continue;
                }
                if (contentClass.isAssignableFrom(field.getType()) == false && field.getType() != Object.class)
                {
                    continue;
                }
                field.setAccessible(true);
                Object value = field.get(handler);
                if (value != null && videoClass.isInstance(value) == true)
                {
                    return value;
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static boolean isDownloadableShortVideo(Object video)
    {
        if (video == null)
        {
            return false;
        }
        if (resolveShortDirectUrl(video) != null || resolveShortHlsUrl(video) != null)
        {
            return true;
        }
        return false;
    }

    private static List<String> collectShortVideoCandidateUrls(Object video)
    {
        ArrayList<String> urls = new ArrayList<String>();
        if (video == null)
        {
            return urls;
        }
        String directField = SettingsBridge.getMeta("svVideoDirectField");
        if (directField != null && directField.isEmpty() == false)
        {
            String u = normalizeUrl(objectField(video, directField));
            if (u != null && urls.contains(u) == false)
            {
                urls.add(u);
            }
        }
        String hlsField = SettingsBridge.getMeta("svVideoHlsField");
        if (hlsField != null && hlsField.isEmpty() == false)
        {
            String u = normalizeUrl(objectField(video, hlsField));
            if (u != null && urls.contains(u) == false)
            {
                urls.add(u);
            }
        }
        if (urls.isEmpty() == true)
        {
            List<Field> allFields = ZaloModel.fields(video.getClass());
            for (int i = 0; i < allFields.size(); i = i + 1)
            {
                Field f = allFields.get(i);
                if (f.getType() != String.class)
                {
                    continue;
                }
                try
                {
                    f.setAccessible(true);
                    String u = normalizeUrl(f.get(video));
                    if (u != null && urls.contains(u) == false)
                    {
                        urls.add(u);
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return urls;
    }

    private static String resolveShortDirectUrl(Object video)
    {
        List<String> candidates = collectShortVideoCandidateUrls(video);
        for (int i = 0; i < candidates.size(); i = i + 1)
        {
            String u = candidates.get(i);
            if (MediaSaver.isHlsUrl(u) == false)
            {
                return u;
            }
        }
        return null;
    }

    private static String resolveShortHlsUrl(Object video)
    {
        List<String> candidates = collectShortVideoCandidateUrls(video);
        for (int i = 0; i < candidates.size(); i = i + 1)
        {
            String u = candidates.get(i);
            if (MediaSaver.isHlsUrl(u) == true)
            {
                return u;
            }
        }
        return null;
    }

    private static void dismissShortSheet(Object sheet)
    {
        if (sheet == null)
        {
            return;
        }
        String dismissName = SettingsBridge.getMeta("svDismissMethod");
        if (dismissName == null || dismissName.isEmpty() == true)
        {
            dismissName = "w6";
        }
        try
        {
            Method m = sheet.getClass().getMethod(dismissName);
            m.setAccessible(true);
            m.invoke(sheet);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static Object objectField(Object target, String name)
    {
        if (target == null || name == null || name.isEmpty() == true)
        {
            return null;
        }
        Class<?> c = target.getClass();
        while (c != null && c != Object.class)
        {
            try
            {
                Field field = c.getDeclaredField(name);
                if (Modifier.isStatic(field.getModifiers()) == false)
                {
                    field.setAccessible(true);
                    Object value = field.get(target);
                    if (value != null)
                    {
                        return value;
                    }
                }
            }
            catch (NoSuchFieldException ignored)
            {
            }
            catch (Throwable ignored)
            {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static int intField(Object target, String name, int fallback)
    {
        if (target == null || name == null || name.isEmpty() == true)
        {
            return fallback;
        }
        Class<?> c = target.getClass();
        while (c != null && c != Object.class)
        {
            try
            {
                Field field = c.getDeclaredField(name);
                if (field.getType() == int.class)
                {
                    field.setAccessible(true);
                    return field.getInt(target);
                }
            }
            catch (NoSuchFieldException ignored)
            {
            }
            catch (Throwable ignored)
            {
            }
            c = c.getSuperclass();
        }
        return fallback;
    }

    private static String normalizeUrl(Object value)
    {
        if ((value instanceof String) == false)
        {
            return null;
        }
        String url = ((String) value).trim();
        if (url.isEmpty() == true || "null".equals(url) == true || url.startsWith("http") == false)
        {
            return null;
        }
        return url;
    }

    private static String nonEmptyOrDefault(String value, String fallback)
    {
        if (value == null || value.isEmpty() == true)
        {
            return fallback;
        }
        return value;
    }

    private static String stamp()
    {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }

    private static int resId(Context context, String name, String type)
    {
        Resources resources = context.getResources();
        int id = resources.getIdentifier(name, type, context.getPackageName());
        if (id == 0)
        {
            id = resources.getIdentifier(name, type, ZaloSignatureBypass.ORIGINAL_PACKAGE_NAME);
        }
        return id;
    }

    private static Context resolveAppContext()
    {
        Context ctx = ZaloSignatureBypass.getAppContext();
        if (ctx != null)
        {
            return ctx;
        }
        Context act = ActivityResultBridge.getCurrentActivity();
        if (act != null)
        {
            return act.getApplicationContext();
        }
        return null;
    }
}
