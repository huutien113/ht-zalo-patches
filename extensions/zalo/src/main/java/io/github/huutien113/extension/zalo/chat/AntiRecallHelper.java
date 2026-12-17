package io.github.huutien113.extension.zalo.chat;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Locale;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;
import io.github.huutien113.extension.zalo.settings.SettingsRegistry;

public final class AntiRecallHelper
{
    private static final class DrawState
    {
        final Canvas realCanvas;
        final Bitmap bmp;
        final int left;
        final int top;
        final int right;
        final int bottom;
        final boolean isDelete;

        DrawState(Canvas realCanvas, Bitmap bmp, int left, int top, int right, int bottom, boolean isDelete)
        {
            this.realCanvas = realCanvas;
            this.bmp = bmp;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.isDelete = isDelete;
        }
    }

    private static final String FAKE_QUOTE_ATTACH = "{\"properties\":{\"color\":0,\"size\":0,\"type\":0,\"subType\":0,\"ext\":\"{\\\"shouldParseLinkOrContact\\\":0}\"},\"msgBubbleLayoutType\":0,\"generatedBy\":\"AntiRecallDeleteHook\"}";
    private static final ThreadLocal<DrawState> DRAW_STATE = new ThreadLocal<DrawState>();
    private static final ThreadLocal<WeakReference<Object>> CURRENT_TIME_ROW = new ThreadLocal<WeakReference<Object>>();

    private static volatile Field sMyUserIdField = null;
    private static volatile Field[] sChatRowMsgFields = null;
    private static volatile Field sChatMsgTypeField = null;
    private static volatile Field sQuoteField = null;
    private static volatile Field sQuoteAttrField = null;

    private AntiRecallHelper()
    {
    }

    public static void onChatPayload(JSONObject payload)
    {
        if (payload == null)
        {
            return;
        }
        boolean enableRecall = ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_ANTI_RECALL, false);
        boolean enableDelete = ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_ANTI_DELETE, false);
        if (enableRecall == false && enableDelete == false)
        {
            return;
        }
        if (payload.has("msg") == false)
        {
            return;
        }
        try
        {
            JSONArray msgArray = payload.optJSONArray("msg");
            if (msgArray == null)
            {
                return;
            }
            for (int i = 0; i < msgArray.length(); i = i + 1)
            {
                try
                {
                    JSONObject entry = msgArray.optJSONObject(i);
                    if (entry == null)
                    {
                        continue;
                    }
                    JSONObject msgObject = entry.optJSONObject("text");
                    if (msgObject == null || msgObject.has("type") == false)
                    {
                        continue;
                    }
                    JSONObject dataObject = msgObject.optJSONObject("data");
                    if (dataObject == null)
                    {
                        continue;
                    }
                    String type = msgObject.optString("type", "");
                    if ("chat.undo".equals(type) == true && enableRecall == true)
                    {
                        handleUndoMessage(msgObject, dataObject);
                    }
                    else if ("chat.delete".equals(type) == true && enableDelete == true)
                    {
                        handleDeleteMessage(msgObject, dataObject);
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void handleUndoMessage(JSONObject msgObject, JSONObject dataObject) throws Exception
    {
        long senderId = dataObject.getLong("fromU");
        String currentUserId = getCurrentUserId();
        boolean isFromMe = String.valueOf(senderId).equals(currentUserId);
        if (isFromMe == true && ZaloConfig.getBoolean(ZaloConfig.KEY_ANTI_RECALL_INCLUDE_ME, false) == false)
        {
            return;
        }
        JSONObject attachObj = dataObject.getJSONObject("attach");
        long cliMsgId = attachObj.getLong("cliMsgId");
        long globalMsgId = attachObj.getLong("globalMsgId");
        long ts = dataObject.getLong("ts");

        msgObject.put("type", "webchat");
        if (isFromMe == true)
        {
            dataObject.put("msg", ZaloStrings.tr("messageRecalledByYou"));
        }
        else
        {
            dataObject.put("msg", ZaloStrings.tr("messageRecalledBySender"));
        }
        dataObject.put("attach", "");

        JSONObject fakeQuote = new JSONObject();
        fakeQuote.put("ownerId", senderId);
        fakeQuote.put("gOwnerId", JSONObject.NULL);
        fakeQuote.put("cliMsgId", cliMsgId);
        fakeQuote.put("globalMsgId", globalMsgId);
        fakeQuote.put("cliMsgType", 1);
        fakeQuote.put("ts", ts);
        fakeQuote.put("msg", ZaloStrings.tr("recalledMessageLabel"));
        fakeQuote.put("attach", FAKE_QUOTE_ATTACH);
        fakeQuote.put("fromD", ZaloStrings.tr("moduleName") + " by huutien113");
        fakeQuote.put("ttl", 0);
        dataObject.put("quote", fakeQuote);
        dataObject.put("paramsExt", createParamsExt());
    }

    private static void handleDeleteMessage(JSONObject msgObject, JSONObject dataObject) throws Exception
    {
        JSONObject attachObj = dataObject.getJSONObject("attach");
        JSONArray contents = attachObj.getJSONArray("contents");
        if (contents.length() == 0)
        {
            return;
        }
        JSONObject content = contents.getJSONObject(contents.length() - 1);
        long deleterId = dataObject.getLong("fromU");
        String currentUserId = getCurrentUserId();
        boolean isFromMe = String.valueOf(deleterId).equals(currentUserId);
        if (isFromMe == true && ZaloConfig.getBoolean(ZaloConfig.KEY_ANTI_DELETE_INCLUDE_MY_DELETION, false) == false)
        {
            return;
        }

        msgObject.put("type", "webchat");
        if (isFromMe == true)
        {
            dataObject.put("msg", ZaloStrings.tr("messageDeletedByYou"));
        }
        else
        {
            dataObject.put("msg", ZaloStrings.tr("messageDeletedBySender"));
        }
        dataObject.put("attach", "");

        JSONObject fakeQuote = new JSONObject();
        fakeQuote.put("ownerId", content.getLong("uidFrom"));
        fakeQuote.put("gOwnerId", JSONObject.NULL);
        fakeQuote.put("cliMsgId", content.getLong("clientDelMsgId"));
        fakeQuote.put("globalMsgId", content.getLong("globalDelMsgId"));
        fakeQuote.put("cliMsgType", 1);
        fakeQuote.put("ts", content.getLong("clientDelMsgId"));
        String quoteLabel = ZaloStrings.tr("deletedMessageLabel");
        if (contents.length() > 1)
        {
            quoteLabel = quoteLabel + " (" + contents.length() + ")";
        }
        fakeQuote.put("msg", quoteLabel);
        fakeQuote.put("attach", FAKE_QUOTE_ATTACH);
        fakeQuote.put("fromD", ZaloStrings.tr("moduleName") + " by huutien113");
        fakeQuote.put("ttl", 0);
        dataObject.put("quote", fakeQuote);
        dataObject.put("paramsExt", createParamsExt());
    }

    private static JSONObject createParamsExt() throws Exception
    {
        JSONObject paramsExt = new JSONObject();
        paramsExt.put("notifyActionCate", 0);
        paramsExt.put("containType", 0);
        paramsExt.put("forceNotify", 0);
        paramsExt.put("notifyTTL", 0);
        paramsExt.put("countUnread", 1);
        paramsExt.put("platformType", 0);
        paramsExt.put("refactorType", 0);
        return paramsExt;
    }

    public static String getCurrentUserId()
    {
        try
        {
            Field cached = sMyUserIdField;
            if (cached == null)
            {
                ClassLoader loader = AntiRecallHelper.class.getClassLoader();
                Context ctx = ZaloSignatureBypass.getAppContext();
                if (ctx != null && ctx.getClassLoader() != null)
                {
                    loader = ctx.getClassLoader();
                }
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

    public static Canvas beforeDrawBubble(Object chatRow, Canvas canvas, int left, int top, int right, int bottom)
    {
        DRAW_STATE.remove();
        boolean enableRecall = ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_ANTI_RECALL, false);
        boolean enableDelete = ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_ANTI_DELETE, false);
        if (enableRecall == false && enableDelete == false)
        {
            return null;
        }
        if (chatRow == null || canvas == null)
        {
            return null;
        }
        try
        {
            SettingsRegistry.ensureRegistered();
            Object msg = extractMessageFromChatRow(chatRow);
            if (msg == null)
            {
                return null;
            }
            if (isSupportedBubbleMsgType(msg) == false)
            {
                return null;
            }
            Object quote = extractQuoteFromMessage(msg);
            if (quote == null)
            {
                return null;
            }
            if (isGeneratedByAntiRecallHook(quote) == false)
            {
                return null;
            }
            boolean isDelete = isDeletedBubble(msg, quote);
            if (isDelete == true && enableDelete == false)
            {
                return null;
            }
            if (isDelete == false && enableRecall == false)
            {
                return null;
            }
            int w = right - left;
            int h = bottom - top;
            if (w <= 0 || h <= 0)
            {
                return null;
            }
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas probeCanvas = new Canvas(bmp);
            probeCanvas.translate(-left, -top);
            DRAW_STATE.set(new DrawState(canvas, bmp, left, top, right, bottom, isDelete));
            return probeCanvas;
        }
        catch (Throwable ignored)
        {
            DRAW_STATE.remove();
        }
        return null;
    }

    public static void afterDrawBubble()
    {
        DrawState state = DRAW_STATE.get();
        DRAW_STATE.remove();
        if (state == null)
        {
            return;
        }
        try
        {
            int w = state.right - state.left;
            int h = state.bottom - state.top;
            if (w <= 0 || h <= 0)
            {
                return;
            }
            int sampleColor = state.bmp.getPixel(w / 4, h / 4);
            double lum = (0.299 * Color.red(sampleColor) + 0.587 * Color.green(sampleColor) + 0.114 * Color.blue(sampleColor)) / 255.0;
            boolean darkTheme = lum < 0.5;

            RectF rect = new RectF(state.left, state.top, state.right, state.bottom);
            Paint fill = new Paint();
            fill.setStyle(Paint.Style.FILL);
            if (state.isDelete == false)
            {
                if (darkTheme == true)
                {
                    fill.setColor(0xB0403800);
                }
                else
                {
                    fill.setColor(0xDDFFFFDD);
                }
            }
            else
            {
                if (darkTheme == true)
                {
                    fill.setColor(0xB0400000);
                }
                else
                {
                    fill.setColor(0xDDFFDDDD);
                }
            }
            fill.setAntiAlias(true);
            state.realCanvas.drawRoundRect(rect, 24f, 24f, fill);

            Paint paint = new Paint();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4f);
            if (state.isDelete == false)
            {
                paint.setColor(0xFFFBC02D);
            }
            else
            {
                paint.setColor(0xFFE53935);
            }
            paint.setAntiAlias(true);
            paint.setPathEffect(new DashPathEffect(new float[] { 20f, 12f }, 0f));
            state.realCanvas.drawRoundRect(rect, 24f, 24f, paint);
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (state.bmp != null && state.bmp.isRecycled() == false)
            {
                state.bmp.recycle();
            }
        }
    }

    private static Object extractMessageFromChatRow(Object chatRow) throws IllegalAccessException
    {
        Field[] fields = resolveChatRowMsgFields(chatRow.getClass());
        if (fields == null)
        {
            return null;
        }
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            if (field == null)
            {
                continue;
            }
            Object msg = field.get(chatRow);
            if (msg != null)
            {
                return msg;
            }
        }
        return null;
    }

    private static Field[] resolveChatRowMsgFields(Class<?> chatRowClass)
    {
        Field[] cached = sChatRowMsgFields;
        if (cached != null)
        {
            return cached;
        }
        String meta = SettingsBridge.getMeta("chatRowMsgFields");
        if (meta == null || meta.length() == 0)
        {
            return null;
        }
        String[] names = meta.split(",");
        ArrayList<Field> resolved = new ArrayList<Field>();
        for (int i = 0; i < names.length; i = i + 1)
        {
            String name = names[i].trim();
            if (name.length() == 0)
            {
                continue;
            }
            Field field = findFieldInHierarchy(chatRowClass, name);
            if (field != null)
            {
                field.setAccessible(true);
                resolved.add(field);
            }
        }
        if (resolved.isEmpty() == true)
        {
            return null;
        }
        Field[] arr = resolved.toArray(new Field[resolved.size()]);
        sChatRowMsgFields = arr;
        return arr;
    }

    private static boolean isSupportedBubbleMsgType(Object msg) throws IllegalAccessException
    {
        Field typeField = resolveChatMsgTypeField(msg.getClass());
        if (typeField == null)
        {
            return false;
        }
        Object val = typeField.get(msg);
        if ((val instanceof Integer) == true && ((Integer) val).intValue() == 0)
        {
            return true;
        }
        return false;
    }

    private static Field resolveChatMsgTypeField(Class<?> msgClass)
    {
        Field cached = sChatMsgTypeField;
        if (cached != null)
        {
            return cached;
        }
        String fieldName = SettingsBridge.getMeta("chatMsgTypeField");
        if (fieldName == null || fieldName.length() == 0)
        {
            return null;
        }
        Field field = findFieldInHierarchy(msgClass, fieldName);
        if (field != null)
        {
            field.setAccessible(true);
            sChatMsgTypeField = field;
        }
        return field;
    }

    private static Object extractQuoteFromMessage(Object msg) throws IllegalAccessException
    {
        Field cached = sQuoteField;
        if (cached != null)
        {
            return cached.get(msg);
        }
        Field[] publicFields = msg.getClass().getFields();
        Object found = scanQuoteFieldList(msg, publicFields);
        if (found != null)
        {
            return found;
        }
        Class<?> current = msg.getClass();
        while (current != null && current != Object.class)
        {
            Field[] declared = current.getDeclaredFields();
            found = scanQuoteFieldList(msg, declared);
            if (found != null)
            {
                return found;
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Object scanQuoteFieldList(Object msg, Field[] fields) throws IllegalAccessException
    {
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field f = fields[i];
            Class<?> type = f.getType();
            if (type.isPrimitive() == true || String.class.equals(type) == true)
            {
                continue;
            }
            f.setAccessible(true);
            Object value = f.get(msg);
            if (value == null)
            {
                continue;
            }
            String valueStr = value.toString();
            if (valueStr.startsWith("replySenderUid=") == false)
            {
                continue;
            }
            if (valueStr.contains("replySenderGlobalUid=") == false)
            {
                continue;
            }
            sQuoteField = f;
            return value;
        }
        return null;
    }

    private static boolean isGeneratedByAntiRecallHook(Object quote) throws IllegalAccessException
    {
        Field cached = sQuoteAttrField;
        if (cached != null)
        {
            Object attr = cached.get(quote);
            if ((attr instanceof String) == true && isGeneratedByHookStr((String) attr) == true)
            {
                return true;
            }
            return false;
        }
        Field[] publicFields = quote.getClass().getFields();
        if (scanQuoteAttrFieldList(quote, publicFields) == true)
        {
            return true;
        }
        Class<?> current = quote.getClass();
        while (current != null && current != Object.class)
        {
            Field[] declared = current.getDeclaredFields();
            if (scanQuoteAttrFieldList(quote, declared) == true)
            {
                return true;
            }
            current = current.getSuperclass();
        }
        return false;
    }

    private static boolean scanQuoteAttrFieldList(Object quote, Field[] fields) throws IllegalAccessException
    {
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field f = fields[i];
            Class<?> type = f.getType();
            if (type.isPrimitive() == true || String.class.equals(type) == false)
            {
                continue;
            }
            f.setAccessible(true);
            Object raw = f.get(quote);
            if ((raw instanceof String) == false)
            {
                continue;
            }
            String value = (String) raw;
            if (isGeneratedByHookJson(value) == true)
            {
                sQuoteAttrField = f;
                return true;
            }
        }
        return false;
    }

    private static boolean isGeneratedByHookStr(String value)
    {
        if (value == null)
        {
            return false;
        }
        if (value.endsWith(",\"generatedBy\":\"AntiRecallDeleteHook\"}") == true)
        {
            return true;
        }
        return isGeneratedByHookJson(value);
    }

    private static boolean isGeneratedByHookJson(String value)
    {
        if (value == null)
        {
            return false;
        }
        if (value.contains("\"generatedBy\":\"AntiRecallDeleteHook\"") == false)
        {
            return false;
        }
        try
        {
            JSONObject obj = new JSONObject(value);
            if ("AntiRecallDeleteHook".equals(obj.optString("generatedBy")) == true)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static boolean isDeletedBubble(Object msg, Object quote)
    {
        String msgStrLower = msg.toString().toLowerCase(Locale.ROOT);
        String quoteStrLower = quote.toString().toLowerCase(Locale.ROOT);
        boolean hasDeleteWord = false;
        if (msgStrLower.contains("xóa") == true || msgStrLower.contains("xoá") == true || msgStrLower.contains("dele") == true)
        {
            hasDeleteWord = true;
        }
        if (quoteStrLower.contains("xóa") == true || quoteStrLower.contains("xoá") == true || quoteStrLower.contains("dele") == true)
        {
            hasDeleteWord = true;
        }
        boolean hasRecallWord = false;
        if (msgStrLower.contains("thu hồi") == true || msgStrLower.contains("reca") == true)
        {
            hasRecallWord = true;
        }
        if (quoteStrLower.contains("thu hồi") == true || quoteStrLower.contains("reca") == true)
        {
            hasRecallWord = true;
        }
        if (hasDeleteWord == true && hasRecallWord == false)
        {
            return true;
        }
        return false;
    }

    public static void onGetCurrentTimeTextEnter(Object chatRow)
    {
        if (chatRow == null)
        {
            CURRENT_TIME_ROW.remove();
            return;
        }
        CURRENT_TIME_ROW.set(new WeakReference<Object>(chatRow));
    }

    public static String onGetCurrentTimeTextExit(String original)
    {
        WeakReference<Object> ref = CURRENT_TIME_ROW.get();
        CURRENT_TIME_ROW.remove();
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_MARK_RECALLED, false) == false || original == null)
        {
            return original;
        }
        if (ref == null)
        {
            return original;
        }
        Object row = ref.get();
        if (row == null || isRecalledRow(row) == false)
        {
            return original;
        }
        String prefix = "Đã thu hồi vào lúc ";
        if (ZaloStrings.isEnglish(null) == true)
        {
            prefix = "Recalled at ";
        }
        if (original.startsWith(prefix) == true)
        {
            return original;
        }
        return prefix + original;
    }

    private static boolean isRecalledRow(Object row)
    {
        if (row == null)
        {
            return false;
        }
        boolean hasRecallHint = false;
        boolean hasDeleteHint = false;
        try
        {
            Class<?> current = row.getClass();
            while (current != null && current != Object.class)
            {
                Field[] fields = current.getDeclaredFields();
                for (int i = 0; i < fields.length; i = i + 1)
                {
                    Field field = fields[i];
                    if (field.getType().isPrimitive() == true)
                    {
                        continue;
                    }
                    field.setAccessible(true);
                    Object value = field.get(row);
                    if (value == null)
                    {
                        continue;
                    }
                    String text = String.valueOf(value).toLowerCase(Locale.ROOT);
                    if (text.contains("tin nhắn đã bị xóa") == true
                        || text.contains("tin nhắn đã bị xoá") == true
                        || text.contains("xem tin nhắn bị xóa") == true
                        || text.contains("xem tin nhắn bị xoá") == true
                        || text.contains("tin nhắn này đã bị người gửi xoá") == true
                        || text.contains("tin nhắn này đã được bạn xoá") == true
                        || text.contains("message deleted") == true
                        || text.contains("this message was deleted") == true)
                    {
                        hasDeleteHint = true;
                    }
                    if (text.contains("msgactionundo") == true
                        || text.contains("tin nhắn đã được thu hồi") == true
                        || text.contains("xem tin nhắn bị thu hồi") == true
                        || text.contains("tin nhắn này đã bị người gửi thu hồi") == true
                        || text.contains("tin nhắn này đã được bạn thu hồi") == true
                        || text.contains("message recalled") == true
                        || text.contains("this message was recalled") == true
                        || text.contains("undo") == true)
                    {
                        hasRecallHint = true;
                    }
                }
                current = current.getSuperclass();
            }
        }
        catch (Throwable ignored)
        {
        }
        if (hasDeleteHint == true)
        {
            return false;
        }
        return hasRecallHint;
    }

    private static Field findFieldInHierarchy(Class<?> clazz, String name)
    {
        Class<?> current = clazz;
        while (current != null && current != Object.class)
        {
            try
            {
                return current.getDeclaredField(name);
            }
            catch (NoSuchFieldException ignored)
            {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}
