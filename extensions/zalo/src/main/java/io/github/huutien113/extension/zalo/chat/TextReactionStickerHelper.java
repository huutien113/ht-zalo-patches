package io.github.huutien113.extension.zalo.chat;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.util.ArrayList;
import java.util.Locale;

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
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                0x50
            );
            params.bottomMargin = dp(context, 7);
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
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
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
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        button.setTypeface(null, Typeface.BOLD);
        button.setSingleLine(true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(context, 14), dp(context, 6), dp(context, 14), dp(context, 6));
        button.setMinHeight(dp(context, 36));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(tr("Gửi ảnh đã chọn thành sticker", "Send the selected photo as a sticker"));

        int radius = dp(context, 20);
        int strokeWidth = Math.max(1, dp(context, 1));

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setColor(0xFF0068FF);
        normalBg.setCornerRadius(radius);
        normalBg.setStroke(strokeWidth, 0x55FFFFFF);

        GradientDrawable pressedBg = new GradientDrawable();
        pressedBg.setColor(0xFF0050C8);
        pressedBg.setCornerRadius(radius);
        pressedBg.setStroke(strokeWidth, 0xAAFFFFFF);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] { android.R.attr.state_pressed }, pressedBg);
        states.addState(new int[] {}, normalBg);
        button.setBackground(states);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
        {
            button.setElevation(dp(context, 4));
        }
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
            final boolean isVideo = videoItemClass != null && videoItemClass.isInstance(item) == true;
            final android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
            if (isVideo == true)
            {
                new Thread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        final long durationMs = VideoToGifConverter.getVideoDurationMs(app, uri);
                        mainHandler.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                if (durationMs > 10000L)
                                {
                                    showVideoTrimDialog(context, app, chatUid, uri, durationMs, previewRoot, button, closePreview);
                                }
                                else
                                {
                                    startVideoToGifAndSend(context, app, chatUid, uri, 0L, durationMs, previewRoot, button, closePreview);
                                }
                            }
                        });
                    }
                }, "ZaloMorpheVideoDuration").start();
                return;
            }
            new Thread(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        final String local = resolveStickerPath(app, uri);
                        mainHandler.post(new Runnable()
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

    private static void startVideoToGifAndSend(
        final Context context,
        final Context app,
        final String chatUid,
        final String uri,
        final long startMs,
        final long endMs,
        final View previewRoot,
        final TextView button,
        final boolean closePreview
    )
    {
        final android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        final java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean(false);
        final VideoProgressUi[] progressUiRef = new VideoProgressUi[1];
        Runnable onCancel = new Runnable()
        {
            @Override
            public void run()
            {
                if (cancelled.compareAndSet(false, true) == true)
                {
                    dismissVideoProgressDialog(progressUiRef[0]);
                    button.setEnabled(true);
                    toast(context, tr("Đã hủy chuyển đổi GIF.", "GIF conversion cancelled."));
                }
            }
        };
        progressUiRef[0] = showVideoProgressDialog(context, onCancel);
        final VideoProgressUi progressUi = progressUiRef[0];
        new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    VideoToGifConverter.ProgressCallback callback = new VideoToGifConverter.ProgressCallback()
                    {
                        @Override
                        public void onProgress(final int current, final int total, final String message)
                        {
                            if (cancelled.get() == true)
                            {
                                return;
                            }
                            mainHandler.post(new Runnable()
                            {
                                @Override
                                public void run()
                                {
                                    if (cancelled.get() == true)
                                    {
                                        return;
                                    }
                                    updateVideoProgressDialog(progressUi, current, total, message);
                                }
                            });
                        }
                    };
                    final String local = VideoToGifConverter.convertVideoToGif(app, uri, startMs, endMs, false, callback, cancelled);
                    mainHandler.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            if (cancelled.get() == true)
                            {
                                if (local != null && local.isEmpty() == false)
                                {
                                    try
                                    {
                                        new File(local).delete();
                                    }
                                    catch (Throwable ignored)
                                    {
                                    }
                                }
                                return;
                            }
                            updateVideoProgressDialog(progressUi, 100, 100, tr("Đang gửi GIF động...", "Sending animated GIF..."));
                            sendResolvedGif(chatUid, local, previewRoot, button, closePreview);
                            dismissVideoProgressDialog(progressUi);
                        }
                    });
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "Video sticker conversion failed", t);
                    mainHandler.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            if (cancelled.get() == true)
                            {
                                return;
                            }
                            dismissVideoProgressDialog(progressUi);
                            button.setEnabled(true);
                            toast(context, tr("Không chuyển được video sang GIF.", "Could not convert video to GIF."));
                        }
                    });
                }
            }
        }, "ZaloMorpheVideoSticker").start();
    }

    private static boolean isDarkTheme(Context context)
    {
        if (context == null)
        {
            return true;
        }
        int nightMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (nightMode == Configuration.UI_MODE_NIGHT_NO)
        {
            return false;
        }
        return true;
    }

    private static String formatTrimTime(long ms)
    {
        long clamped = ms;
        if (clamped < 0L)
        {
            clamped = 0L;
        }
        long totalSec = clamped / 1000L;
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", Long.valueOf(min), Long.valueOf(sec));
    }

    private static String formatTrimSeconds(long ms)
    {
        long clamped = ms;
        if (clamped < 0L)
        {
            clamped = 0L;
        }
        double sec = (double) clamped / 1000.0;
        return String.format(Locale.US, "%.1f", Double.valueOf(sec));
    }

    private static void showVideoTrimDialog(
        final Context context,
        final Context app,
        final String chatUid,
        final String uri,
        final long durationMs,
        final View previewRoot,
        final TextView button,
        final boolean closePreview
    )
    {
        final long maxWindowMs = 10000L;
        try
        {
            final long minWindowMs = 500L;
            final long[] range = new long[] { 0L, Math.min(durationMs, maxWindowMs) };
            final boolean[] updating = new boolean[] { false };
            final boolean[] confirmed = new boolean[] { false };
            final boolean[] dismissed = new boolean[] { false };
            final boolean[] cleaned = new boolean[] { false };
            final boolean[] videoPrepared = new boolean[] { false };
            final boolean[] isSeeking = new boolean[] { false };
            final boolean[] isScrubbing = new boolean[] { false };
            final long[] lastSeekAtMs = new long[] { 0L };
            final MediaPlayer[] playerRef = new MediaPlayer[] { null };
            final Handler previewHandler = new Handler(Looper.getMainLooper());
            final List<Bitmap> thumbBitmaps = new ArrayList<Bitmap>();

            final Dialog dialog = new Dialog(context);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(false);

            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            int padH = dp(context, 16);
            int padV = dp(context, 14);
            container.setPadding(padH, padV, padH, padV);

            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(0xFF0E0F12);
            cardBg.setCornerRadius(dp(context, 18));
            cardBg.setStroke(Math.max(1, dp(context, 1)), 0x22FFFFFF);
            container.setBackground(cardBg);

            LinearLayout headerRow = new LinearLayout(context);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            headerParams.bottomMargin = dp(context, 8);

            TextView title = new TextView(context);
            title.setText(tr("Cắt video GIF", "Trim video GIF"));
            title.setTextColor(Color.WHITE);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            title.setTypeface(null, Typeface.BOLD);
            headerRow.addView(title, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ));

            final TextView totalLabel = new TextView(context);
            totalLabel.setText(tr("Tổng: ", "Total: ") + formatTrimTime(durationMs));
            totalLabel.setTextColor(0xFF98A2B3);
            totalLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            headerRow.addView(totalLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            container.addView(headerRow, headerParams);

            final TextView rangeLabel = new TextView(context);
            rangeLabel.setTextColor(0xFF4DA3FF);
            rangeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            rangeLabel.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams rangeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rangeParams.bottomMargin = dp(context, 8);
            container.addView(rangeLabel, rangeParams);

            FrameLayout filmstripFrame = new FrameLayout(context);
            GradientDrawable filmstripBg = new GradientDrawable();
            filmstripBg.setColor(0xFF1A1D24);
            filmstripBg.setCornerRadius(dp(context, 8));
            filmstripBg.setStroke(dp(context, 2), 0xFF0068FF);
            filmstripFrame.setBackground(filmstripBg);
            int stripPad = dp(context, 2);
            filmstripFrame.setPadding(stripPad, stripPad, stripPad, stripPad);
            LinearLayout.LayoutParams filmstripFrameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 52)
            );
            filmstripFrameParams.bottomMargin = dp(context, 8);

            final LinearLayout filmstripRow = new LinearLayout(context);
            filmstripRow.setOrientation(LinearLayout.HORIZONTAL);
            filmstripRow.setGravity(Gravity.CENTER);
            filmstripFrame.addView(filmstripRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));

            final TextView stripLoading = new TextView(context);
            stripLoading.setText(tr("Đang tải khung hình...", "Loading filmstrip..."));
            stripLoading.setTextColor(0xFF8C94A3);
            stripLoading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            stripLoading.setGravity(Gravity.CENTER);
            filmstripFrame.addView(stripLoading, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));
            container.addView(filmstripFrame, filmstripFrameParams);

            LinearLayout seekLabelsRow = new LinearLayout(context);
            seekLabelsRow.setOrientation(LinearLayout.HORIZONTAL);
            final TextView startLabel = new TextView(context);
            startLabel.setTextColor(0xFFD5DBE6);
            startLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            seekLabelsRow.addView(startLabel, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ));

            final TextView endLabel = new TextView(context);
            endLabel.setTextColor(0xFFD5DBE6);
            endLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            endLabel.setGravity(Gravity.END);
            seekLabelsRow.addView(endLabel, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ));
            container.addView(seekLabelsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            int safeMax = (int) Math.min(durationMs, (long) Integer.MAX_VALUE);

            final SeekBar startBar = new SeekBar(context);
            startBar.setMax(safeMax);
            startBar.setProgress((int) range[0]);
            LinearLayout.LayoutParams startBarParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            startBarParams.topMargin = dp(context, 2);
            container.addView(startBar, startBarParams);

            final SeekBar endBar = new SeekBar(context);
            endBar.setMax(safeMax);
            endBar.setProgress((int) range[1]);
            LinearLayout.LayoutParams endBarParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            endBarParams.topMargin = dp(context, 2);
            endBarParams.bottomMargin = dp(context, 10);
            container.addView(endBar, endBarParams);

            FrameLayout videoContainer = new FrameLayout(context);
            GradientDrawable videoBg = new GradientDrawable();
            videoBg.setColor(0xFF000000);
            videoBg.setCornerRadius(dp(context, 12));
            videoContainer.setBackground(videoBg);
            LinearLayout.LayoutParams videoContainerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            );
            videoContainerParams.bottomMargin = dp(context, 12);

            final VideoView videoView = new VideoView(context);
            FrameLayout.LayoutParams videoParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            );
            videoContainer.addView(videoView, videoParams);
            container.addView(videoContainer, videoContainerParams);

            final Runnable seekToStart = new Runnable()
            {
                @Override
                public void run()
                {
                    if (dismissed[0] == true || videoPrepared[0] == false)
                    {
                        return;
                    }
                    int targetMs = (int) range[0];
                    isSeeking[0] = true;
                    lastSeekAtMs[0] = android.os.SystemClock.uptimeMillis();
                    try
                    {
                        MediaPlayer mp = playerRef[0];
                        if (mp != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        {
                            mp.seekTo((long) targetMs, MediaPlayer.SEEK_CLOSEST);
                        }
                        else
                        {
                            videoView.seekTo(targetMs);
                        }
                    }
                    catch (Throwable ignored)
                    {
                        isSeeking[0] = false;
                    }
                }
            };

            final Runnable loopTick = new Runnable()
            {
                @Override
                public void run()
                {
                    if (dismissed[0] == true)
                    {
                        return;
                    }
                    try
                    {
                        if (videoPrepared[0] == true && isScrubbing[0] == false && videoView.isPlaying() == true)
                        {
                            long now = android.os.SystemClock.uptimeMillis();
                            if (isSeeking[0] == true && now - lastSeekAtMs[0] > 1500L)
                            {
                                isSeeking[0] = false;
                            }
                            if (isSeeking[0] == false)
                            {
                                int pos = videoView.getCurrentPosition();
                                if (pos >= (int) range[1])
                                {
                                    seekToStart.run();
                                }
                            }
                        }
                    }
                    catch (Throwable ignored)
                    {
                    }
                    previewHandler.postDelayed(this, 100L);
                }
            };

            final Runnable cleanup = new Runnable()
            {
                @Override
                public void run()
                {
                    if (cleaned[0] == true)
                    {
                        return;
                    }
                    cleaned[0] = true;
                    dismissed[0] = true;
                    previewHandler.removeCallbacks(loopTick);
                    try
                    {
                        videoView.stopPlayback();
                    }
                    catch (Throwable ignored)
                    {
                    }
                    try
                    {
                        filmstripRow.removeAllViews();
                    }
                    catch (Throwable ignored)
                    {
                    }
                    for (int i = 0; i < thumbBitmaps.size(); i = i + 1)
                    {
                        Bitmap bmp = thumbBitmaps.get(i);
                        if (bmp != null && bmp.isRecycled() == false)
                        {
                            bmp.recycle();
                        }
                    }
                    thumbBitmaps.clear();
                }
            };

            final Runnable updateLabels = new Runnable()
            {
                @Override
                public void run()
                {
                    long lenMs = range[1] - range[0];
                    rangeLabel.setText(
                        formatTrimTime(range[0]) + "  →  " + formatTrimTime(range[1]) +
                        " (" + formatTrimSeconds(lenMs) + "s / 10.0s)"
                    );
                    startLabel.setText(tr("Bắt đầu: ", "Start: ") + formatTrimTime(range[0]));
                    endLabel.setText(tr("Kết thúc: ", "End: ") + formatTrimTime(range[1]));
                }
            };
            updateLabels.run();

            String previewSource = VideoToGifConverter.unwrapZaloMediaUri(uri);
            videoView.setVideoURI(Uri.parse(previewSource));
            videoView.setOnPreparedListener(new MediaPlayer.OnPreparedListener()
            {
                @Override
                public void onPrepared(MediaPlayer mp)
                {
                    if (dismissed[0] == true)
                    {
                        return;
                    }
                    playerRef[0] = mp;
                    videoPrepared[0] = true;
                    try
                    {
                        mp.setVolume(0f, 0f);
                        mp.setLooping(false);
                        mp.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener()
                        {
                            @Override
                            public void onSeekComplete(MediaPlayer mediaPlayer)
                            {
                                isSeeking[0] = false;
                            }
                        });
                        if (range[0] > 0L)
                        {
                            seekToStart.run();
                        }
                        videoView.start();
                        previewHandler.removeCallbacks(loopTick);
                        previewHandler.postDelayed(loopTick, 100L);
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            });
            videoView.setOnCompletionListener(new MediaPlayer.OnCompletionListener()
            {
                @Override
                public void onCompletion(MediaPlayer mp)
                {
                    if (dismissed[0] == true || isScrubbing[0] == true)
                    {
                        return;
                    }
                    try
                    {
                        seekToStart.run();
                        videoView.start();
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            });
            videoView.setOnErrorListener(new MediaPlayer.OnErrorListener()
            {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra)
                {
                    Log.w(LOG_TAG, "Trim dialog preview error what=" + what + " extra=" + extra);
                    return true;
                }
            });

            final int thumbHeightPx = dp(context, 48);
            new Thread(new Runnable()
            {
                @Override
                public void run()
                {
                    final List<Bitmap> thumbs = VideoToGifConverter.extractPreviewThumbnails(app, uri, 10, thumbHeightPx);
                    previewHandler.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            if (dismissed[0] == true)
                            {
                                for (int i = 0; i < thumbs.size(); i = i + 1)
                                {
                                    Bitmap bmp = thumbs.get(i);
                                    if (bmp != null && bmp.isRecycled() == false)
                                    {
                                        bmp.recycle();
                                    }
                                }
                                return;
                            }
                            if (thumbs.isEmpty() == true)
                            {
                                stripLoading.setText(tr("Không có ảnh xem trước", "No preview frames"));
                                return;
                            }
                            stripLoading.setVisibility(View.GONE);
                            filmstripRow.removeAllViews();
                            for (int i = 0; i < thumbs.size(); i = i + 1)
                            {
                                Bitmap bmp = thumbs.get(i);
                                if (bmp == null)
                                {
                                    continue;
                                }
                                thumbBitmaps.add(bmp);
                                ImageView iv = new ImageView(context);
                                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                                iv.setImageBitmap(bmp);
                                LinearLayout.LayoutParams ivParams = new LinearLayout.LayoutParams(
                                    0,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    1f
                                );
                                filmstripRow.addView(iv, ivParams);
                            }
                        }
                    });
                }
            }, "ZaloMorpheTrimThumbs").start();

            startBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
            {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
                {
                    if (updating[0] == true)
                    {
                        return;
                    }
                    updating[0] = true;
                    long newStart = (long) progress;
                    long maxStart = durationMs - minWindowMs;
                    if (maxStart < 0L)
                    {
                        maxStart = 0L;
                    }
                    if (newStart > maxStart)
                    {
                        newStart = maxStart;
                    }
                    range[0] = newStart;
                    if (range[1] - range[0] > maxWindowMs)
                    {
                        range[1] = range[0] + maxWindowMs;
                        if (range[1] > durationMs)
                        {
                            range[1] = durationMs;
                        }
                        endBar.setProgress((int) range[1]);
                    }
                    else if (range[1] - range[0] < minWindowMs)
                    {
                        range[1] = range[0] + minWindowMs;
                        if (range[1] > durationMs)
                        {
                            range[1] = durationMs;
                        }
                        endBar.setProgress((int) range[1]);
                    }
                    if (seekBar.getProgress() != (int) range[0])
                    {
                        seekBar.setProgress((int) range[0]);
                    }
                    updateLabels.run();
                    if (fromUser == true && videoPrepared[0] == true && isSeeking[0] == false)
                    {
                        isSeeking[0] = true;
                        lastSeekAtMs[0] = android.os.SystemClock.uptimeMillis();
                        try
                        {
                            videoView.seekTo((int) range[0]);
                        }
                        catch (Throwable ignored)
                        {
                            isSeeking[0] = false;
                        }
                    }
                    updating[0] = false;
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar)
                {
                    isScrubbing[0] = true;
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar)
                {
                    isScrubbing[0] = false;
                    seekToStart.run();
                    try
                    {
                        if (videoPrepared[0] == true && videoView.isPlaying() == false)
                        {
                            videoView.start();
                        }
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            });

            endBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
            {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
                {
                    if (updating[0] == true)
                    {
                        return;
                    }
                    updating[0] = true;
                    long newEnd = (long) progress;
                    long minEnd = minWindowMs;
                    if (minEnd > durationMs)
                    {
                        minEnd = durationMs;
                    }
                    if (newEnd < minEnd)
                    {
                        newEnd = minEnd;
                    }
                    range[1] = newEnd;
                    if (range[1] - range[0] > maxWindowMs)
                    {
                        range[0] = range[1] - maxWindowMs;
                        if (range[0] < 0L)
                        {
                            range[0] = 0L;
                        }
                        startBar.setProgress((int) range[0]);
                    }
                    else if (range[1] - range[0] < minWindowMs)
                    {
                        range[0] = range[1] - minWindowMs;
                        if (range[0] < 0L)
                        {
                            range[0] = 0L;
                        }
                        startBar.setProgress((int) range[0]);
                    }
                    if (seekBar.getProgress() != (int) range[1])
                    {
                        seekBar.setProgress((int) range[1]);
                    }
                    updateLabels.run();
                    if (fromUser == true && videoPrepared[0] == true && isSeeking[0] == false)
                    {
                        isSeeking[0] = true;
                        lastSeekAtMs[0] = android.os.SystemClock.uptimeMillis();
                        try
                        {
                            videoView.seekTo((int) range[1]);
                        }
                        catch (Throwable ignored)
                        {
                            isSeeking[0] = false;
                        }
                    }
                    updating[0] = false;
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar)
                {
                    isScrubbing[0] = true;
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar)
                {
                    isScrubbing[0] = false;
                    seekToStart.run();
                    try
                    {
                        if (videoPrepared[0] == true && videoView.isPlaying() == false)
                        {
                            videoView.start();
                        }
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            });

            LinearLayout buttonRow = new LinearLayout(context);
            buttonRow.setOrientation(LinearLayout.HORIZONTAL);
            buttonRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView cancelBtn = new TextView(context);
            cancelBtn.setText(tr("Hủy", "Cancel"));
            cancelBtn.setTextColor(0xFFD5DBE6);
            cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            cancelBtn.setGravity(Gravity.CENTER);
            cancelBtn.setPadding(dp(context, 18), dp(context, 10), dp(context, 18), dp(context, 10));
            GradientDrawable cancelBg = new GradientDrawable();
            cancelBg.setColor(0xFF23262F);
            cancelBg.setCornerRadius(dp(context, 20));
            cancelBtn.setBackground(cancelBg);
            buttonRow.addView(cancelBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            View spacer = new View(context);
            buttonRow.addView(spacer, new LinearLayout.LayoutParams(
                0,
                1,
                1f
            ));

            TextView trimBtn = new TextView(context);
            trimBtn.setText("✓");
            trimBtn.setTextColor(Color.WHITE);
            trimBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
            trimBtn.setTypeface(null, Typeface.BOLD);
            trimBtn.setGravity(Gravity.CENTER);
            trimBtn.setContentDescription(tr("Cắt & gửi GIF", "Trim & send GIF"));
            GradientDrawable trimBg = new GradientDrawable();
            trimBg.setShape(GradientDrawable.OVAL);
            trimBg.setColor(0xFF0068FF);
            trimBg.setStroke(Math.max(1, dp(context, 1)), 0x66FFFFFF);
            trimBtn.setBackground(trimBg);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
            {
                trimBtn.setElevation(dp(context, 4));
            }
            int confirmSize = dp(context, 48);
            buttonRow.addView(trimBtn, new LinearLayout.LayoutParams(
                confirmSize,
                confirmSize
            ));

            container.addView(buttonRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            cancelBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    cleanup.run();
                    dialog.dismiss();
                    button.setEnabled(true);
                }
            });

            trimBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    confirmed[0] = true;
                    cleanup.run();
                    dialog.dismiss();
                    startVideoToGifAndSend(context, app, chatUid, uri, range[0], range[1], previewRoot, button, closePreview);
                }
            });

            dialog.setOnCancelListener(new DialogInterface.OnCancelListener()
            {
                @Override
                public void onCancel(DialogInterface d)
                {
                    cleanup.run();
                    if (confirmed[0] == false)
                    {
                        button.setEnabled(true);
                    }
                }
            });

            dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(DialogInterface d)
                {
                    cleanup.run();
                    if (confirmed[0] == false)
                    {
                        button.setEnabled(true);
                    }
                }
            });

            dialog.setContentView(container);
            Window window = dialog.getWindow();
            if (window != null)
            {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
                int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
                int dialogWidth = Math.round((float) screenWidth * 0.94f);
                int dialogHeight = Math.round((float) screenHeight * 0.82f);
                window.setLayout(dialogWidth, dialogHeight);
            }
            dialog.show();
        }
        catch (Throwable t)
        {
            Log.e(LOG_TAG, "Video trim dialog failed", t);
            startVideoToGifAndSend(context, app, chatUid, uri, 0L, Math.min(durationMs, maxWindowMs), previewRoot, button, closePreview);
        }
    }

    private static final class VideoProgressUi
    {
        final Dialog dialog;
        final ProgressBar spinner;
        final TextView percentText;
        final TextView statusText;

        VideoProgressUi(Dialog dialog, ProgressBar spinner, TextView percentText, TextView statusText)
        {
            this.dialog = dialog;
            this.spinner = spinner;
            this.percentText = percentText;
            this.statusText = statusText;
        }
    }

    private static VideoProgressUi showVideoProgressDialog(Context context, final Runnable onCancel)
    {
        try
        {
            final Dialog dialog = new Dialog(context);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCancelable(false);
            dialog.setCanceledOnTouchOutside(false);

            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setGravity(Gravity.CENTER_HORIZONTAL);
            int padH = dp(context, 24);
            int padV = dp(context, 20);
            container.setPadding(padH, padV, padH, padV);

            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(0xFF1F242D);
            cardBg.setCornerRadius(dp(context, 16));
            container.setBackground(cardBg);

            ProgressBar spinner = new ProgressBar(context);
            spinner.setIndeterminate(true);
            LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                dp(context, 48),
                dp(context, 48)
            );
            spinnerParams.bottomMargin = dp(context, 12);
            container.addView(spinner, spinnerParams);

            TextView percentText = new TextView(context);
            percentText.setText("0%");
            percentText.setTextColor(Color.WHITE);
            percentText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            percentText.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams percentParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            percentParams.bottomMargin = dp(context, 6);
            container.addView(percentText, percentParams);

            TextView statusText = new TextView(context);
            statusText.setText(tr("Đang xử lý Video sang GIF...", "Converting video to GIF..."));
            statusText.setTextColor(0xFFD5DBE6);
            statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            statusText.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            statusParams.bottomMargin = dp(context, 14);
            container.addView(statusText, statusParams);

            if (onCancel != null)
            {
                TextView cancelBtn = new TextView(context);
                cancelBtn.setText(tr("Hủy", "Cancel"));
                cancelBtn.setTextColor(0xFFFFFFFF);
                cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                cancelBtn.setGravity(Gravity.CENTER);
                cancelBtn.setPadding(dp(context, 24), dp(context, 8), dp(context, 24), dp(context, 8));
                GradientDrawable cancelBg = new GradientDrawable();
                cancelBg.setColor(0xFF343B48);
                cancelBg.setCornerRadius(dp(context, 18));
                cancelBtn.setBackground(cancelBg);
                cancelBtn.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        onCancel.run();
                    }
                });
                container.addView(cancelBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ));
            }

            dialog.setContentView(container);
            Window window = dialog.getWindow();
            if (window != null)
            {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
            dialog.show();
            return new VideoProgressUi(dialog, spinner, percentText, statusText);
        }
        catch (Throwable t)
        {
            Log.w("HTZaloVideoSticker", "Progress dialog show failed", t);
            return null;
        }
    }

    private static void updateVideoProgressDialog(VideoProgressUi ui, int current, int total, String message)
    {
        if (ui == null)
        {
            return;
        }
        try
        {
            int safeTotal = total;
            if (safeTotal <= 0)
            {
                safeTotal = 100;
            }
            int percent = (current * 100) / safeTotal;
            if (percent < 0)
            {
                percent = 0;
            }
            if (percent > 100)
            {
                percent = 100;
            }
            ui.percentText.setText(String.valueOf(percent) + "%");
            if (message != null && message.isEmpty() == false)
            {
                ui.statusText.setText(message);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void dismissVideoProgressDialog(VideoProgressUi ui)
    {
        if (ui == null || ui.dialog == null)
        {
            return;
        }
        try
        {
            if (ui.dialog.isShowing() == true)
            {
                ui.dialog.dismiss();
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void sendResolvedGif(String chatUid, String local, View previewRoot, TextView button, boolean closePreview)
    {
        Context context = button.getContext();
        button.setEnabled(true);
        if (local == null || local.isEmpty() == true)
        {
            toast(context, tr("Không chuyển được video sang GIF (vượt giới hạn dung lượng).", "Could not convert video to GIF (size limit)."));
            return;
        }
        try
        {
            String cachedPath = local;
            String contentId = String.valueOf(System.currentTimeMillis());
            try
            {
                Class<?> e520Cls = Class.forName("e520");
                Method cacheMethod = e520Cls.getMethod("a", String.class, boolean.class);
                Object i40Obj = cacheMethod.invoke(null, local, Boolean.FALSE);
                if (i40Obj != null)
                {
                    Field aField = i40Obj.getClass().getField("a");
                    Object pVal = aField.get(i40Obj);
                    if ((pVal instanceof String) == true && ((String) pVal).isEmpty() == false)
                    {
                        cachedPath = (String) pVal;
                    }
                    Field bField = i40Obj.getClass().getField("b");
                    Object idVal = bField.get(i40Obj);
                    if ((idVal instanceof String) == true && ((String) idVal).isEmpty() == false)
                    {
                        contentId = (String) idVal;
                    }
                }
            }
            catch (Throwable cacheErr)
            {
                Log.w(LOG_TAG, "e520.a cache skipped", cacheErr);
            }

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(cachedPath, bounds);
            int width = bounds.outWidth;
            int height = bounds.outHeight;
            if (width <= 0)
            {
                width = 240;
            }
            if (height <= 0)
            {
                height = 240;
            }

            Class<?> cg4Cls = Class.forName("cg4");
            java.lang.reflect.Constructor<?> cg4Ctor = cg4Cls.getDeclaredConstructor(
                int.class, String.class, String.class, String.class, String.class, String.class, String.class
            );
            cg4Ctor.setAccessible(true);
            Object cg4Obj = cg4Ctor.newInstance(Integer.valueOf(0), null, "", "", "", "", "");

            cg4Cls.getField("k").setInt(cg4Obj, width);
            cg4Cls.getField("l").setInt(cg4Obj, height);
            cg4Cls.getField("o").setInt(cg4Obj, 1);
            cg4Cls.getField("r").setInt(cg4Obj, 1);
            cg4Cls.getField("n").set(cg4Obj, contentId);

            Method serializeMethod = cg4Cls.getMethod("j");
            serializeMethod.invoke(cg4Obj);

            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();

            Class<?> lmnCls = Class.forName("lmn");
            java.lang.reflect.Constructor<?> lmnCtor = null;
            java.lang.reflect.Constructor<?>[] ctors = lmnCls.getDeclaredConstructors();
            for (int i = 0; i < ctors.length; i = i + 1)
            {
                Class<?>[] p = ctors[i].getParameterTypes();
                if (p.length == 5 && p[0] == String.class && p[1] == String.class && p[2] == int.class)
                {
                    lmnCtor = ctors[i];
                    break;
                }
            }
            if (lmnCtor == null)
            {
                toast(context, tr("Không tìm thấy constructor lmn.", "lmn constructor not found."));
                return;
            }
            lmnCtor.setAccessible(true);
            Object lmnObj = lmnCtor.newInstance(chatUid, cachedPath, Integer.valueOf(23), cg4Obj, p7oObj);

            Class<?> h8oCls = Class.forName("h8o");
            Method sendMethod = null;
            Method[] methods = h8oCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("T".equals(m.getName()) == true)
                {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 4 && p[1] == String.class && p[3] == int.class)
                    {
                        sendMethod = m;
                        break;
                    }
                }
            }
            if (sendMethod == null)
            {
                toast(context, tr("Không tìm thấy hàm gửi h8o.T.", "h8o.T not found."));
                return;
            }
            sendMethod.setAccessible(true);
            sendMethod.invoke(null, lmnObj, "", null, Integer.valueOf(-1));
            Log.i("HTZaloVideoSticker", "Dispatched CHAT_ANIMATED_STICKER msgType=23 contentId=" + contentId + " w=" + width + " h=" + height);
            toast(context, tr("Đã gửi GIF động!", "Sent animated GIF!"));
        }
        catch (Throwable t)
        {
            Log.e("HTZaloVideoSticker", "CHAT_ANIMATED_STICKER send failed", t);
            toast(context, tr("Gửi GIF động thất bại.", "Failed to send animated GIF."));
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
