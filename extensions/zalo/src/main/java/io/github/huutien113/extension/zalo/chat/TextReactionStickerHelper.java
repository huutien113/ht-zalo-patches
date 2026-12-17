package io.github.huutien113.extension.zalo.chat;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.util.Log;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;

public final class TextReactionStickerHelper
{
    private static final String LOG_TAG = "HTZaloPatches";
    private static final String SEARCH_FIELD = "com.zing.zalo.zdesign.component.SearchField";
    private static final String CONVERSATION_CLASS = "com.zing.zalo.data.chat.model.tabmessage.Conversation";
    private static final String MEDIA_ITEM = "com.zing.zalo.data.mediapicker.model.MediaItem";
    private static final String VIDEO_ITEM = "com.zing.zalo.data.mediapicker.model.VideoItem";

    private static final int REACTION_ROW_ID = 0x5a785101;
    private static final int STICKER_BUTTON_ID = 0x5a785102;
    private static final long MAX_IMAGE_BYTES = 50L * 1024L * 1024L;

    private static final ThreadLocal<ReactionSheetArgs> REACTION_SHEET_ARGS = new ThreadLocal<ReactionSheetArgs>();
    private static final ThreadLocal<Object> MEDIA_PICKER_OBJ = new ThreadLocal<Object>();
    private static final ThreadLocal<Object> PHOTO_PREVIEW_OBJ = new ThreadLocal<Object>();

    private static volatile boolean reactionResolved = false;
    private static volatile Method reactionSendMethod;
    private static volatile Class<?> reactionMessageClass;
    private static volatile Class<?> reactionModelClass;
    private static volatile Constructor<?> reactionModelCtor;

    private static volatile boolean stickerResolved = false;
    private static volatile Class<?> mediaItemClass;
    private static volatile Class<?> videoItemClass;
    private static volatile Method previewCurrentItemMethod;
    private static volatile Method pickerSelectedListMethod;
    private static volatile Method stickerUriMethod;
    private static volatile Method stickerSendMethod;

    private static final class ReactionSheetArgs
    {
        final Object sheet;
        final ViewGroup parent;

        ReactionSheetArgs(Object sheet, ViewGroup parent)
        {
            this.sheet = sheet;
            this.parent = parent;
        }
    }

    private TextReactionStickerHelper()
    {
    }

    private static String tr(String vi, String en)
    {
        if (ZaloStrings.isEnglish(null) == true)
        {
            return en;
        }
        return vi;
    }

    public static void onReactionSheetEnter(Object sheet, ViewGroup parent)
    {
        if (sheet != null && parent != null)
        {
            REACTION_SHEET_ARGS.set(new ReactionSheetArgs(sheet, parent));
        }
        else
        {
            REACTION_SHEET_ARGS.remove();
        }
    }

    public static void onReactionSheetExit()
    {
        ReactionSheetArgs args = REACTION_SHEET_ARGS.get();
        REACTION_SHEET_ARGS.remove();
        if (args == null)
        {
            return;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_TEXT_REACTIONS, false) == false)
        {
            return;
        }
        ensureReactionResolved(classLoaderOf(args.sheet));
        installDirectReactionRow(args.sheet, args.parent);
    }

    public static void onMediaPickerEnter(Object picker)
    {
        if (picker != null)
        {
            MEDIA_PICKER_OBJ.set(picker);
        }
        else
        {
            MEDIA_PICKER_OBJ.remove();
        }
    }

    public static void onMediaPickerExit(final View rootView)
    {
        final Object picker = MEDIA_PICKER_OBJ.get();
        MEDIA_PICKER_OBJ.remove();
        if (picker == null || rootView == null)
        {
            return;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_SEND_PHOTO_AS_STICKER, false) == false)
        {
            return;
        }
        ensureStickerResolved(classLoaderOf(picker));
        rootView.post(new Runnable()
        {
            @Override
            public void run()
            {
                installBottomStickerButton(picker, rootView);
            }
        });
    }

    public static void onPhotoPreviewEnter(Object preview)
    {
        if (preview != null)
        {
            PHOTO_PREVIEW_OBJ.set(preview);
        }
        else
        {
            PHOTO_PREVIEW_OBJ.remove();
        }
    }

    public static void onPhotoPreviewExit(View rootView)
    {
        Object preview = PHOTO_PREVIEW_OBJ.get();
        PHOTO_PREVIEW_OBJ.remove();
        if (preview == null || rootView == null)
        {
            return;
        }
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_SEND_PHOTO_AS_STICKER, false) == false)
        {
            return;
        }
        ensureStickerResolved(classLoaderOf(preview));
        installPreviewPhotoStickerButton(preview, rootView);
    }

    private static synchronized void ensureReactionResolved(ClassLoader loader)
    {
        if (reactionResolved == true)
        {
            return;
        }
        reactionResolved = true;
        try
        {
            String sendClsName = SettingsBridge.getMeta("trReactionSendClass");
            String sendMethodName = SettingsBridge.getMeta("trReactionSendMethod");
            String msgClsName = SettingsBridge.getMeta("trReactionMsgClass");
            String modelClsName = SettingsBridge.getMeta("trReactionModelClass");
            if (sendClsName == null || sendMethodName == null || msgClsName == null || modelClsName == null)
            {
                return;
            }
            Class<?> sendClass = Class.forName(sendClsName, false, loader);
            Class<?> msgClass = Class.forName(msgClsName, false, loader);
            Class<?> modelClass = Class.forName(modelClsName, false, loader);
            Method send = sendClass.getDeclaredMethod(sendMethodName, msgClass, modelClass, int.class, boolean.class, JSONObject.class);
            send.setAccessible(true);
            reactionSendMethod = send;
            reactionMessageClass = msgClass;
            reactionModelClass = modelClass;
            reactionModelCtor = constructorByParams(modelClass, int.class, int.class, int.class, long.class, String.class);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "TextReaction resolve failed", t);
        }
    }

    private static synchronized void ensureStickerResolved(ClassLoader loader)
    {
        if (stickerResolved == true)
        {
            return;
        }
        stickerResolved = true;
        try
        {
            mediaItemClass = Class.forName(MEDIA_ITEM, false, loader);
            videoItemClass = Class.forName(VIDEO_ITEM, false, loader);

            String previewMethodName = SettingsBridge.getMeta("trPreviewItemMethod");
            if (previewMethodName != null && previewMethodName.length() > 0)
            {
                try
                {
                    Class<?> previewClass = Class.forName("com.zing.zalo.ui.picker.landingpage.LandingPageView", false, loader);
                    Method m = previewClass.getDeclaredMethod(previewMethodName);
                    m.setAccessible(true);
                    previewCurrentItemMethod = m;
                }
                catch (Throwable ignored)
                {
                }
            }

            String pickerMethodName = SettingsBridge.getMeta("trPickerSelectedMethod");
            if (pickerMethodName != null && pickerMethodName.length() > 0)
            {
                try
                {
                    Class<?> pickerClass = Class.forName("com.zing.zalo.ui.picker.mediapicker.MediaPickerView", false, loader);
                    Method m = pickerClass.getDeclaredMethod(pickerMethodName);
                    m.setAccessible(true);
                    pickerSelectedListMethod = m;
                }
                catch (Throwable ignored)
                {
                }
            }

            String uriClsName = SettingsBridge.getMeta("trStickerUriClass");
            String uriMethodName = SettingsBridge.getMeta("trStickerUriMethod");
            if (uriClsName != null && uriMethodName != null && mediaItemClass != null)
            {
                try
                {
                    Class<?> uriClass = Class.forName(uriClsName, false, loader);
                    Method m = uriClass.getDeclaredMethod(uriMethodName, mediaItemClass);
                    m.setAccessible(true);
                    stickerUriMethod = m;
                }
                catch (Throwable ignored)
                {
                }
            }

            String sendClsName = SettingsBridge.getMeta("trStickerSendClass");
            String sendMethodName = SettingsBridge.getMeta("trStickerSendMethod");
            String objClsName = SettingsBridge.getMeta("trStickerObjClass");
            if (sendClsName != null && sendMethodName != null && objClsName != null)
            {
                Class<?> sendClass = Class.forName(sendClsName, false, loader);
                Class<?> objClass = Class.forName(objClsName, false, loader);
                Method m = sendClass.getDeclaredMethod(
                    sendMethodName,
                    String.class,
                    String.class,
                    String.class,
                    objClass,
                    String.class,
                    boolean.class,
                    boolean.class
                );
                m.setAccessible(true);
                stickerSendMethod = m;
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "PhotoSticker resolve failed", t);
        }
    }

    private static void installDirectReactionRow(final Object sheet, ViewGroup root)
    {
        try
        {
            View anchor = findView(root, SEARCH_FIELD);
            if (anchor == null || (anchor.getParent() instanceof ViewGroup) == false)
            {
                return;
            }
            ViewGroup parent = (ViewGroup) anchor.getParent();
            if (parent.findViewById(REACTION_ROW_ID) != null)
            {
                return;
            }

            Context context = parent.getContext();
            LinearLayout row = new LinearLayout(context);
            row.setId(REACTION_ROW_ID);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(context, 6), 0, 0);

            final EditText input = new EditText(context);
            input.setHint(tr("Nhập chữ", "Enter text"));
            input.setTextColor(0xFFB0B0B0);
            input.setHintTextColor(0xFF727273);
            input.setTextSize(14f);
            input.setSingleLine(true);
            input.setFilters(new InputFilter[] { new InputFilter.LengthFilter(32) });
            input.setImeOptions(4);
            input.setBackgroundColor(0);
            input.setPadding(dp(context, 8), 0, dp(context, 8), 0);
            LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            );
            row.addView(input, inputParams);

            TextView send = new TextView(context);
            send.setText(tr("Gửi", "Send"));
            send.setTextColor(0xFF72B7FE);
            send.setTextSize(13f);
            send.setGravity(0x11);
            send.setPadding(dp(context, 4), 0, dp(context, 4), 0);
            send.setContentDescription(tr("Gửi cảm xúc chữ trực tiếp", "Send a text reaction"));
            row.addView(send, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            send.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    sendTextReaction(sheet, input);
                }
            });
            input.setOnEditorActionListener(new TextView.OnEditorActionListener()
            {
                @Override
                public boolean onEditorAction(TextView v, int actionId, KeyEvent event)
                {
                    if (actionId == 4 || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN))
                    {
                        sendTextReaction(sheet, input);
                        return true;
                    }
                    return false;
                }
            });

            ViewGroup.LayoutParams source = anchor.getLayoutParams();
            int height = dp(context, 52);
            if (source != null && source.height > 0)
            {
                height = source.height;
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                height
            );
            parent.addView(row, Math.max(0, parent.indexOfChild(anchor)), params);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Direct reaction row failed", t);
        }
    }

    private static void sendTextReaction(Object sheet, EditText input)
    {
        Context context = input.getContext();
        String text = input.getText().toString().trim();
        if (text.isEmpty() == true || text.codePointCount(0, text.length()) > 32)
        {
            input.setError(tr("Nhập từ 1 đến 32 ký tự", "Enter 1 to 32 characters"));
            return;
        }
        if (reactionSendMethod == null || reactionMessageClass == null || reactionModelClass == null)
        {
            toast(context, tr("Không gửi được cảm xúc chữ trên phiên bản Zalo này.", "Text reactions are unavailable on this Zalo build."));
            return;
        }
        try
        {
            Object message = findInstanceFieldByType(sheet, reactionMessageClass);
            if (message == null)
            {
                toast(context, tr("Không tìm thấy tin nhắn đang chọn.", "No message is selected."));
                return;
            }
            Object reaction = buildReactionObject(text);
            if (reaction == null)
            {
                toast(context, tr("Không gửi được cảm xúc chữ trên phiên bản Zalo này.", "Text reactions are unavailable on this Zalo build."));
                return;
            }
            reactionSendMethod.invoke(null, message, reaction, Integer.valueOf(6), Boolean.FALSE, null);
            input.setText("");
            Object immObj = context.getSystemService(Context.INPUT_METHOD_SERVICE);
            if ((immObj instanceof InputMethodManager) == true)
            {
                ((InputMethodManager) immObj).hideSoftInputFromWindow(input.getWindowToken(), 0);
            }
            toast(context, tr("Đã gửi yêu cầu cảm xúc trực tiếp.", "Text reaction request sent."));
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Text reaction send failed", t);
            toast(context, tr("Không gửi được cảm xúc chữ trên phiên bản Zalo này.", "Text reactions are unavailable on this Zalo build."));
        }
    }

    private static Object findInstanceFieldByType(Object target, Class<?> expectedType)
    {
        if (target == null || expectedType == null)
        {
            return null;
        }
        Class<?> c = target.getClass();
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
                if (expectedType.isAssignableFrom(field.getType()) == false && field.getType() != Object.class)
                {
                    continue;
                }
                try
                {
                    field.setAccessible(true);
                    Object value = field.get(target);
                    if (value != null && expectedType.isInstance(value) == true)
                    {
                        return value;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static Object buildReactionObject(String text) throws Exception
    {
        if (reactionModelCtor != null)
        {
            return reactionModelCtor.newInstance(
                Integer.valueOf(0),
                Integer.valueOf(0),
                Integer.valueOf(0),
                Long.valueOf(System.currentTimeMillis()),
                text
            );
        }
        Method[] methods = reactionModelClass.getDeclaredMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method method = methods[i];
            if (Modifier.isStatic(method.getModifiers()) == false)
            {
                continue;
            }
            if (method.getReturnType() != reactionModelClass || method.getParameterCount() != 2)
            {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params[0] == int.class && params[1] == String.class)
            {
                method.setAccessible(true);
                return method.invoke(null, Integer.valueOf(0), text);
            }
        }
        return null;
    }

    private static void installBottomStickerButton(final Object picker, View root)
    {
        try
        {
            if (isChatPickerMode(picker) == false || resolveChatUid(picker).isEmpty() == true)
            {
                return;
            }
            Object sendLayout = findViewByIdName(root, "bottom_controls");
            if (sendLayout == null)
            {
                Object holder = readField(picker, "W1");
                sendLayout = readField(holder, "p");
            }
            Object anchor = findViewByIdName(root, "send_layout");
            if (anchor == null)
            {
                Object holder = readField(picker, "W1");
                anchor = readField(holder, "E");
            }
            if ((sendLayout instanceof FrameLayout) == false || (anchor instanceof View) == false)
            {
                return;
            }
            final FrameLayout layout = (FrameLayout) sendLayout;
            final View anchorView = (View) anchor;
            if (layout.findViewById(STICKER_BUTTON_ID) != null)
            {
                return;
            }
            Context context = layout.getContext();
            final TextView button = createStickerButton(context);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                dp(context, 48),
                dp(context, 50),
                0x50
            );
            params.rightMargin = dp(context, 64);
            button.setLayoutParams(params);
            layout.addView(button);
            View.OnLayoutChangeListener layoutListener = new View.OnLayoutChangeListener()
            {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orVal, int ob)
                {
                    positionButton(layout, anchorView, button);
                }
            };
            layout.addOnLayoutChangeListener(layoutListener);
            anchorView.addOnLayoutChangeListener(layoutListener);
            layout.post(new Runnable()
            {
                @Override
                public void run()
                {
                    positionButton(layout, anchorView, button);
                }
            });
            button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    sendPickerPhotoSticker(picker, button);
                }
            });
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Bottom sticker button failed", t);
        }
    }

    private static void installPreviewPhotoStickerButton(final Object preview, final View root)
    {
        try
        {
            if (isChatPickerMode(preview) == false || resolveChatUid(preview).isEmpty() == true)
            {
                return;
            }
            Object sendLayout = findViewByIdName(root, "landing_page_edit_bottom");
            if (sendLayout == null)
            {
                sendLayout = readField(preview, "g2");
            }
            Object anchor = findViewByIdName(root, "landing_page_layout_send");
            if (anchor == null)
            {
                anchor = readField(preview, "q2");
            }
            if ((sendLayout instanceof FrameLayout) == false || (anchor instanceof View) == false)
            {
                return;
            }
            final FrameLayout layout = (FrameLayout) sendLayout;
            final View anchorView = (View) anchor;
            if (layout.findViewById(STICKER_BUTTON_ID) != null)
            {
                return;
            }
            Context context = layout.getContext();
            final TextView button = createStickerButton(context);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                dp(context, 40),
                dp(context, 48),
                0x15
            );
            params.rightMargin = dp(context, 80);
            button.setLayoutParams(params);
            layout.addView(button);
            View.OnLayoutChangeListener layoutListener = new View.OnLayoutChangeListener()
            {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orVal, int ob)
                {
                    positionButton(layout, anchorView, button);
                }
            };
            layout.addOnLayoutChangeListener(layoutListener);
            anchorView.addOnLayoutChangeListener(layoutListener);
            layout.post(new Runnable()
            {
                @Override
                public void run()
                {
                    positionButton(layout, anchorView, button);
                }
            });
            button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    sendPreviewPhotoSticker(preview, root, button);
                }
            });
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Preview sticker button failed", t);
        }
    }

    private static void positionButton(FrameLayout layout, View anchor, TextView button)
    {
        try
        {
            if (layout.getWidth() == 0 || anchor.getWidth() == 0)
            {
                return;
            }
            ViewGroup.LayoutParams params = button.getLayoutParams();
            if ((params instanceof FrameLayout.LayoutParams) == false)
            {
                return;
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) params;
            int margin = Math.max(0, layout.getRight() - layout.getPaddingRight() - anchor.getLeft()) + dp(button.getContext(), 8);
            if (lp.rightMargin != margin)
            {
                lp.rightMargin = margin;
                button.setLayoutParams(lp);
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Sticker button position failed", t);
        }
    }

    private static TextView createStickerButton(Context context)
    {
        TextView button = new TextView(context);
        button.setId(STICKER_BUTTON_ID);
        button.setText("Sticker");
        button.setTextColor(0xFFFFFFFF);
        button.setTextSize(13f);
        button.setGravity(0x11);
        button.setContentDescription(tr("Gửi ảnh đã chọn thành sticker", "Send the selected photo as a sticker"));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF172C45);
        background.setCornerRadius(dp(context, 14));
        button.setBackground(background);
        return button;
    }

    private static void sendPreviewPhotoSticker(Object preview, View root, TextView button)
    {
        Context context = button.getContext();
        try
        {
            String chatUid = resolveChatUid(preview);
            if (isChatPickerMode(preview) == false || chatUid.isEmpty() == true)
            {
                toast(context, tr("Chỉ dùng được khi gửi trong cuộc trò chuyện.", "Only available while sending in a conversation."));
                return;
            }
            Method currentMethod = previewCurrentItemMethod;
            if (currentMethod == null)
            {
                Class<?> itemType = mediaItemClass;
                if (itemType == null)
                {
                    itemType = Class.forName(MEDIA_ITEM, false, classLoaderOf(preview));
                    mediaItemClass = itemType;
                }
                currentMethod = findNoArgMethodByReturnType(preview.getClass(), itemType);
                previewCurrentItemMethod = currentMethod;
            }
            Object item = null;
            if (currentMethod != null)
            {
                item = currentMethod.invoke(preview);
            }
            if (item == null)
            {
                toast(context, tr("Không tìm thấy ảnh đang xem.", "Current photo not found."));
                return;
            }
            if (videoItemClass == null)
            {
                videoItemClass = Class.forName(VIDEO_ITEM, false, classLoaderOf(item));
            }
            if (videoItemClass != null && videoItemClass.isInstance(item) == true)
            {
                toast(context, tr("Chỉ gửi được ảnh tĩnh thành sticker.", "Only photos can be sent as stickers."));
                return;
            }
            sendMediaItemAsSticker(chatUid, item, root, button, true);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Preview photo sticker failed", t);
            toast(context, tr("Không được địa chỉ ảnh đã chọn.", "Selected photo has no address."));
        }
    }

    private static void sendPickerPhotoSticker(Object picker, TextView button)
    {
        Context context = button.getContext();
        try
        {
            String chatUid = resolveChatUid(picker);
            if (isChatPickerMode(picker) == false || chatUid.isEmpty() == true)
            {
                toast(context, tr("Chỉ dùng được khi gửi trong cuộc trò chuyện.", "Only available while sending in a conversation."));
                return;
            }
            Object selectedList = null;
            if (pickerSelectedListMethod != null)
            {
                selectedList = pickerSelectedListMethod.invoke(picker);
            }
            else
            {
                selectedList = invokeNoArgs(picker, "g7");
            }
            if ((selectedList instanceof List) == false)
            {
                toast(context, tr("Chọn một ảnh trước khi bấm Sticker.", "Pick a photo first."));
                return;
            }
            List<?> list = (List<?>) selectedList;
            if (list.isEmpty() == true)
            {
                toast(context, tr("Chọn một ảnh trước khi bấm Sticker.", "Pick a photo first."));
                return;
            }
            if (list.size() != 1)
            {
                toast(context, tr("Chỉ gửi một ảnh mỗi lần.", "Only one photo can be sent at a time."));
                return;
            }
            Object item = list.get(0);
            if (videoItemClass == null && item != null)
            {
                videoItemClass = Class.forName(VIDEO_ITEM, false, classLoaderOf(item));
            }
            if (videoItemClass != null && videoItemClass.isInstance(item) == true)
            {
                toast(context, tr("Chỉ gửi được ảnh tĩnh thành sticker.", "Only photos can be sent as stickers."));
                return;
            }
            sendMediaItemAsSticker(chatUid, item, null, button, false);
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Picker photo sticker failed", t);
            toast(context, tr("Không được địa chỉ ảnh đã chọn.", "Selected photo has no address."));
        }
    }

    private static void sendMediaItemAsSticker(final String chatUid, Object item, final View previewRoot, final TextView button, final boolean closePreview)
    {
        final Context context = button.getContext();
        try
        {
            if (mediaItemClass == null)
            {
                mediaItemClass = Class.forName(MEDIA_ITEM, false, classLoaderOf(item));
            }
            if (mediaItemClass == null || mediaItemClass.isInstance(item) == false)
            {
                toast(context, tr("Không nhận diện được ảnh đã chọn.", "Selected photo was not recognised."));
                return;
            }
            String rawUri = null;
            if (stickerUriMethod != null)
            {
                rawUri = asString(stickerUriMethod.invoke(null, item));
            }
            if (rawUri == null || rawUri.trim().isEmpty() == true)
            {
                rawUri = findMediaUriFallback(item);
            }
            final String uri = rawUri;
            if (uri == null || uri.trim().isEmpty() == true)
            {
                toast(context, tr("Không được địa chỉ ảnh đã chọn.", "Selected photo has no address."));
                return;
            }
            button.setEnabled(false);
            Context appContext = context.getApplicationContext();
            final Context app;
            if (appContext != null)
            {
                app = appContext;
            }
            else
            {
                app = context;
            }
            new Thread(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        final String local = resolveStickerPath(app, uri);
                        button.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                sendResolvedPhotoSticker(chatUid, local, previewRoot, button, closePreview);
                            }
                        });
                    }
                    catch (Throwable t)
                    {
                        Log.e(LOG_TAG, "Photo sticker source failed", t);
                        button.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                button.setEnabled(true);
                                toast(context, tr("Không đọc được ảnh. Hãy tải/lưu ảnh vào máy rồi thử lại.", "Could not read the image. Download or save it first."));
                            }
                        });
                    }
                }
            }, "ZaloMorphePhotoSticker").start();
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Selected photo sticker failed", t);
            button.setEnabled(true);
            toast(context, tr("Không được địa chỉ ảnh đã chọn.", "Selected photo has no address."));
        }
    }

    private static View findViewByIdName(View root, String idName)
    {
        if (root == null || idName == null)
        {
            return null;
        }
        int id = root.getResources().getIdentifier(idName, "id", root.getContext().getPackageName());
        if (id == 0)
        {
            return null;
        }
        return root.findViewById(id);
    }

    private static Method findNoArgMethodByReturnType(Class<?> clazz, Class<?> returnType)
    {
        if (clazz == null || returnType == null)
        {
            return null;
        }
        Method[] methods = clazz.getDeclaredMethods();
        for (int i = 0; i < methods.length; i = i + 1)
        {
            Method method = methods[i];
            if (Modifier.isStatic(method.getModifiers()) == false && method.getParameterCount() == 0 && method.getReturnType() == returnType)
            {
                method.setAccessible(true);
                return method;
            }
        }
        return null;
    }

    private static Bundle findControllerBundle(Object controller)
    {
        if (controller == null)
        {
            return null;
        }
        Class<?> c = controller.getClass();
        while (c != null && c != Object.class)
        {
            Field[] fields = c.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true || field.getType() != Bundle.class)
                {
                    continue;
                }
                try
                {
                    field.setAccessible(true);
                    Object val = field.get(controller);
                    if ((val instanceof Bundle) == true)
                    {
                        return (Bundle) val;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static boolean isChatPickerMode(Object controller)
    {
        if (controller == null)
        {
            return false;
        }
        Bundle bundle = findControllerBundle(controller);
        if (bundle != null)
        {
            String[] keys = new String[] {
                "extra_media_picker_source",
                "media_picker_source",
                "extraMediaPickerSource",
                "saveQuickPickerSource"
            };
            for (int i = 0; i < keys.length; i = i + 1)
            {
                Object src = bundle.get(keys[i]);
                if (src != null)
                {
                    return "CHAT".equals(String.valueOf(src));
                }
            }
        }
        Field[] fields = controller.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            if (Modifier.isStatic(field.getModifiers()) == true || field.getType().isEnum() == false)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                Object val = field.get(controller);
                if (val != null && "CHAT".equals(String.valueOf(val)) == true)
                {
                    return true;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    private static String resolveChatUid(Object controller)
    {
        if (controller == null)
        {
            return "";
        }
        Bundle bundle = findControllerBundle(controller);
        if (bundle != null)
        {
            String[] keys = new String[] { "extra_chat_uid_to", "chat_uid_to", "extraThreadIdToSend" };
            for (int i = 0; i < keys.length; i = i + 1)
            {
                Object raw = bundle.get(keys[i]);
                if ((raw instanceof String) == true)
                {
                    String trimmed = ((String) raw).trim();
                    if (trimmed.isEmpty() == false)
                    {
                        return trimmed;
                    }
                }
            }
            String parcelUid = extractConversationUid(bundle.get("extra_chat_uid_to"));
            if (parcelUid.isEmpty() == false)
            {
                return parcelUid;
            }
        }
        Field[] fields = controller.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            Class<?> type = field.getType();
            if (Modifier.isStatic(field.getModifiers()) == true || type.isPrimitive() == true || type == String.class)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                Object fieldVal = field.get(controller);
                if (fieldVal == null)
                {
                    continue;
                }
                String directUid = extractConversationUid(fieldVal);
                if (directUid.isEmpty() == false)
                {
                    return directUid;
                }
                String nestedUid = resolveChatUidFromHolder(fieldVal);
                if (nestedUid.isEmpty() == false)
                {
                    return nestedUid;
                }
                Object host = readField(fieldVal, "a");
                if (host != null)
                {
                    String hostUid = resolveChatUidFromHolder(host);
                    if (hostUid.isEmpty() == false)
                    {
                        return hostUid;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return "";
    }

    private static String resolveChatUidFromHolder(Object holder)
    {
        if (holder == null)
        {
            return "";
        }
        Bundle holderBundle = findControllerBundle(holder);
        if (holderBundle != null)
        {
            String bundleUid = extractConversationUid(holderBundle.get("extra_chat_uid_to"));
            if (bundleUid.isEmpty() == false)
            {
                return bundleUid;
            }
        }
        Field[] fields = holder.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            if (Modifier.isStatic(field.getModifiers()) == true || CONVERSATION_CLASS.equals(field.getType().getName()) == false)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                String uid = extractConversationUid(field.get(holder));
                if (uid.isEmpty() == false)
                {
                    return uid;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return "";
    }

    private static String extractConversationUid(Object obj)
    {
        if (obj == null || CONVERSATION_CLASS.equals(obj.getClass().getName()) == false)
        {
            return "";
        }
        String b = asString(readField(obj, "b")).trim();
        if (b.isEmpty() == false)
        {
            return b;
        }
        Field[] fields = obj.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i = i + 1)
        {
            Field field = fields[i];
            if (Modifier.isStatic(field.getModifiers()) == true || field.getType() != String.class)
            {
                continue;
            }
            try
            {
                field.setAccessible(true);
                String val = asString(field.get(obj)).trim();
                if (val.isEmpty() == false)
                {
                    return val;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return "";
    }

    private static String findMediaUriFallback(Object item)
    {
        if (item == null)
        {
            return "";
        }
        Class<?> c = item.getClass();
        while (c != null && c != Object.class)
        {
            Field[] fields = c.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true || field.getType() != String.class)
                {
                    continue;
                }
                try
                {
                    field.setAccessible(true);
                    Object val = field.get(item);
                    if ((val instanceof String) == true)
                    {
                        String str = ((String) val).trim();
                        if (str.startsWith("content://") == true || str.startsWith("file://") == true || str.startsWith("/") == true)
                        {
                            return str;
                        }
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            c = c.getSuperclass();
        }
        return "";
    }

    private static void sendResolvedPhotoSticker(String chatUid, String localPath, View previewRoot, TextView button, boolean closePreview)
    {
        button.setEnabled(true);
        Context context = button.getContext();
        if (stickerSendMethod == null)
        {
            toast(context, tr("Không gửi được ảnh bằng luồng sticker.", "Could not send the photo as a sticker."));
            return;
        }
        try
        {
            Class<?> stickerClass = stickerSendMethod.getParameterTypes()[3];
            Object sticker = stickerClass.getDeclaredConstructor().newInstance();
            Field[] fields = stickerClass.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                if (Modifier.isStatic(field.getModifiers()) == true || field.getType().isPrimitive() == true)
                {
                    continue;
                }
                Constructor<?> infoCtor = constructorByParams(field.getType(), int.class, int.class, int.class);
                if (infoCtor != null)
                {
                    Object info = infoCtor.newInstance(Integer.valueOf(0), Integer.valueOf(68), Integer.valueOf(4));
                    field.setAccessible(true);
                    field.set(sticker, info);
                    break;
                }
            }
            stickerSendMethod.invoke(null, chatUid, localPath, "", sticker, "", Boolean.TRUE, Boolean.TRUE);
            toast(context, tr("Đang gửi ảnh bằng luồng sticker của Zalo.", "Sending via Zalo's sticker pipeline."));
            if (closePreview == true && previewRoot != null)
            {
                View closeBtn = findViewByIdName(previewRoot, "landing_page_btn_close");
                if (closeBtn != null && closeBtn.isClickable() == true)
                {
                    closeBtn.performClick();
                }
            }
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Photo sticker send failed", t);
            toast(context, tr("Không gửi được ảnh bằng luồng sticker.", "Could not send the photo as a sticker."));
        }
    }

    private static String resolveStickerPath(Context context, String value) throws Exception
    {
        if (value != null && value.startsWith("/") == true)
        {
            return value;
        }
        Uri uri = Uri.parse(value);
        String scheme = uri.getScheme();
        if (scheme != null && scheme.equalsIgnoreCase("file") == true)
        {
            return uri.getPath();
        }
        if (scheme == null || scheme.equalsIgnoreCase("content") == false)
        {
            throw new IllegalStateException("Photo must be downloaded first; scheme=" + scheme);
        }

        String type = context.getContentResolver().getType(uri);
        if (type != null && type.startsWith("image/") == false)
        {
            throw new IllegalStateException("Not an image URI");
        }
        String extension = null;
        if (type != null)
        {
            extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
        }
        if (extension == null || extension.matches("[a-zA-Z0-9]{1,8}") == false)
        {
            extension = "jpg";
        }

        File folder = new File(context.getCacheDir(), "zx-photo-stickers");
        if (folder.isDirectory() == false && folder.mkdirs() == false)
        {
            throw new IllegalStateException("Cannot create sticker cache");
        }
        long cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
        File[] oldFiles = folder.listFiles();
        if (oldFiles != null)
        {
            for (int i = 0; i < oldFiles.length; i = i + 1)
            {
                File file = oldFiles[i];
                if (file.isFile() == true && file.getName().startsWith("photo-") == true && file.lastModified() < cutoff)
                {
                    file.delete();
                }
            }
        }

        File target = File.createTempFile("photo-", "." + extension, folder);
        InputStream in = null;
        OutputStream out = null;
        try
        {
            in = context.getContentResolver().openInputStream(uri);
            if (in == null)
            {
                throw new IllegalStateException("Image provider returned no stream");
            }
            out = new FileOutputStream(target);
            byte[] buffer = new byte[32768];
            long total = 0L;
            while (true)
            {
                int read = in.read(buffer);
                if (read <= 0)
                {
                    break;
                }
                total = total + read;
                if (total > MAX_IMAGE_BYTES)
                {
                    throw new IllegalStateException("Image exceeds 50 MiB");
                }
                out.write(buffer, 0, read);
            }
            if (total == 0L)
            {
                throw new IllegalStateException("Image is empty");
            }
            return target.getAbsolutePath();
        }
        catch (Throwable t)
        {
            target.delete();
            throw t;
        }
        finally
        {
            if (out != null)
            {
                try
                {
                    out.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (in != null)
            {
                try
                {
                    in.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static View findView(View root, String className)
    {
        if (root == null)
        {
            return null;
        }
        if (className.equals(root.getClass().getName()) == true)
        {
            return root;
        }
        if ((root instanceof ViewGroup) == true)
        {
            ViewGroup group = (ViewGroup) root;
            int count = group.getChildCount();
            for (int i = 0; i < count; i = i + 1)
            {
                View found = findView(group.getChildAt(i), className);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static ClassLoader classLoaderOf(Object object)
    {
        if (object == null)
        {
            return TextReactionStickerHelper.class.getClassLoader();
        }
        return object.getClass().getClassLoader();
    }

    private static Field findField(Class<?> clazz, String name)
    {
        Class<?> current = clazz;
        while (current != null && current != Object.class)
        {
            try
            {
                return current.getDeclaredField(name);
            }
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Object readField(Object object, String name)
    {
        if (object == null)
        {
            return null;
        }
        try
        {
            Field field = findField(object.getClass(), name);
            if (field == null)
            {
                return null;
            }
            field.setAccessible(true);
            return field.get(object);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static Object invokeNoArgs(Object object, String name)
    {
        Class<?> clazz = null;
        if (object != null)
        {
            clazz = object.getClass();
        }
        Method method = noArgMethod(clazz, name);
        if (method == null)
        {
            return null;
        }
        try
        {
            return method.invoke(object);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static Method noArgMethod(Class<?> clazz, String name)
    {
        if (clazz == null || name == null)
        {
            return null;
        }
        Class<?> current = clazz;
        while (current != null && current != Object.class)
        {
            Method[] methods = current.getDeclaredMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method method = methods[i];
                if (name.equals(method.getName()) == true && method.getParameterCount() == 0)
                {
                    method.setAccessible(true);
                    return method;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Constructor<?> constructorByParams(Class<?> clazz, Class<?>... params)
    {
        Constructor<?> found = null;
        Constructor<?>[] constructors = clazz.getDeclaredConstructors();
        for (int i = 0; i < constructors.length; i = i + 1)
        {
            Constructor<?> constructor = constructors[i];
            if (constructor.getParameterCount() != params.length)
            {
                continue;
            }
            Class<?>[] actual = constructor.getParameterTypes();
            boolean match = true;
            for (int j = 0; j < params.length; j = j + 1)
            {
                if (actual[j] != params[j])
                {
                    match = false;
                    break;
                }
            }
            if (match == true)
            {
                found = constructor;
                break;
            }
        }
        if (found != null)
        {
            found.setAccessible(true);
        }
        return found;
    }

    private static String asString(Object value)
    {
        if ((value instanceof String) == true)
        {
            return (String) value;
        }
        return "";
    }

    private static int dp(Context context, int value)
    {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.getResources().getDisplayMetrics()
        ));
    }

    private static void toast(Context context, String message)
    {
        try
        {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        }
        catch (Throwable ignored)
        {
        }
    }
}
