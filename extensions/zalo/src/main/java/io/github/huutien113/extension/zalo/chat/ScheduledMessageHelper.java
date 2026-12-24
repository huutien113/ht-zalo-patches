package io.github.huutien113.extension.zalo.chat;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.MimeTypeMap;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.ActivityResultBridge;
import io.github.huutien113.extension.zalo.settings.SettingsBridge;

public final class ScheduledMessageHelper
{
    private static final String LOG_TAG = "HTZaloScheduled";
    private static final String FOLDER_NAME = "HTZaloPatches";
    private static final String FILE_NAME = "scheduled_messages.json";
    private static final String KEY_ID = "id";
    private static final String KEY_CHAT_UID = "chatUid";
    private static final String KEY_CHAT_NAME = "chatName";
    private static final String KEY_TEXT = "text";
    private static final String KEY_IMAGE_PATH = "imagePath";
    private static final String KEY_ATTACHMENTS = "attachments";
    private static final String KEY_ATT_PATH = "path";
    private static final String KEY_ATT_KIND = "kind";
    private static final String KEY_ATT_NAME = "name";
    private static final String KEY_ATT_CLOUD_KEY = "cloudKey";
    private static final String MY_DOCUMENTS_UID = "204278670";
    private static final String KEY_PREF_AUTO_DELETE_CLOUD = "scheduled_auto_delete_my_docs";
    private static final ThreadLocal<String> sPendingPreUploadKey = new ThreadLocal<String>();
    private static final java.util.Map<String, Object> sPreUploadedByKey =
        java.util.Collections.synchronizedMap(new java.util.HashMap<String, Object>());
    private static final String KIND_IMAGE = "image";
    private static final String KIND_VIDEO = "video";
    private static final String KIND_FILE = "file";
    private static final String KEY_SCHEDULED_AT = "scheduledAtMs";
    private static final String KEY_STATUS = "status";
    private static final String KEY_ERROR = "error";
    private static final int REQUEST_CODE_PICK_SCHEDULE_IMAGE = 6789;
    private static final int REQUEST_CODE_PICK_SCHEDULE_FILE = 6790;
    private static volatile boolean sPickerRegistered = false;
    private static final List<JSONObject> sPickedAttachments = new ArrayList<JSONObject>();
    private static volatile WeakReference<LinearLayout> sAttachmentListContainer = null;
    private static volatile WeakReference<TextView> sAttachmentEmptyLabel = null;
    private static volatile WeakReference<Context> sAttachmentDialogCtx = null;
    private static volatile ThemePalette sAttachmentPalette = null;

    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_SENT = "sent";
    private static final String STATUS_FAILED = "failed";

    private static final String META_SEND_METHOD = "schedSendMethod";
    private static final String META_SEND_CLASS = "schedSendClass";
    private static final long MIN_POLL_MS = 15000L;

    private static final int COLOR_PENDING = 0xFFE67E22;
    private static final int COLOR_SENT = 0xFF27AE60;
    private static final int COLOR_FAILED = 0xFFD32F2F;

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static WeakReference<Object> sLastChatView = null;
    private static WeakReference<Object> sLastSender = null;
    private static Object sLastSenderRef = null;
    private static final java.util.Map<String, Object> sSendersByUid =
        java.util.Collections.synchronizedMap(new java.util.HashMap<String, Object>());
    private static boolean sSenderEverCaptured = false;
    private static volatile String sLastChatName = "";
    private static String sLastChatUid = "";
    private static Context sAppContext = null;
    private static boolean sPollScheduled = false;
    private static volatile boolean sAlarmReceiverRegistered = false;
    private static final String ACTION_SCHEDULED_MESSAGE = "io.github.huutien113.zalo.SCHEDULED_MESSAGE";

    private static final Runnable POLL_RUNNABLE = new Runnable()
    {
        @Override
        public void run()
        {
            sPollScheduled = false;
            Context ctx = sAppContext;
            if (ctx != null)
            {
                checkAndDispatchDue(ctx);
                scheduleNextPoll(ctx);
            }
        }
    };

    private ScheduledMessageHelper()
    {
    }

    private static String pick(String en, String vi)
    {
        if (ZaloStrings.isEnglish(null) == true)
        {
            return en;
        }
        return vi;
    }

    public static void onChatViewResume(final Object chatView)
    {
        if (chatView == null)
        {
            return;
        }
        sLastChatView = new WeakReference<Object>(chatView);
        Context ctx = resolveContext(chatView);
        if (ctx != null)
        {
            sAppContext = ctx.getApplicationContext();
            ensureAlarmReceiverRegistered(sAppContext);
            Object chatViewSender = findSenderInChatView(chatView);
            if (chatViewSender != null)
            {
                onSenderActive(chatViewSender);
            }
            String uid = resolveChatUid(chatView);
            if (uid != null && uid.length() > 0)
            {
                sLastChatUid = uid;
            }
            checkAndDispatchDue(sAppContext);
            scheduleNextPoll(sAppContext);
        }
    }

    public static void scheduleMessage(Context context, String chatUid, String text, long scheduledAtMs)
    {
        scheduleMessageWithAttachments(context, chatUid, text, new JSONArray(), scheduledAtMs);
    }

    public static void scheduleMessageWithImage(Context context, String chatUid, String text, String imagePath, long scheduledAtMs)
    {
        JSONArray attachments = new JSONArray();
        if (imagePath != null)
        {
            String safeImage = imagePath.trim();
            if (safeImage.length() > 0)
            {
                try
                {
                    JSONObject obj = new JSONObject();
                    obj.put(KEY_ATT_PATH, safeImage);
                    obj.put(KEY_ATT_KIND, KIND_IMAGE);
                    obj.put(KEY_ATT_NAME, new File(safeImage).getName());
                    attachments.put(obj);
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        scheduleMessageWithAttachments(context, chatUid, text, attachments, scheduledAtMs);
    }

    public static void scheduleMessageWithAttachments(Context context, String chatUid, String text, JSONArray attachments, long scheduledAtMs)
    {
        if (context == null)
        {
            return;
        }
        String safeText = "";
        if (text != null)
        {
            safeText = text.trim();
        }
        JSONArray safeAttachments = attachments;
        if (safeAttachments == null)
        {
            safeAttachments = new JSONArray();
        }
        if (safeText.length() == 0 && safeAttachments.length() == 0)
        {
            return;
        }
        Context appCtx = context.getApplicationContext();
        sAppContext = appCtx;

        String targetUid = chatUid;
        if (targetUid == null)
        {
            targetUid = "";
        }
        targetUid = targetUid.trim();

        JSONArray arr = loadQueue(appCtx);
        try
        {
            JSONObject item = new JSONObject();
            long id = System.currentTimeMillis();
            boolean hasPreUploadMedia = false;
            for (int i = 0; i < safeAttachments.length(); i = i + 1)
            {
                JSONObject att = safeAttachments.optJSONObject(i);
                if (att == null)
                {
                    continue;
                }
                String cloudKey = "sched_" + id + "_" + i;
                att.put(KEY_ATT_CLOUD_KEY, cloudKey);
                hasPreUploadMedia = true;
            }
            item.put(KEY_ID, id);
            item.put(KEY_CHAT_UID, targetUid);
            item.put(KEY_CHAT_NAME, sLastChatName);
            item.put(KEY_TEXT, safeText);
            item.put(KEY_ATTACHMENTS, safeAttachments);
            item.put(KEY_SCHEDULED_AT, scheduledAtMs);
            item.put(KEY_STATUS, STATUS_PENDING);
            arr.put(item);
            saveQueue(appCtx, arr);
            if (hasPreUploadMedia == true)
            {
                Toast.makeText(
                    appCtx,
                    pick(
                        "Uploading attachments temporarily to My Documents for scheduled send...",
                        "Đang gửi tạm tệp/ảnh/video vào Cloud của tôi (My Documents) để chờ tự gửi..."
                    ),
                    Toast.LENGTH_LONG
                ).show();
                preUploadAttachmentsToCloud(safeAttachments);
            }
            registerAlarmFallback(appCtx, id, scheduledAtMs);
            scheduleNextPoll(appCtx);
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void openManageDialog(final Context context)
    {
        if (context == null)
        {
            return;
        }
        final Context dialogCtx = resolveDialogContext(context);
        final Context appCtx = dialogCtx.getApplicationContext();
        sAppContext = appCtx;
        checkAndDispatchDue(appCtx);

        final ThemePalette palette = new ThemePalette(dialogCtx);
        final Dialog dialog = new Dialog(dialogCtx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout root = new LinearLayout(dialogCtx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(rounded(dialogCtx, palette.background, 24, withAlpha(palette.primary, 0.08f)));
        root.setClipToOutline(true);

        final ManageDialogState state = new ManageDialogState();
        state.dialogCtx = dialogCtx;
        state.appCtx = appCtx;
        state.palette = palette;
        state.countBadge = new TextView(dialogCtx);
        state.listContainer = new LinearLayout(dialogCtx);
        state.listContainer.setOrientation(LinearLayout.VERTICAL);

        final Runnable[] refreshHolder = new Runnable[1];
        refreshHolder[0] = new Runnable()
        {
            @Override
            public void run()
            {
                populateManageList(state, refreshHolder[0]);
            }
        };

        LinearLayout header = new LinearLayout(dialogCtx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(dialogCtx, 20), dp(dialogCtx, 18), dp(dialogCtx, 12), dp(dialogCtx, 14));

        LinearLayout titles = new LinearLayout(dialogCtx);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        LinearLayout titleLine = new LinearLayout(dialogCtx);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(dialogCtx);
        title.setText(pick("Scheduled messages", "Tin nhắn hẹn giờ"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.0f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(palette.primary);
        titleLine.addView(title);

        state.countBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        state.countBadge.setTypeface(Typeface.DEFAULT_BOLD);
        state.countBadge.setTextColor(Color.WHITE);
        state.countBadge.setGravity(Gravity.CENTER);
        state.countBadge.setPadding(dp(dialogCtx, 8), dp(dialogCtx, 2), dp(dialogCtx, 8), dp(dialogCtx, 2));
        state.countBadge.setBackground(rounded(dialogCtx, palette.accent, 20, 0));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeParams.setMarginStart(dp(dialogCtx, 8));
        titleLine.addView(state.countBadge, badgeParams);

        titles.addView(titleLine);

        TextView subtitle = new TextView(dialogCtx);
        subtitle.setText(pick("Tap a card to delete.", "Chạm vào thẻ để xóa."));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        subtitle.setTextColor(palette.secondary);
        subtitle.setPadding(0, dp(dialogCtx, 2), 0, 0);
        titles.addView(subtitle);
        state.subtitleView = subtitle;

        header.addView(titles);

        TextView addBtn = new TextView(dialogCtx);
        addBtn.setText(pick("+ Add", "+ Thêm"));
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        addBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addBtn.setTextColor(palette.accent);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setPadding(dp(dialogCtx, 12), dp(dialogCtx, 6), dp(dialogCtx, 12), dp(dialogCtx, 6));
        addBtn.setBackground(rounded(dialogCtx, withAlpha(palette.accent, 0.14f), 20, 0));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        addParams.setMarginEnd(dp(dialogCtx, 4));
        addBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                openAddDialog(dialogCtx, refreshHolder[0]);
            }
        });
        header.addView(addBtn, addParams);

        TextView close = new TextView(dialogCtx);
        close.setText("✕");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.0f);
        close.setTextColor(palette.secondary);
        close.setGravity(Gravity.CENTER);
        close.setBackground(borderlessBackground(dialogCtx));
        close.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dialog.dismiss();
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(dialogCtx, 36), dp(dialogCtx, 36)));

        root.addView(header);
        root.addView(buildDivider(dialogCtx, palette.divider));

        LinearLayout actionBar = buildManageActionBar(state, refreshHolder);
        state.actionBar = actionBar;
        root.addView(actionBar);

        View actionBarDivider = buildDivider(dialogCtx, palette.divider);
        state.actionBarDivider = actionBarDivider;
        root.addView(actionBarDivider);

        ScrollView scroll = new ScrollView(dialogCtx);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(dialogCtx, 12), dp(dialogCtx, 10), dp(dialogCtx, 12), dp(dialogCtx, 10));
        scroll.addView(state.listContainer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));

        root.addView(buildDivider(dialogCtx, palette.divider));

        LinearLayout footer = new LinearLayout(dialogCtx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(dialogCtx, 20), dp(dialogCtx, 8), dp(dialogCtx, 12), dp(dialogCtx, 12));

        TextView note = new TextView(dialogCtx);
        note.setText(pick("Stored locally in Zalo", "Lưu cục bộ trong Zalo"));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        note.setTextColor(palette.secondary);
        note.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        footer.addView(note);

        TextView done = new TextView(dialogCtx);
        done.setText(pick("Close", "Đóng"));
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setTextColor(palette.accent);
        done.setPadding(dp(dialogCtx, 12), dp(dialogCtx, 8), dp(dialogCtx, 12), dp(dialogCtx, 8));
        done.setBackground(borderlessBackground(dialogCtx));
        done.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dialog.dismiss();
            }
        });
        footer.addView(done);
        root.addView(footer);

        dialog.setContentView(root);
        dialog.show();
        applyDialogWindowStyle(dialog, dialogCtx, 0.92f, 0.72f);

        refreshHolder[0].run();
    }

    private static LinearLayout buildManageActionBar(final ManageDialogState state, final Runnable[] refreshHolder)
    {
        final Context dialogCtx = state.dialogCtx;
        final ThemePalette palette = state.palette;

        LinearLayout actionBar = new LinearLayout(dialogCtx);
        actionBar.setOrientation(LinearLayout.HORIZONTAL);
        actionBar.setGravity(Gravity.CENTER_VERTICAL);
        actionBar.setPadding(dp(dialogCtx, 12), dp(dialogCtx, 8), dp(dialogCtx, 12), dp(dialogCtx, 8));

        LinearLayout normalControls = new LinearLayout(dialogCtx);
        normalControls.setOrientation(LinearLayout.HORIZONTAL);
        normalControls.setGravity(Gravity.CENTER_VERTICAL);
        state.normalControls = normalControls;

        TextView selectBtn = createToolbarButton(dialogCtx, pick("Select", "Chọn nhiều"), palette.accent, withAlpha(palette.accent, 0.12f));
        selectBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                state.selectionMode = true;
                state.selectedIds.clear();
                refreshHolder[0].run();
            }
        });
        normalControls.addView(selectBtn);

        TextView deleteAllBtn = createToolbarButton(dialogCtx, pick("Delete all", "Xóa tất cả"), COLOR_FAILED, withAlpha(COLOR_FAILED, 0.12f));
        deleteAllBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirmDeleteAllScheduled(state, refreshHolder[0]);
            }
        });
        normalControls.addView(deleteAllBtn);

        actionBar.addView(normalControls);

        HorizontalScrollView selectionScroll = new HorizontalScrollView(dialogCtx);
        selectionScroll.setHorizontalScrollBarEnabled(false);
        selectionScroll.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        state.selectionControls = selectionScroll;

        LinearLayout selectionRow = new LinearLayout(dialogCtx);
        selectionRow.setOrientation(LinearLayout.HORIZONTAL);
        selectionRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView selectAllBtn = createToolbarButton(dialogCtx, pick("Select all", "Chọn tất cả"), palette.accent, withAlpha(palette.accent, 0.12f));
        selectAllBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                toggleSelectAllScheduled(state);
            }
        });
        state.selectAllBtn = selectAllBtn;
        selectionRow.addView(selectAllBtn);

        TextView deleteSelectedBtn = createToolbarButton(dialogCtx, "", COLOR_FAILED, withAlpha(COLOR_FAILED, 0.12f));
        deleteSelectedBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirmDeleteSelectedScheduled(state, refreshHolder[0]);
            }
        });
        state.deleteSelectedBtn = deleteSelectedBtn;
        selectionRow.addView(deleteSelectedBtn);

        TextView cancelBtn = createToolbarButton(dialogCtx, pick("Cancel", "Hủy"), palette.secondary, palette.card);
        cancelBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                state.selectionMode = false;
                state.selectedIds.clear();
                refreshHolder[0].run();
            }
        });
        selectionRow.addView(cancelBtn);

        selectionScroll.addView(selectionRow);
        actionBar.addView(selectionScroll);
        return actionBar;
    }

    private static TextView createToolbarButton(Context context, String text, int textColor, int bgColor)
    {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(textColor);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(context, 12), dp(context, 7), dp(context, 12), dp(context, 7));
        btn.setBackground(rounded(context, bgColor, 12, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(context, 8));
        btn.setLayoutParams(lp);
        return btn;
    }

    private static void updateManageActionBar(ManageDialogState state)
    {
        if (state.actionBar == null || state.normalControls == null || state.selectionControls == null)
        {
            return;
        }
        if (state.selectionMode == false)
        {
            state.normalControls.setVisibility(View.VISIBLE);
            state.selectionControls.setVisibility(View.GONE);
            if (state.subtitleView != null)
            {
                state.subtitleView.setText(pick("Tap a card to delete.", "Chạm vào thẻ để xóa."));
            }
            return;
        }
        state.normalControls.setVisibility(View.GONE);
        state.selectionControls.setVisibility(View.VISIBLE);
        if (state.subtitleView != null)
        {
            state.subtitleView.setText(pick("Tap cards to select.", "Chạm vào thẻ để chọn."));
        }
        int count = state.selectedIds.size();
        boolean allSelected = false;
        if (state.currentIds.isEmpty() == false && count >= state.currentIds.size())
        {
            allSelected = true;
        }
        if (allSelected == true)
        {
            state.selectAllBtn.setText(pick("Deselect all", "Bỏ chọn tất cả"));
        }
        else
        {
            state.selectAllBtn.setText(pick("Select all", "Chọn tất cả"));
        }
        state.deleteSelectedBtn.setText(pick("Delete selected (" + count + ")", "Xóa đã chọn (" + count + ")"));
    }

    private static void toggleSelectAllScheduled(ManageDialogState state)
    {
        if (state.currentIds.isEmpty() == true)
        {
            return;
        }
        if (state.selectedIds.size() < state.currentIds.size())
        {
            state.selectedIds.clear();
            state.selectedIds.addAll(state.currentIds);
        }
        else
        {
            state.selectedIds.clear();
        }
        for (int i = 0; i < state.cardHolders.size(); i = i + 1)
        {
            ManageCardHolder holder = state.cardHolders.get(i);
            boolean checked = state.selectedIds.contains(Long.valueOf(holder.id));
            if (holder.checkBox != null)
            {
                holder.checkBox.setChecked(checked);
            }
            applyManageCardSelectionStyle(state, holder);
        }
        updateManageActionBar(state);
    }

    private static void toggleScheduledItemSelection(ManageDialogState state, ManageCardHolder holder)
    {
        if (state.selectionMode == false || holder == null)
        {
            return;
        }
        Long idObj = Long.valueOf(holder.id);
        if (state.selectedIds.contains(idObj) == true)
        {
            state.selectedIds.remove(idObj);
        }
        else
        {
            state.selectedIds.add(idObj);
        }
        if (holder.checkBox != null)
        {
            holder.checkBox.setChecked(state.selectedIds.contains(idObj));
        }
        applyManageCardSelectionStyle(state, holder);
        updateManageActionBar(state);
    }

    private static void applyManageCardSelectionStyle(ManageDialogState state, ManageCardHolder holder)
    {
        if (holder == null || holder.card == null)
        {
            return;
        }
        if (state.selectionMode == true && state.selectedIds.contains(Long.valueOf(holder.id)) == true)
        {
            holder.card.setBackground(rounded(state.dialogCtx, withAlpha(state.palette.accent, 0.14f), 16, state.palette.accent));
        }
        else
        {
            holder.card.setBackground(rounded(state.dialogCtx, state.palette.card, 16, 0));
        }
    }

    private static void confirmDeleteSelectedScheduled(final ManageDialogState state, final Runnable refreshCallback)
    {
        final int count = state.selectedIds.size();
        if (count == 0)
        {
            Toast.makeText(
                state.dialogCtx,
                pick("No messages selected", "Chưa chọn tin nhắn nào"),
                Toast.LENGTH_SHORT
            ).show();
            return;
        }
        final Set<Long> idsToDelete = new LinkedHashSet<Long>(state.selectedIds);
        AlertDialog.Builder confirm = new AlertDialog.Builder(state.dialogCtx);
        confirm.setTitle(pick("Delete selected messages?", "Xóa các tin nhắn đã chọn?"));
        confirm.setMessage(pick("Delete " + count + " scheduled message(s)?", "Xóa " + count + " tin nhắn hẹn giờ đã chọn?"));
        confirm.setNegativeButton(pick("Cancel", "Hủy"), null);
        confirm.setPositiveButton(pick("Delete", "Xóa"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                deleteByIds(state.appCtx, idsToDelete);
                state.selectionMode = false;
                state.selectedIds.clear();
                Toast.makeText(
                    state.dialogCtx,
                    pick("Deleted " + count + " scheduled message(s)", "Đã xóa " + count + " tin nhắn hẹn giờ"),
                    Toast.LENGTH_SHORT
                ).show();
                if (refreshCallback != null)
                {
                    refreshCallback.run();
                }
            }
        });
        confirm.show();
    }

    private static void confirmDeleteAllScheduled(final ManageDialogState state, final Runnable refreshCallback)
    {
        final int count = state.currentIds.size();
        if (count == 0)
        {
            return;
        }
        AlertDialog.Builder confirm = new AlertDialog.Builder(state.dialogCtx);
        confirm.setTitle(pick("Delete all scheduled messages?", "Xóa tất cả tin nhắn hẹn giờ?"));
        confirm.setMessage(pick("All " + count + " scheduled message(s) will be removed.", "Toàn bộ " + count + " tin nhắn hẹn giờ sẽ bị xóa."));
        confirm.setNegativeButton(pick("Cancel", "Hủy"), null);
        confirm.setPositiveButton(pick("Delete all", "Xóa tất cả"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                deleteAll(state.appCtx);
                state.selectionMode = false;
                state.selectedIds.clear();
                Toast.makeText(
                    state.dialogCtx,
                    pick("Deleted all scheduled messages", "Đã xóa tất cả tin nhắn hẹn giờ"),
                    Toast.LENGTH_SHORT
                ).show();
                if (refreshCallback != null)
                {
                    refreshCallback.run();
                }
            }
        });
        confirm.show();
    }

    private static void populateManageList(
        final ManageDialogState state,
        final Runnable refreshCallback
    )
    {
        Context dialogCtx = state.dialogCtx;
        ThemePalette palette = state.palette;
        state.listContainer.removeAllViews();
        state.cardHolders.clear();
        state.currentIds.clear();

        JSONArray arr = loadQueue(state.appCtx);
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
        int validCount = 0;

        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            long id = obj.optLong(KEY_ID, 0L);
            state.currentIds.add(Long.valueOf(id));
            validCount = validCount + 1;
        }

        state.countBadge.setText(String.valueOf(validCount));

        if (validCount == 0)
        {
            state.selectionMode = false;
            state.selectedIds.clear();
            if (state.actionBar != null)
            {
                state.actionBar.setVisibility(View.GONE);
            }
            if (state.actionBarDivider != null)
            {
                state.actionBarDivider.setVisibility(View.GONE);
            }
            if (state.subtitleView != null)
            {
                state.subtitleView.setText(pick("Tap a card to delete.", "Chạm vào thẻ để xóa."));
            }

            LinearLayout empty = new LinearLayout(dialogCtx);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(dialogCtx, 24), dp(dialogCtx, 36), dp(dialogCtx, 24), dp(dialogCtx, 36));
            empty.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

            TextView emptyTitle = new TextView(dialogCtx);
            emptyTitle.setText(pick("No scheduled messages", "Chưa có tin nhắn hẹn giờ"));
            emptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
            emptyTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            emptyTitle.setTextColor(palette.primary);
            emptyTitle.setGravity(Gravity.CENTER);
            empty.addView(emptyTitle);

            TextView emptyHint = new TextView(dialogCtx);
            emptyHint.setText(pick("Tap + Add to schedule one.", "Nhấn + Thêm để tạo lịch gửi mới."));
            emptyHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
            emptyHint.setTextColor(palette.secondary);
            emptyHint.setGravity(Gravity.CENTER);
            emptyHint.setPadding(0, dp(dialogCtx, 6), 0, 0);
            empty.addView(emptyHint);

            state.listContainer.addView(empty);
            return;
        }

        if (state.actionBar != null)
        {
            state.actionBar.setVisibility(View.VISIBLE);
        }
        if (state.actionBarDivider != null)
        {
            state.actionBarDivider.setVisibility(View.VISIBLE);
        }

        List<Long> stillPresent = new ArrayList<Long>();
        Object[] selectedArr = state.selectedIds.toArray();
        for (int i = 0; i < selectedArr.length; i = i + 1)
        {
            Long selectedId = (Long) selectedArr[i];
            if (state.currentIds.contains(selectedId) == true)
            {
                stillPresent.add(selectedId);
            }
        }
        state.selectedIds.clear();
        state.selectedIds.addAll(stillPresent);
        updateManageActionBar(state);

        List<JSONObject> sortedItems = new ArrayList<JSONObject>();
        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            sortedItems.add(obj);
        }
        java.util.Collections.sort(sortedItems, new java.util.Comparator<JSONObject>()
        {
            @Override
            public int compare(JSONObject a, JSONObject b)
            {
                String statusA = a.optString(KEY_STATUS, STATUS_PENDING);
                String statusB = b.optString(KEY_STATUS, STATUS_PENDING);
                boolean pendingA = STATUS_PENDING.equals(statusA);
                boolean pendingB = STATUS_PENDING.equals(statusB);
                if (pendingA == true && pendingB == false)
                {
                    return -1;
                }
                if (pendingA == false && pendingB == true)
                {
                    return 1;
                }
                long timeA = a.optLong(KEY_SCHEDULED_AT, 0L);
                long timeB = b.optLong(KEY_SCHEDULED_AT, 0L);
                if (pendingA == true)
                {
                    if (timeA < timeB)
                    {
                        return -1;
                    }
                    if (timeA > timeB)
                    {
                        return 1;
                    }
                    return 0;
                }
                if (timeA > timeB)
                {
                    return -1;
                }
                if (timeA < timeB)
                {
                    return 1;
                }
                return 0;
            }
        });
        for (int i = 0; i < sortedItems.size(); i = i + 1)
        {
            View card = buildScheduledItemCard(state, sortedItems.get(i), fmt, refreshCallback);
            state.listContainer.addView(card);
        }
    }

    private static View buildScheduledItemCard(
        final ManageDialogState state,
        JSONObject obj,
        SimpleDateFormat fmt,
        final Runnable refreshCallback
    )
    {
        final Context dialogCtx = state.dialogCtx;
        final Context appCtx = state.appCtx;
        ThemePalette palette = state.palette;

        final long id = obj.optLong(KEY_ID, 0L);
        String uid = obj.optString(KEY_CHAT_UID, "");
        String name = obj.optString(KEY_CHAT_NAME, "");
        String text = obj.optString(KEY_TEXT, "");
        long atMs = obj.optLong(KEY_SCHEDULED_AT, 0L);
        String status = obj.optString(KEY_STATUS, STATUS_PENDING);
        String err = obj.optString(KEY_ERROR, "");
        JSONArray attachments = readAttachmentsFromItem(obj);

        String displayTarget = buildRecipientLabel(uid, name);
        if (uid.length() == 0 && name.length() == 0)
        {
            displayTarget = pick("current chat", "chat hiện tại");
        }
        String timeStr = fmt.format(new Date(atMs));
        String attachmentSummary = formatAttachmentSummary(attachments);

        final ManageCardHolder holder = new ManageCardHolder();
        holder.id = id;

        LinearLayout card = new LinearLayout(dialogCtx);
        holder.card = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(dialogCtx, 14), dp(dialogCtx, 12), dp(dialogCtx, 14), dp(dialogCtx, 12));
        applyManageCardSelectionStyle(state, holder);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dp(dialogCtx, 8));
        card.setLayoutParams(cardParams);

        LinearLayout topRow = new LinearLayout(dialogCtx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        CheckBox checkBox = new CheckBox(dialogCtx);
        holder.checkBox = checkBox;
        checkBox.setButtonTintList(ColorStateList.valueOf(palette.accent));
        checkBox.setClickable(false);
        checkBox.setFocusable(false);
        LinearLayout.LayoutParams cbParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbParams.setMarginEnd(dp(dialogCtx, 6));
        checkBox.setLayoutParams(cbParams);
        if (state.selectionMode == true)
        {
            checkBox.setVisibility(View.VISIBLE);
            checkBox.setChecked(state.selectedIds.contains(Long.valueOf(id)));
        }
        else
        {
            checkBox.setVisibility(View.GONE);
        }
        topRow.addView(checkBox);

        TextView recipientView = new TextView(dialogCtx);
        recipientView.setText(displayTarget);
        recipientView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        recipientView.setTypeface(Typeface.DEFAULT_BOLD);
        recipientView.setTextColor(palette.primary);
        recipientView.setMaxLines(1);
        recipientView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams recParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        recParams.setMarginEnd(dp(dialogCtx, 8));
        topRow.addView(recipientView, recParams);

        int statusColor = COLOR_PENDING;
        String statusLabel = pick("Pending", "Chờ gửi");
        if (STATUS_SENT.equals(status) == true)
        {
            statusColor = COLOR_SENT;
            statusLabel = pick("Sent", "Đã gửi");
        }
        else if (STATUS_FAILED.equals(status) == true)
        {
            statusColor = COLOR_FAILED;
            statusLabel = pick("Failed", "Lỗi");
        }

        TextView statusPill = new TextView(dialogCtx);
        statusPill.setText(statusLabel);
        statusPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        statusPill.setTypeface(Typeface.DEFAULT_BOLD);
        statusPill.setTextColor(statusColor);
        statusPill.setPadding(dp(dialogCtx, 8), dp(dialogCtx, 3), dp(dialogCtx, 8), dp(dialogCtx, 3));
        statusPill.setBackground(rounded(dialogCtx, withAlpha(statusColor, 0.16f), 12, 0));
        topRow.addView(statusPill);

        card.addView(topRow);

        LinearLayout metaRow = new LinearLayout(dialogCtx);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.setMargins(0, dp(dialogCtx, 5), 0, 0);

        TextView timeView = new TextView(dialogCtx);
        timeView.setText(timeStr);
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        timeView.setTextColor(palette.secondary);
        metaRow.addView(timeView);

        if (attachmentSummary.length() > 0)
        {
            TextView attBadge = new TextView(dialogCtx);
            attBadge.setText(attachmentSummary);
            attBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
            attBadge.setTypeface(Typeface.DEFAULT_BOLD);
            attBadge.setTextColor(palette.accent);
            attBadge.setPadding(dp(dialogCtx, 7), dp(dialogCtx, 2), dp(dialogCtx, 7), dp(dialogCtx, 2));
            attBadge.setBackground(rounded(dialogCtx, withAlpha(palette.accent, 0.12f), 10, 0));
            LinearLayout.LayoutParams attParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            attParams.setMarginStart(dp(dialogCtx, 8));
            metaRow.addView(attBadge, attParams);
        }

        card.addView(metaRow, metaParams);

        if (text != null && text.length() > 0)
        {
            TextView bodyView = new TextView(dialogCtx);
            bodyView.setText(text);
            bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.0f);
            bodyView.setTextColor(palette.primary);
            bodyView.setMaxLines(2);
            bodyView.setEllipsize(TextUtils.TruncateAt.END);
            bodyView.setPadding(0, dp(dialogCtx, 6), 0, 0);
            card.addView(bodyView);
        }

        if (STATUS_FAILED.equals(status) == true && err != null && err.length() > 0)
        {
            TextView errView = new TextView(dialogCtx);
            errView.setText(err);
            errView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
            errView.setTextColor(COLOR_FAILED);
            errView.setMaxLines(2);
            errView.setEllipsize(TextUtils.TruncateAt.END);
            errView.setPadding(0, dp(dialogCtx, 4), 0, 0);
            card.addView(errView);
        }

        final String deleteLabel = displayTarget;
        if (state.selectionMode == true)
        {
            card.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    toggleScheduledItemSelection(state, holder);
                }
            });
        }
        else
        {
            card.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    AlertDialog.Builder confirm = new AlertDialog.Builder(dialogCtx);
                    confirm.setTitle(pick("Delete scheduled message?", "Xóa tin nhắn hẹn giờ?"));
                    confirm.setMessage(deleteLabel);
                    confirm.setNegativeButton(pick("Cancel", "Hủy"), null);
                    confirm.setPositiveButton(pick("Delete", "Xóa"), new DialogInterface.OnClickListener()
                    {
                        @Override
                        public void onClick(DialogInterface d, int which)
                        {
                            deleteById(appCtx, id);
                            Toast.makeText(
                                dialogCtx,
                                pick("Deleted scheduled message", "Đã xóa tin nhắn hẹn giờ"),
                                Toast.LENGTH_SHORT
                            ).show();
                            if (refreshCallback != null)
                            {
                                refreshCallback.run();
                            }
                        }
                    });
                    confirm.show();
                }
            });
        }

        state.cardHolders.add(holder);
        return card;
    }

    private static void openAddDialog(final Context context, final Runnable onSaved)
    {
        openScheduleComposerDialog(context, sLastChatUid, "", true, onSaved);
    }

    private static synchronized void checkAndDispatchDue(Context context)
    {
        if (context == null)
        {
            return;
        }
        JSONArray arr = loadQueue(context);
        if (arr.length() == 0)
        {
            return;
        }
        long now = System.currentTimeMillis();
        boolean changed = false;

        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            String status = obj.optString(KEY_STATUS, STATUS_PENDING);
            if (STATUS_PENDING.equals(status) == false)
            {
                continue;
            }
            long atMs = obj.optLong(KEY_SCHEDULED_AT, 0L);
            if (atMs > now)
            {
                continue;
            }
            String uid = obj.optString(KEY_CHAT_UID, "");
            String text = obj.optString(KEY_TEXT, "");
            JSONArray attachments = readAttachmentsFromItem(obj);
            long wakeTimeoutMs = 30000L;
            if (attachments != null && attachments.length() > 0)
            {
                wakeTimeoutMs = 180000L;
            }
            acquireTimedWakeLock(context, wakeTimeoutMs);
            String errorReason = tryDispatch(uid, text, attachments);
            try
            {
                if (errorReason == null)
                {
                    obj.put(KEY_STATUS, STATUS_SENT);
                    obj.put(KEY_ERROR, "");
                }
                else
                {
                    obj.put(KEY_STATUS, STATUS_FAILED);
                    obj.put(KEY_ERROR, errorReason);
                    Log.e(LOG_TAG, "Dispatch failed: " + errorReason);
                }
                changed = true;
            }
            catch (Throwable ignored)
            {
            }
        }

        if (changed == true)
        {
            saveQueue(context, arr);
        }
    }

    private static void scheduleNextPoll(Context context)
    {
        if (sPollScheduled == true)
        {
            return;
        }
        JSONArray arr = loadQueue(context);
        long now = System.currentTimeMillis();
        long nextDelay = -1L;

        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            String status = obj.optString(KEY_STATUS, STATUS_PENDING);
            if (STATUS_PENDING.equals(status) == false)
            {
                continue;
            }
            long atMs = obj.optLong(KEY_SCHEDULED_AT, 0L);
            long diff = atMs - now;
            if (diff < 1000L)
            {
                diff = 1000L;
            }
            if (nextDelay < 0L || diff < nextDelay)
            {
                nextDelay = diff;
            }
        }

        if (nextDelay < 0L)
        {
            return;
        }
        if (nextDelay > MIN_POLL_MS)
        {
            nextDelay = MIN_POLL_MS;
        }
        sPollScheduled = true;
        MAIN_HANDLER.postDelayed(POLL_RUNNABLE, nextDelay);
    }

    public static void onSenderActive(Object sender)
    {
        if (sender == null)
        {
            return;
        }
        sLastSender = new WeakReference<Object>(sender);
        sLastSenderRef = sender;
        sSenderEverCaptured = true;
        refreshSenderMeta(sender);
        Log.i(LOG_TAG, "sender captured uid=" + sLastChatUid + " name=" + sLastChatName);
    }

    private static void refreshSenderMeta(Object sender)
    {
        if (sender == null)
        {
            return;
        }
        String uid = extractSenderChatUid(sender);
        if (uid != null && uid.length() > 0)
        {
            sLastChatUid = uid;
            sSendersByUid.put(uid, sender);
        }
        String name = extractSenderChatName(sender);
        if (name != null && name.length() > 0)
        {
            sLastChatName = name;
        }
    }

    private static Field findField(Class<?> cls, String name)
    {
        Class<?> current = cls;
        while (current != null)
        {
            try
            {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            }
            catch (Throwable ignored)
            {
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Object findSenderInChatView(Object chatView)
    {
        if (chatView == null)
        {
            return null;
        }
        String sendClassName = SettingsBridge.getMeta(META_SEND_CLASS);
        if (sendClassName == null || sendClassName.length() == 0)
        {
            return null;
        }
        Class<?> current = chatView.getClass();
        while (current != null)
        {
            Field[] fields = current.getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field field = fields[i];
                try
                {
                    field.setAccessible(true);
                    Object val = field.get(chatView);
                    if (val != null && sendClassName.equals(val.getClass().getName()) == true)
                    {
                        Object conv = extractSenderConversation(val);
                        if (conv != null)
                        {
                            return val;
                        }
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Object extractSenderConversation(Object sender)
    {
        if (sender == null)
        {
            return null;
        }
        try
        {
            Field f1 = findField(sender.getClass(), "i");
            if (f1 == null)
            {
                return null;
            }
            Object dy3Obj = f1.get(sender);
            if (dy3Obj == null)
            {
                return null;
            }
            Field f2 = findField(dy3Obj.getClass(), "i");
            if (f2 == null)
            {
                return null;
            }
            return f2.get(dy3Obj);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static String extractSenderChatUid(Object sender)
    {
        Object conv = extractSenderConversation(sender);
        if (conv == null)
        {
            return null;
        }
        try
        {
            Field uidField = findField(conv.getClass(), "b");
            if (uidField == null)
            {
                return null;
            }
            Object val = uidField.get(conv);
            if ((val instanceof String) == true)
            {
                return (String) val;
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static String extractSenderChatName(Object sender)
    {
        Object conv = extractSenderConversation(sender);
        if (conv == null)
        {
            return null;
        }
        try
        {
            Field profileField = findField(conv.getClass(), "a");
            if (profileField == null)
            {
                return null;
            }
            Object profile = profileField.get(conv);
            if (profile != null)
            {
                String[] names = new String[] { "displayName", "zaloName", "e", "d", "c" };
                for (int i = 0; i < names.length; i = i + 1)
                {
                    try
                    {
                        Field f = findField(profile.getClass(), names[i]);
                        if (f == null)
                        {
                            continue;
                        }
                        Object v = f.get(profile);
                        if ((v instanceof String) == true)
                        {
                            String s = ((String) v).trim();
                            if (s.length() > 0)
                            {
                                return s;
                            }
                        }
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    public static boolean onSendButtonLongClick(Object inputBar, View view)
    {
        if (inputBar == null || view == null)
        {
            return false;
        }
        try
        {
            Field sendBtnField = findField(inputBar.getClass(), "q");
            if (sendBtnField == null)
            {
                return false;
            }
            Object sendBtn = sendBtnField.get(inputBar);
            if (sendBtn != view)
            {
                return false;
            }
            String currentText = "";
            try
            {
                Field textField = findField(inputBar.getClass(), "i");
                if (textField != null)
                {
                    Object editObj = textField.get(inputBar);
                    if ((editObj instanceof TextView) == true)
                    {
                        CharSequence cs = ((TextView) editObj).getText();
                        if (cs != null)
                        {
                            currentText = cs.toString().trim();
                        }
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
            Context ctx = view.getContext();
            if (ctx == null)
            {
                return false;
            }
            Object activeSender = getActiveSender();
            if (activeSender != null)
            {
                refreshSenderMeta(activeSender);
            }
            openQuickScheduleDialog(ctx, sLastChatUid, currentText);
            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static Object getActiveSender()
    {
        if (sLastSender != null)
        {
            Object weakVal = sLastSender.get();
            if (weakVal != null)
            {
                return weakVal;
            }
        }
        if (sLastSenderRef != null)
        {
            sLastSender = new WeakReference<Object>(sLastSenderRef);
            return sLastSenderRef;
        }
        return null;
    }

    private static String buildRecipientLabel(String uid, String name)
    {
        String safeUid = "";
        if (uid != null)
        {
            safeUid = uid.trim();
        }
        String safeName = "";
        if (name != null)
        {
            safeName = name.trim();
        }
        if (safeName.length() > 0)
        {
            if (safeUid.length() > 0)
            {
                return safeName + " (" + safeUid + ")";
            }
            return safeName;
        }
        if (safeUid.length() > 0)
        {
            return safeUid;
        }
        return pick("unknown", "chưa rõ");
    }

    private static void openQuickScheduleDialog(final Context context, final String prefilledUid, String prefilledText)
    {
        openScheduleComposerDialog(context, prefilledUid, prefilledText, false, null);
    }

    private static void openScheduleComposerDialog(
        final Context context,
        final String prefilledUid,
        String prefilledText,
        final boolean showUidInput,
        final Runnable onSaved
    )
    {
        if (context == null)
        {
            return;
        }
        final Context dialogCtx = resolveDialogContext(context);
        Object activeSender = getActiveSender();
        if (activeSender != null)
        {
            refreshSenderMeta(activeSender);
        }
        String targetUid = prefilledUid;
        if (targetUid == null || targetUid.trim().length() == 0)
        {
            targetUid = sLastChatUid;
        }
        final String finalTargetUid = targetUid;
        String recipientLabel = buildRecipientLabel(finalTargetUid, sLastChatName);

        final ThemePalette palette = new ThemePalette(dialogCtx);
        final Dialog dialog = new Dialog(dialogCtx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout root = new LinearLayout(dialogCtx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(rounded(dialogCtx, palette.background, 24, withAlpha(palette.primary, 0.08f)));
        root.setClipToOutline(true);

        LinearLayout header = new LinearLayout(dialogCtx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(dialogCtx, 20), dp(dialogCtx, 18), dp(dialogCtx, 12), dp(dialogCtx, 14));

        LinearLayout titles = new LinearLayout(dialogCtx);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView title = new TextView(dialogCtx);
        title.setText(pick("Schedule message", "Hẹn giờ gửi tin"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.0f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(palette.primary);
        titles.addView(title);

        if (showUidInput == false)
        {
            TextView subtitle = new TextView(dialogCtx);
            subtitle.setText(recipientLabel);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            subtitle.setTextColor(palette.secondary);
            subtitle.setPadding(0, dp(dialogCtx, 2), 0, 0);
            subtitle.setMaxLines(1);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            titles.addView(subtitle);
        }

        header.addView(titles);

        TextView close = new TextView(dialogCtx);
        close.setText("✕");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.0f);
        close.setTextColor(palette.secondary);
        close.setGravity(Gravity.CENTER);
        close.setBackground(borderlessBackground(dialogCtx));
        close.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dialog.dismiss();
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(dialogCtx, 36), dp(dialogCtx, 36)));

        root.addView(header);
        root.addView(buildDivider(dialogCtx, palette.divider));

        ScrollView scroll = new ScrollView(dialogCtx);
        scroll.setFillViewport(false);
        LinearLayout form = new LinearLayout(dialogCtx);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(dialogCtx, 18), dp(dialogCtx, 14), dp(dialogCtx, 18), dp(dialogCtx, 14));

        final EditText uidInput = new EditText(dialogCtx);
        if (showUidInput == true)
        {
            TextView uidLabel = new TextView(dialogCtx);
            uidLabel.setText(pick("Chat UID (blank = last active chat)", "Chat UID (để trống = chat gần nhất)"));
            uidLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
            uidLabel.setTypeface(Typeface.DEFAULT_BOLD);
            uidLabel.setTextColor(palette.secondary);
            form.addView(uidLabel);

            uidInput.setText(finalTargetUid);
            uidInput.setTextColor(palette.primary);
            uidInput.setHintTextColor(withAlpha(palette.secondary, 0.7f));
            uidInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            uidInput.setSingleLine(true);
            uidInput.setPadding(dp(dialogCtx, 12), dp(dialogCtx, 10), dp(dialogCtx, 12), dp(dialogCtx, 10));
            uidInput.setBackground(rounded(dialogCtx, palette.card, 12, withAlpha(palette.primary, 0.08f)));
            LinearLayout.LayoutParams uidParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            uidParams.setMargins(0, dp(dialogCtx, 6), 0, dp(dialogCtx, 12));
            form.addView(uidInput, uidParams);
        }

        TextView textLabel = new TextView(dialogCtx);
        textLabel.setText(pick("Message text", "Nội dung tin nhắn"));
        textLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        textLabel.setTypeface(Typeface.DEFAULT_BOLD);
        textLabel.setTextColor(palette.secondary);
        form.addView(textLabel);

        final EditText textInput = new EditText(dialogCtx);
        textInput.setText(prefilledText);
        textInput.setHint(pick("Enter message or attach media...", "Nhập nội dung hoặc đính kèm ảnh/tệp..."));
        textInput.setTextColor(palette.primary);
        textInput.setHintTextColor(withAlpha(palette.secondary, 0.7f));
        textInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        textInput.setMinLines(3);
        textInput.setGravity(Gravity.TOP | Gravity.START);
        textInput.setPadding(dp(dialogCtx, 12), dp(dialogCtx, 10), dp(dialogCtx, 12), dp(dialogCtx, 10));
        textInput.setBackground(rounded(dialogCtx, palette.card, 12, withAlpha(palette.primary, 0.08f)));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        textParams.setMargins(0, dp(dialogCtx, 6), 0, dp(dialogCtx, 12));
        form.addView(textInput, textParams);

        Calendar defaultCal = Calendar.getInstance();
        defaultCal.add(Calendar.MINUTE, 5);
        final int[] chosenMinutes = new int[] {
            defaultCal.get(Calendar.HOUR_OF_DAY) * 60 + defaultCal.get(Calendar.MINUTE)
        };

        final TextView timeButton = new TextView(dialogCtx);
        timeButton.setText(pick("Send time: ", "Giờ gửi: ") + ZaloConfig.formatMinutesHHmm(chosenMinutes[0]));
        timeButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        timeButton.setTypeface(Typeface.DEFAULT_BOLD);
        timeButton.setTextColor(palette.accent);
        timeButton.setGravity(Gravity.CENTER_VERTICAL);
        timeButton.setPadding(dp(dialogCtx, 14), dp(dialogCtx, 12), dp(dialogCtx, 14), dp(dialogCtx, 12));
        timeButton.setBackground(rounded(dialogCtx, withAlpha(palette.accent, 0.12f), 14, 0));
        timeButton.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                SettingsBridge.showNightOwlTimePicker(
                    dialogCtx,
                    pick("Select send time", "Chọn giờ gửi"),
                    chosenMinutes[0],
                    new SettingsBridge.IntCallback()
                    {
                        @Override
                        public void onSelected(int totalMinutes)
                        {
                            chosenMinutes[0] = totalMinutes;
                            timeButton.setText(pick("Send time: ", "Giờ gửi: ") + ZaloConfig.formatMinutesHHmm(totalMinutes));
                        }
                    }
                );
            }
        });
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        timeParams.setMargins(0, 0, 0, dp(dialogCtx, 12));
        form.addView(timeButton, timeParams);

        ensurePickerRegistered();
        synchronized (sPickedAttachments)
        {
            sPickedAttachments.clear();
        }

        TextView attachTitle = new TextView(dialogCtx);
        attachTitle.setText(pick("Attachments", "Đính kèm"));
        attachTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        attachTitle.setTypeface(Typeface.DEFAULT_BOLD);
        attachTitle.setTextColor(palette.secondary);
        form.addView(attachTitle);

        LinearLayout pickerRow = new LinearLayout(dialogCtx);
        pickerRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pickerRowParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pickerRowParams.setMargins(0, dp(dialogCtx, 6), 0, dp(dialogCtx, 8));

        TextView photoButton = new TextView(dialogCtx);
        photoButton.setText(pick("+ Image / Video", "+ Ảnh / Video"));
        photoButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.0f);
        photoButton.setTypeface(Typeface.DEFAULT_BOLD);
        photoButton.setTextColor(palette.primary);
        photoButton.setGravity(Gravity.CENTER);
        photoButton.setPadding(dp(dialogCtx, 10), dp(dialogCtx, 10), dp(dialogCtx, 10), dp(dialogCtx, 10));
        photoButton.setBackground(rounded(dialogCtx, palette.card, 12, withAlpha(palette.primary, 0.12f)));
        photoButton.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                launchImagePicker(dialogCtx);
            }
        });
        LinearLayout.LayoutParams photoBtnParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        photoBtnParams.setMarginEnd(dp(dialogCtx, 6));
        pickerRow.addView(photoButton, photoBtnParams);

        TextView fileButton = new TextView(dialogCtx);
        fileButton.setText(pick("+ Attach file", "+ Đính kèm tệp"));
        fileButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.0f);
        fileButton.setTypeface(Typeface.DEFAULT_BOLD);
        fileButton.setTextColor(palette.primary);
        fileButton.setGravity(Gravity.CENTER);
        fileButton.setPadding(dp(dialogCtx, 10), dp(dialogCtx, 10), dp(dialogCtx, 10), dp(dialogCtx, 10));
        fileButton.setBackground(rounded(dialogCtx, palette.card, 12, withAlpha(palette.primary, 0.12f)));
        fileButton.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                launchFilePicker(dialogCtx);
            }
        });
        LinearLayout.LayoutParams fileBtnParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        fileBtnParams.setMarginStart(dp(dialogCtx, 6));
        pickerRow.addView(fileButton, fileBtnParams);

        form.addView(pickerRow, pickerRowParams);

        TextView emptyAttachLabel = new TextView(dialogCtx);
        emptyAttachLabel.setText(pick("No attachments", "Chưa có đính kèm"));
        emptyAttachLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        emptyAttachLabel.setTextColor(palette.secondary);
        sAttachmentEmptyLabel = new WeakReference<TextView>(emptyAttachLabel);
        form.addView(emptyAttachLabel);

        LinearLayout attachmentListContainer = new LinearLayout(dialogCtx);
        attachmentListContainer.setOrientation(LinearLayout.VERTICAL);
        attachmentListContainer.setVisibility(View.GONE);
        sAttachmentListContainer = new WeakReference<LinearLayout>(attachmentListContainer);
        sAttachmentDialogCtx = new WeakReference<Context>(dialogCtx);
        sAttachmentPalette = palette;
        form.addView(attachmentListContainer, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        updateAttachmentListUi();

        scroll.addView(form, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        root.addView(buildDivider(dialogCtx, palette.divider));

        LinearLayout footer = new LinearLayout(dialogCtx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(dialogCtx, 16), dp(dialogCtx, 10), dp(dialogCtx, 16), dp(dialogCtx, 14));

        TextView cancelBtn = new TextView(dialogCtx);
        cancelBtn.setText(pick("Cancel", "Hủy"));
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setTextColor(palette.secondary);
        cancelBtn.setPadding(dp(dialogCtx, 16), dp(dialogCtx, 9), dp(dialogCtx, 16), dp(dialogCtx, 9));
        cancelBtn.setBackground(borderlessBackground(dialogCtx));
        cancelBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelParams.setMarginEnd(dp(dialogCtx, 8));
        footer.addView(cancelBtn, cancelParams);

        TextView saveBtn = new TextView(dialogCtx);
        saveBtn.setText(pick("Save", "Lưu"));
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setTextColor(Color.WHITE);
        saveBtn.setPadding(dp(dialogCtx, 20), dp(dialogCtx, 9), dp(dialogCtx, 20), dp(dialogCtx, 9));
        saveBtn.setBackground(rounded(dialogCtx, palette.accent, 20, 0));
        saveBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                String uidToUse = finalTargetUid;
                if (showUidInput == true)
                {
                    uidToUse = uidInput.getText().toString().trim();
                }
                String text = textInput.getText().toString().trim();
                JSONArray attachmentsArray = snapshotPickedAttachments();
                if (text.length() == 0 && attachmentsArray.length() == 0)
                {
                    Toast.makeText(
                        dialogCtx,
                        pick("Message text and attachments are empty", "Chưa nhập nội dung hoặc chọn đính kèm"),
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }
                int hour = chosenMinutes[0] / 60;
                int minute = chosenMinutes[0] % 60;
                Calendar targetCal = Calendar.getInstance();
                targetCal.set(Calendar.HOUR_OF_DAY, hour);
                targetCal.set(Calendar.MINUTE, minute);
                targetCal.set(Calendar.SECOND, 0);
                targetCal.set(Calendar.MILLISECOND, 0);
                if (targetCal.getTimeInMillis() <= System.currentTimeMillis())
                {
                    targetCal.add(Calendar.DAY_OF_YEAR, 1);
                }
                scheduleMessageWithAttachments(dialogCtx, uidToUse, text, attachmentsArray, targetCal.getTimeInMillis());
                synchronized (sPickedAttachments)
                {
                    sPickedAttachments.clear();
                }
                dialog.dismiss();
                SimpleDateFormat fmt = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
                Toast.makeText(
                    dialogCtx,
                    pick("Scheduled: ", "Đã hẹn giờ: ") + fmt.format(targetCal.getTime()),
                    Toast.LENGTH_SHORT
                ).show();
                if (onSaved != null)
                {
                    onSaved.run();
                }
            }
        });
        footer.addView(saveBtn);

        root.addView(footer);

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
        {
            @Override
            public void onDismiss(DialogInterface d)
            {
                sAttachmentListContainer = null;
                sAttachmentEmptyLabel = null;
                sAttachmentDialogCtx = null;
                sAttachmentPalette = null;
            }
        });

        dialog.setContentView(root);
        dialog.show();
        applyDialogWindowStyle(dialog, dialogCtx, 0.92f, 0.0f);
    }

    private static synchronized void ensurePickerRegistered()
    {
        if (sPickerRegistered == true)
        {
            return;
        }
        sPickerRegistered = true;
        ActivityResultBridge.registerActivityResultHandler(new ActivityResultBridge.ActivityResultHandler()
        {
            @Override
            public boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data)
            {
                if (requestCode != REQUEST_CODE_PICK_SCHEDULE_IMAGE && requestCode != REQUEST_CODE_PICK_SCHEDULE_FILE)
                {
                    return false;
                }
                if (resultCode == Activity.RESULT_OK && data != null && activity != null)
                {
                    List<Uri> pickedUris = extractPickedUris(data);
                    for (int i = 0; i < pickedUris.size(); i = i + 1)
                    {
                        Uri uri = pickedUris.get(i);
                        String kind;
                        if (requestCode == REQUEST_CODE_PICK_SCHEDULE_FILE)
                        {
                            kind = KIND_FILE;
                        }
                        else
                        {
                            if (isVideoUri(activity, uri) == true)
                            {
                                kind = KIND_VIDEO;
                            }
                            else
                            {
                                kind = KIND_IMAGE;
                            }
                        }
                        JSONObject att = copyPickedAttachment(activity, uri, kind, i);
                        if (att != null)
                        {
                            synchronized (sPickedAttachments)
                            {
                                sPickedAttachments.add(att);
                            }
                        }
                    }
                    updateAttachmentListUi();
                }
                return true;
            }
        });
    }

    private static List<Uri> extractPickedUris(Intent data)
    {
        List<Uri> uris = new ArrayList<Uri>();
        if (data == null)
        {
            return uris;
        }
        ClipData clipData = data.getClipData();
        if (clipData != null && clipData.getItemCount() > 0)
        {
            for (int i = 0; i < clipData.getItemCount(); i = i + 1)
            {
                ClipData.Item item = clipData.getItemAt(i);
                if (item != null && item.getUri() != null)
                {
                    uris.add(item.getUri());
                }
            }
            return uris;
        }
        Uri single = data.getData();
        if (single != null)
        {
            uris.add(single);
        }
        return uris;
    }

    private static void updateAttachmentListUi()
    {
        if (sAttachmentListContainer == null || sAttachmentDialogCtx == null || sAttachmentPalette == null)
        {
            return;
        }
        LinearLayout container = sAttachmentListContainer.get();
        Context dialogCtx = sAttachmentDialogCtx.get();
        ThemePalette palette = sAttachmentPalette;
        if (container == null || dialogCtx == null || palette == null)
        {
            return;
        }
        TextView emptyLabel = null;
        if (sAttachmentEmptyLabel != null)
        {
            emptyLabel = sAttachmentEmptyLabel.get();
        }
        List<JSONObject> items = new ArrayList<JSONObject>();
        synchronized (sPickedAttachments)
        {
            for (int i = 0; i < sPickedAttachments.size(); i = i + 1)
            {
                JSONObject item = sPickedAttachments.get(i);
                if (item != null)
                {
                    items.add(item);
                }
            }
        }
        container.removeAllViews();
        if (items.isEmpty() == true)
        {
            container.setVisibility(View.GONE);
            if (emptyLabel != null)
            {
                emptyLabel.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (emptyLabel != null)
        {
            emptyLabel.setVisibility(View.GONE);
        }
        container.setVisibility(View.VISIBLE);
        for (int i = 0; i < items.size(); i = i + 1)
        {
            JSONObject item = items.get(i);
            View row = buildAttachmentRow(dialogCtx, palette, item);
            container.addView(row);
        }
    }

    private static View buildAttachmentRow(Context dialogCtx, ThemePalette palette, final JSONObject item)
    {
        String kind = item.optString(KEY_ATT_KIND, KIND_FILE);
        boolean isImage = KIND_IMAGE.equals(kind);
        boolean isVideo = KIND_VIDEO.equals(kind);
        String name = item.optString(KEY_ATT_NAME, "").trim();
        if (name.length() == 0)
        {
            String path = item.optString(KEY_ATT_PATH, "").trim();
            if (path.length() > 0)
            {
                name = new File(path).getName();
            }
        }
        if (name.length() == 0)
        {
            if (isImage == true)
            {
                name = "image";
            }
            else if (isVideo == true)
            {
                name = "video";
            }
            else
            {
                name = "file";
            }
        }

        LinearLayout row = new LinearLayout(dialogCtx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(dialogCtx, 10), dp(dialogCtx, 7), dp(dialogCtx, 6), dp(dialogCtx, 7));
        row.setBackground(rounded(dialogCtx, palette.card, 12, withAlpha(palette.primary, 0.08f)));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, 0, 0, dp(dialogCtx, 6));
        row.setLayoutParams(rowParams);

        TextView badge = new TextView(dialogCtx);
        int badgeColor = COLOR_PENDING;
        if (isImage == true)
        {
            badge.setText(pick("[Image]", "[Ảnh]"));
            badgeColor = palette.accent;
        }
        else if (isVideo == true)
        {
            badge.setText("[Video]");
            badgeColor = palette.primary;
        }
        else
        {
            badge.setText(pick("[File]", "[Tệp]"));
            badgeColor = COLOR_PENDING;
        }
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(badgeColor);
        badge.setPadding(dp(dialogCtx, 6), dp(dialogCtx, 2), dp(dialogCtx, 6), dp(dialogCtx, 2));
        badge.setBackground(rounded(dialogCtx, withAlpha(badgeColor, 0.14f), 8, 0));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeParams.setMarginEnd(dp(dialogCtx, 8));
        row.addView(badge, badgeParams);

        TextView nameView = new TextView(dialogCtx);
        nameView.setText(name);
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        nameView.setTextColor(palette.primary);
        nameView.setMaxLines(1);
        nameView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        nameParams.setMarginEnd(dp(dialogCtx, 6));
        row.addView(nameView, nameParams);

        TextView removeBtn = new TextView(dialogCtx);
        removeBtn.setText("✕");
        removeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.0f);
        removeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        removeBtn.setTextColor(COLOR_FAILED);
        removeBtn.setGravity(Gravity.CENTER);
        removeBtn.setBackground(borderlessBackground(dialogCtx));
        removeBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                synchronized (sPickedAttachments)
                {
                    sPickedAttachments.remove(item);
                }
                updateAttachmentListUi();
            }
        });
        row.addView(removeBtn, new LinearLayout.LayoutParams(dp(dialogCtx, 30), dp(dialogCtx, 30)));

        return row;
    }

    private static JSONArray snapshotPickedAttachments()
    {
        JSONArray result = new JSONArray();
        synchronized (sPickedAttachments)
        {
            for (int i = 0; i < sPickedAttachments.size(); i = i + 1)
            {
                JSONObject item = sPickedAttachments.get(i);
                if (item != null)
                {
                    result.put(item);
                }
            }
        }
        return result;
    }

    private static JSONArray readAttachmentsFromItem(JSONObject obj)
    {
        JSONArray result = new JSONArray();
        if (obj == null)
        {
            return result;
        }
        JSONArray arr = obj.optJSONArray(KEY_ATTACHMENTS);
        if (arr != null && arr.length() > 0)
        {
            for (int i = 0; i < arr.length(); i = i + 1)
            {
                JSONObject att = arr.optJSONObject(i);
                if (att != null)
                {
                    result.put(att);
                }
            }
            return result;
        }
        String legacyImg = obj.optString(KEY_IMAGE_PATH, "");
        if (legacyImg != null)
        {
            String safeImg = legacyImg.trim();
            if (safeImg.length() > 0)
            {
                try
                {
                    JSONObject legacyObj = new JSONObject();
                    legacyObj.put(KEY_ATT_PATH, safeImg);
                    legacyObj.put(KEY_ATT_KIND, KIND_IMAGE);
                    legacyObj.put(KEY_ATT_NAME, new File(safeImg).getName());
                    result.put(legacyObj);
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return result;
    }

    private static String formatAttachmentSummary(JSONArray attachments)
    {
        if (attachments == null || attachments.length() == 0)
        {
            return "";
        }
        int imageCount = 0;
        int videoCount = 0;
        int fileCount = 0;
        for (int i = 0; i < attachments.length(); i = i + 1)
        {
            JSONObject obj = attachments.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            String kind = obj.optString(KEY_ATT_KIND, KIND_FILE);
            if (KIND_IMAGE.equals(kind) == true)
            {
                imageCount = imageCount + 1;
            }
            else if (KIND_VIDEO.equals(kind) == true)
            {
                videoCount = videoCount + 1;
            }
            else
            {
                fileCount = fileCount + 1;
            }
        }
        boolean english = ZaloStrings.isEnglish(null);
        List<String> parts = new ArrayList<String>();
        if (imageCount > 0)
        {
            if (english == true)
            {
                if (imageCount == 1)
                {
                    parts.add("1 image");
                }
                else
                {
                    parts.add(imageCount + " images");
                }
            }
            else
            {
                parts.add(imageCount + " ảnh");
            }
        }
        if (videoCount > 0)
        {
            if (english == true)
            {
                if (videoCount == 1)
                {
                    parts.add("1 video");
                }
                else
                {
                    parts.add(videoCount + " videos");
                }
            }
            else
            {
                parts.add(videoCount + " video");
            }
        }
        if (fileCount > 0)
        {
            if (english == true)
            {
                if (fileCount == 1)
                {
                    parts.add("1 file");
                }
                else
                {
                    parts.add(fileCount + " files");
                }
            }
            else
            {
                parts.add(fileCount + " tệp");
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i = i + 1)
        {
            if (i > 0)
            {
                sb.append(", ");
            }
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    private static void launchImagePicker(Context context)
    {
        Activity activity = findActivity(context);
        if (activity == null)
        {
            activity = ActivityResultBridge.getCurrentActivity();
        }
        if (activity == null)
        {
            Toast.makeText(context, pick("Cannot open image picker", "Không thể mở trình chọn ảnh"), Toast.LENGTH_SHORT).show();
            return;
        }
        try
        {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "image/*", "video/*" });
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_SCHEDULE_IMAGE);
        }
        catch (Throwable ignored)
        {
            Toast.makeText(context, pick("Cannot open media picker", "Không thể mở trình chọn ảnh/video"), Toast.LENGTH_SHORT).show();
        }
    }

    private static boolean isVideoUri(Context context, Uri uri)
    {
        if (context == null || uri == null)
        {
            return false;
        }
        try
        {
            String mime = context.getContentResolver().getType(uri);
            if (mime != null && mime.toLowerCase(java.util.Locale.ROOT).startsWith("video/") == true)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        String name = resolveDisplayName(context, uri, KIND_FILE).toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".mp4") == true
            || name.endsWith(".mov") == true
            || name.endsWith(".mkv") == true
            || name.endsWith(".webm") == true
            || name.endsWith(".avi") == true
            || name.endsWith(".3gp") == true
            || name.endsWith(".m4v") == true)
        {
            return true;
        }
        return false;
    }

    private static void launchFilePicker(Context context)
    {
        Activity activity = findActivity(context);
        if (activity == null)
        {
            activity = ActivityResultBridge.getCurrentActivity();
        }
        if (activity == null)
        {
            Toast.makeText(context, pick("Cannot open file picker", "Không thể mở trình chọn tệp"), Toast.LENGTH_SHORT).show();
            return;
        }
        try
        {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_SCHEDULE_FILE);
        }
        catch (Throwable ignored)
        {
            Toast.makeText(context, pick("Cannot open file picker", "Không thể mở trình chọn tệp"), Toast.LENGTH_SHORT).show();
        }
    }

    private static String resolveDisplayName(Context context, Uri uri, String kind)
    {
        String name = "";
        Cursor cursor = null;
        try
        {
            cursor = context.getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null && cursor.moveToFirst() == true)
            {
                int colIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (colIndex >= 0)
                {
                    String val = cursor.getString(colIndex);
                    if (val != null)
                    {
                        name = val.trim();
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (cursor != null)
            {
                try
                {
                    cursor.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        if (name.length() == 0)
        {
            String lastSeg = uri.getLastPathSegment();
            if (lastSeg != null)
            {
                int slash = lastSeg.lastIndexOf('/');
                if (slash >= 0 && slash < lastSeg.length() - 1)
                {
                    name = lastSeg.substring(slash + 1);
                }
                else
                {
                    name = lastSeg;
                }
            }
        }
        if (name.length() == 0)
        {
            if (KIND_IMAGE.equals(kind) == true)
            {
                name = "image";
            }
            else if (KIND_VIDEO.equals(kind) == true)
            {
                name = "video";
            }
            else
            {
                name = "file";
            }
        }
        if (name.indexOf('.') < 0)
        {
            String ext = "";
            try
            {
                String mime = context.getContentResolver().getType(uri);
                if (mime != null && mime.length() > 0)
                {
                    String resolvedExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                    if (resolvedExt != null && resolvedExt.length() > 0)
                    {
                        ext = resolvedExt;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
            if (ext.length() == 0 && KIND_IMAGE.equals(kind) == true)
            {
                ext = "jpg";
            }
            else if (ext.length() == 0 && KIND_VIDEO.equals(kind) == true)
            {
                ext = "mp4";
            }
            if (ext.length() > 0)
            {
                name = name + "." + ext;
            }
        }
        return name;
    }

    private static String sanitizeFileName(String rawName)
    {
        if (rawName == null || rawName.length() == 0)
        {
            return "file";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rawName.length(); i = i + 1)
        {
            char c = rawName.charAt(i);
            boolean isLetter = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
            boolean isDigit = c >= '0' && c <= '9';
            if (isLetter == true || isDigit == true || c == '.' || c == '_' || c == '-')
            {
                sb.append(c);
            }
            else
            {
                sb.append('_');
            }
        }
        String cleaned = sb.toString();
        if (cleaned.length() > 64)
        {
            int dotIndex = cleaned.lastIndexOf('.');
            if (dotIndex > 0 && cleaned.length() - dotIndex <= 10)
            {
                String extPart = cleaned.substring(dotIndex);
                int keepBase = 64 - extPart.length();
                if (keepBase < 1)
                {
                    keepBase = 1;
                }
                cleaned = cleaned.substring(0, keepBase) + extPart;
            }
            else
            {
                cleaned = cleaned.substring(0, 64);
            }
        }
        return cleaned;
    }

    private static JSONObject copyPickedAttachment(Context context, Uri uri, String kind, int idx)
    {
        InputStream in = null;
        FileOutputStream out = null;
        try
        {
            File folder = new File(context.getFilesDir(), FOLDER_NAME);
            if (folder.exists() == false)
            {
                folder.mkdirs();
            }
            String displayName = resolveDisplayName(context, uri, kind);
            String sanitized = sanitizeFileName(displayName);
            File dest = new File(folder, "sched_" + System.currentTimeMillis() + "_" + idx + "_" + sanitized);
            in = context.getContentResolver().openInputStream(uri);
            if (in == null)
            {
                return null;
            }
            out = new FileOutputStream(dest, false);
            byte[] buf = new byte[8192];
            int len = in.read(buf);
            while (len > 0)
            {
                out.write(buf, 0, len);
                len = in.read(buf);
            }
            out.flush();
            JSONObject obj = new JSONObject();
            obj.put(KEY_ATT_PATH, dest.getAbsolutePath());
            obj.put(KEY_ATT_KIND, kind);
            obj.put(KEY_ATT_NAME, displayName);
            return obj;
        }
        catch (Throwable ignored)
        {
            return null;
        }
        finally
        {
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
        }
    }

    private static Object createTrackingInfo(Class<?> trackingClass)
    {
        try
        {
            Field defaultField = trackingClass.getField("c");
            Object val = defaultField.get(null);
            if (val != null)
            {
                return val;
            }
        }
        catch (Throwable ignored)
        {
        }
        try
        {
            Constructor<?> ctor = trackingClass.getDeclaredConstructor(int.class, String.class);
            ctor.setAccessible(true);
            return ctor.newInstance(Integer.valueOf(0), null);
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static String tryDispatchText(String targetUid, String text)
    {
        if (targetUid == null || targetUid.length() == 0)
        {
            return "empty_chat_uid";
        }
        try
        {
            Class<?> senderCls = Class.forName("h8o");
            Method pMethod = senderCls.getMethod("P", String.class, String.class);
            pMethod.invoke(null, targetUid, text);
            Log.i(LOG_TAG, "Dispatched scheduled text via h8o.P to uid=" + targetUid);
            return null;
        }
        catch (Throwable t)
        {
            String msg = t.getMessage();
            if (msg == null || msg.length() == 0)
            {
                return "text_" + t.getClass().getSimpleName();
            }
            return "text_" + t.getClass().getSimpleName() + ": " + msg;
        }
    }

    private static String tryDispatchPhoto(String targetUid, String imagePath, String caption)
    {
        try
        {
            File img = new File(imagePath);
            if (img.exists() == false || img.isFile() == false)
            {
                return "image_missing";
            }
            Class<?> senderCls = Class.forName("h8o");
            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();
            Method[] methods = senderCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("K".equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 9
                    && params[0] == String.class
                    && params[1] == String.class
                    && params[2] == String.class
                    && params[3] == String.class
                    && params[4] == boolean.class
                    && params[5] == boolean.class
                    && params[7] == String.class)
                {
                    m.setAccessible(true);
                    String safeCaption = "";
                    if (caption != null)
                    {
                        safeCaption = caption;
                    }
                    m.invoke(null, targetUid, imagePath, safeCaption, safeCaption, Boolean.FALSE, Boolean.FALSE, p7oObj, "", null);
                    Log.i(LOG_TAG, "Dispatched scheduled photo to uid=" + targetUid);
                    return null;
                }
            }
            return "photo_method_not_found";
        }
        catch (Throwable t)
        {
            String msg = t.getMessage();
            if (msg == null || msg.length() == 0)
            {
                return "photo_" + t.getClass().getSimpleName();
            }
            return "photo_" + t.getClass().getSimpleName() + ": " + msg;
        }
    }

    private static String createVideoThumbnail(String videoPath)
    {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        FileOutputStream fos = null;
        try
        {
            retriever.setDataSource(videoPath);
            Bitmap bmp = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (bmp == null)
            {
                return "";
            }
            File videoFile = new File(videoPath);
            File thumbFile = new File(videoFile.getParentFile(), videoFile.getName() + "_thumb.jpg");
            fos = new FileOutputStream(thumbFile, false);
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, fos);
            fos.flush();
            bmp.recycle();
            return thumbFile.getAbsolutePath();
        }
        catch (Throwable ignored)
        {
            return "";
        }
        finally
        {
            if (fos != null)
            {
                try
                {
                    fos.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            try
            {
                retriever.release();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static void setFieldValue(Object target, String fieldName, Object value)
    {
        try
        {
            Field field = target.getClass().getField(fieldName);
            field.set(target, value);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static int parseIntSafe(String raw, int fallback)
    {
        if (raw == null || raw.length() == 0)
        {
            return fallback;
        }
        try
        {
            return Integer.parseInt(raw.trim());
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    private static long parseLongSafe(String raw, long fallback)
    {
        if (raw == null || raw.length() == 0)
        {
            return fallback;
        }
        try
        {
            return Long.parseLong(raw.trim());
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    private static String tryDispatchVideo(String targetUid, String videoPath, String caption)
    {
        try
        {
            File videoFile = new File(videoPath);
            if (videoFile.exists() == false || videoFile.isFile() == false)
            {
                return "video_missing";
            }
            long durationMs = 0L;
            int width = 0;
            int height = 0;
            int rotation = 0;
            int bitrate = 0;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try
            {
                retriever.setDataSource(videoPath);
                durationMs = parseLongSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION), 0L);
                width = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), 0);
                height = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT), 0);
                rotation = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION), 0);
                bitrate = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE), 0);
            }
            catch (Throwable ignored)
            {
            }
            finally
            {
                try
                {
                    retriever.release();
                }
                catch (Throwable ignored)
                {
                }
            }
            String thumbPath = createVideoThumbnail(videoPath);
            long fileSize = videoFile.length();
            String safeCaption = "";
            if (caption != null)
            {
                safeCaption = caption;
            }
            Class<?> hrsCls = Class.forName("hrs");
            Object hrsObj = hrsCls.getDeclaredConstructor().newInstance();
            setFieldValue(hrsObj, "a", videoPath);
            if (thumbPath.length() > 0)
            {
                setFieldValue(hrsObj, "c", thumbPath);
            }
            setFieldValue(hrsObj, "f", safeCaption);
            setFieldValue(hrsObj, "g", Long.valueOf(durationMs));
            setFieldValue(hrsObj, "j", Integer.valueOf(width));
            setFieldValue(hrsObj, "k", Integer.valueOf(height));
            setFieldValue(hrsObj, "l", Integer.valueOf(width));
            setFieldValue(hrsObj, "m", Integer.valueOf(height));
            setFieldValue(hrsObj, "n", Integer.valueOf(bitrate));
            setFieldValue(hrsObj, "s", Integer.valueOf(rotation));
            setFieldValue(hrsObj, "z", Long.valueOf(fileSize));
            setFieldValue(hrsObj, "A", Long.valueOf(fileSize));
            setFieldValue(hrsObj, "B", Boolean.FALSE);
            setFieldValue(hrsObj, "C", Boolean.FALSE);

            Class<?> senderCls = Class.forName("h8o");
            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();
            Method[] methods = senderCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("b0".equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 6
                    && params[0] == String.class
                    && params[1] == hrsCls
                    && params[2] == boolean.class
                    && params[3] == p7oCls
                    && params[4] == String.class)
                {
                    m.setAccessible(true);
                    m.invoke(null, targetUid, hrsObj, Boolean.FALSE, p7oObj, "", null);
                    Log.i(LOG_TAG, "Dispatched scheduled video to uid=" + targetUid);
                    return null;
                }
            }
            return "video_method_not_found";
        }
        catch (Throwable t)
        {
            String msg = t.getMessage();
            if (msg == null || msg.length() == 0)
            {
                return "video_" + t.getClass().getSimpleName();
            }
            return "video_" + t.getClass().getSimpleName() + ": " + msg;
        }
    }

    private static String tryDispatchFile(String targetUid, String filePath, String displayName)
    {
        try
        {
            File file = new File(filePath);
            if (file.exists() == false || file.isFile() == false)
            {
                return "file_missing";
            }
            String safeName = displayName;
            if (safeName == null || safeName.trim().length() == 0)
            {
                safeName = file.getName();
            }
            Class<?> senderCls = Class.forName("h8o");
            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();
            Method[] methods = senderCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("X".equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 7
                    && params[0] == String.class
                    && params[1] == String.class
                    && params[2] == String.class
                    && params[3] == int.class
                    && params[4] == p7oCls
                    && params[5] == String.class
                    && params[6] == long.class)
                {
                    m.setAccessible(true);
                    m.invoke(null, targetUid, filePath, safeName, Integer.valueOf(0), p7oObj, "", Long.valueOf(0L));
                    Log.i(LOG_TAG, "Dispatched scheduled file via h8o.X to uid=" + targetUid + " name=" + safeName);
                    return null;
                }
            }
            return "file_method_not_found";
        }
        catch (Throwable t)
        {
            String msg = t.getMessage();
            if (msg == null || msg.length() == 0)
            {
                return "file_" + t.getClass().getSimpleName();
            }
            return "file_" + t.getClass().getSimpleName() + ": " + msg;
        }
    }

    public static void onOutgoingMessageCreated(Object h04)
    {
        if (h04 == null)
        {
            return;
        }
        String key = sPendingPreUploadKey.get();
        if (key == null || key.length() == 0)
        {
            return;
        }
        if (sPreUploadedByKey.containsKey(key) == false)
        {
            sPreUploadedByKey.put(key, h04);
            Log.i(LOG_TAG, "Captured pre-uploaded My Documents message for key=" + key);
        }
    }

    public static void onOutgoingQueueItem(Object item)
    {
        if (item == null)
        {
            return;
        }
        String key = sPendingPreUploadKey.get();
        if (key == null || key.length() == 0)
        {
            return;
        }
        try
        {
            if ("uln".equals(item.getClass().getName()) == true)
            {
                Field msgField = item.getClass().getField("b");
                Object h04 = msgField.get(item);
                if (h04 != null)
                {
                    onOutgoingMessageCreated(h04);
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void preUploadAttachmentsToCloud(final JSONArray attachments)
    {
        if (attachments == null || attachments.length() == 0)
        {
            return;
        }
        for (int i = 0; i < attachments.length(); i = i + 1)
        {
            JSONObject att = attachments.optJSONObject(i);
            if (att == null)
            {
                continue;
            }
            String kind = att.optString(KEY_ATT_KIND, KIND_FILE);
            String path = att.optString(KEY_ATT_PATH, "").trim();
            String name = att.optString(KEY_ATT_NAME, "").trim();
            String cloudKey = att.optString(KEY_ATT_CLOUD_KEY, "").trim();
            if (path.length() == 0 || cloudKey.length() == 0)
            {
                continue;
            }
            sPendingPreUploadKey.set(cloudKey);
            try
            {
                if (KIND_IMAGE.equals(kind) == true)
                {
                    tryDispatchPhoto(MY_DOCUMENTS_UID, path, "");
                }
                else if (KIND_VIDEO.equals(kind) == true)
                {
                    tryDispatchVideo(MY_DOCUMENTS_UID, path, "");
                }
                else
                {
                    tryDispatchFile(MY_DOCUMENTS_UID, path, name);
                }
            }
            catch (Throwable t)
            {
                Log.w(LOG_TAG, "Pre-upload to My Documents failed for " + cloudKey, t);
            }
            finally
            {
                sPendingPreUploadKey.remove();
            }
        }
    }

    private static boolean hasRemoteMediaUrl(Object rf4)
    {
        if (rf4 == null)
        {
            return false;
        }
        try
        {
            Field[] fields = rf4.getClass().getFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field f = fields[i];
                if (f.getType() != String.class)
                {
                    continue;
                }
                Object val = f.get(rf4);
                if ((val instanceof String) == false)
                {
                    continue;
                }
                String s = ((String) val).trim();
                if (s.startsWith("http://") == true || s.startsWith("https://") == true)
                {
                    return true;
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static void scheduleDeleteBatchFromMyDocuments(final List<Object> messages)
    {
        if (messages == null || messages.isEmpty() == true)
        {
            return;
        }
        if (ZaloConfig.getBoolean(KEY_PREF_AUTO_DELETE_CLOUD, false) == false)
        {
            return;
        }
        final List<Object> copy = new ArrayList<Object>(messages);
        MAIN_HANDLER.postDelayed(new Runnable()
        {
            @Override
            public void run()
            {
                new Thread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            List<Object> msgIds = new ArrayList<Object>();
                            for (int i = 0; i < copy.size(); i = i + 1)
                            {
                                Object h04Obj = copy.get(i);
                                if (h04Obj == null)
                                {
                                    continue;
                                }
                                try
                                {
                                    Field idField = h04Obj.getClass().getField("b");
                                    Object msgId = idField.get(h04Obj);
                                    if (msgId != null)
                                    {
                                        String cli = "";
                                        String gmi = "";
                                        try
                                        {
                                            Object aVal = msgId.getClass().getField("a").get(msgId);
                                            Object bVal = msgId.getClass().getField("b").get(msgId);
                                            if (aVal != null)
                                            {
                                                cli = String.valueOf(aVal);
                                            }
                                            if (bVal != null)
                                            {
                                                gmi = String.valueOf(bVal);
                                            }
                                        }
                                        catch (Throwable ignored)
                                        {
                                        }
                                        Log.i(LOG_TAG, "Cloud delete target cmi=" + cli + " gmi=" + gmi);
                                        msgIds.add(msgId);
                                    }
                                }
                                catch (Throwable ignored)
                                {
                                }
                            }
                            if (msgIds.isEmpty() == true)
                            {
                                return;
                            }
                            Class<?> n8gCls = Class.forName("n8g");
                            Method cloudDelMethod = n8gCls.getMethod("i", String.class, List.class);
                            cloudDelMethod.invoke(null, MY_DOCUMENTS_UID, msgIds);
                            Log.i(LOG_TAG, "Deleted temp messages from My Documents via n8g.i count=" + msgIds.size());
                        }
                        catch (Throwable t)
                        {
                            Log.w(LOG_TAG, "My Documents cloud delete via n8g.i failed", t);
                        }
                    }
                }, "ZaloSchedCloudDelete").start();
            }
        }, 3000L);
    }

    private static Object tryForwardPreUploadedPhoto(String targetUid, String cloudKey)
    {
        if (cloudKey == null || cloudKey.length() == 0)
        {
            return null;
        }
        Object h04 = sPreUploadedByKey.get(cloudKey);
        if (h04 == null)
        {
            return null;
        }
        try
        {
            Field f1Field = h04.getClass().getField("F1");
            Object rf4 = f1Field.get(h04);
            Class<?> qg4Cls = Class.forName("qg4");
            if (rf4 == null || qg4Cls.isInstance(rf4) == false)
            {
                return null;
            }
            if (hasRemoteMediaUrl(rf4) == false)
            {
                return null;
            }
            Class<?> senderCls = Class.forName("h8o");
            Class<?> h04Cls = Class.forName("h04");
            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();
            Method[] methods = senderCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("p".equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 7
                    && params[0] == String.class
                    && params[1] == h04Cls
                    && params[2] == qg4Cls
                    && params[3] == boolean.class
                    && params[4] == p7oCls
                    && params[5] == String.class)
                {
                    m.setAccessible(true);
                    m.invoke(null, targetUid, h04, rf4, Boolean.FALSE, p7oObj, "", null);
                    sPreUploadedByKey.remove(cloudKey);
                    Log.i(LOG_TAG, "Forwarded pre-uploaded photo from My Documents to uid=" + targetUid);
                    return h04;
                }
            }
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "Forward pre-uploaded photo failed", t);
        }
        return null;
    }

    private static Object tryForwardPreUploadedVideo(String targetUid, String cloudKey)
    {
        if (cloudKey == null || cloudKey.length() == 0)
        {
            return null;
        }
        Object h04 = sPreUploadedByKey.get(cloudKey);
        if (h04 == null)
        {
            return null;
        }
        try
        {
            Field f1Field = h04.getClass().getField("F1");
            Object rf4 = f1Field.get(h04);
            Class<?> ph4Cls = Class.forName("ph4");
            Class<?> rf4Cls = Class.forName("rf4");
            if (rf4 == null || ph4Cls.isInstance(rf4) == false)
            {
                return null;
            }
            if (hasRemoteMediaUrl(rf4) == false)
            {
                return null;
            }
            Class<?> senderCls = Class.forName("h8o");
            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();
            Method[] methods = senderCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("s".equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 9
                    && params[0] == String.class
                    && params[1] == String.class
                    && params[2] == rf4Cls
                    && params[3] == String.class
                    && params[4] == boolean.class
                    && params[5] == p7oCls
                    && params[6] == String.class
                    && params[7] == boolean.class)
                {
                    m.setAccessible(true);
                    m.invoke(null, targetUid, "", rf4, "", Boolean.FALSE, p7oObj, "", Boolean.FALSE, null);
                    sPreUploadedByKey.remove(cloudKey);
                    Log.i(LOG_TAG, "Forwarded pre-uploaded video from My Documents to uid=" + targetUid);
                    return h04;
                }
            }
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "Forward pre-uploaded video failed", t);
        }
        return null;
    }

    private static Object tryForwardPreUploadedFile(String targetUid, String cloudKey)
    {
        if (cloudKey == null || cloudKey.length() == 0)
        {
            return null;
        }
        Object h04 = sPreUploadedByKey.get(cloudKey);
        if (h04 == null)
        {
            return null;
        }
        try
        {
            Field f1Field = h04.getClass().getField("F1");
            Object rf4 = f1Field.get(h04);
            Class<?> zf4Cls = Class.forName("zf4");
            if (rf4 == null || zf4Cls.isInstance(rf4) == false)
            {
                return null;
            }
            if (hasRemoteMediaUrl(rf4) == false)
            {
                return null;
            }
            Class<?> senderCls = Class.forName("h8o");
            Class<?> h04Cls = Class.forName("h04");
            Class<?> p7oCls = Class.forName("p7o");
            Object p7oObj = p7oCls.getDeclaredConstructor().newInstance();
            Method[] methods = senderCls.getMethods();
            for (int i = 0; i < methods.length; i = i + 1)
            {
                Method m = methods[i];
                if ("W".equals(m.getName()) == false)
                {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 6
                    && params[0] == String.class
                    && params[1] == h04Cls
                    && params[2] == int.class
                    && params[3] == p7oCls
                    && params[4] == String.class
                    && params[5] == long.class)
                {
                    m.setAccessible(true);
                    m.invoke(null, targetUid, h04, Integer.valueOf(0), p7oObj, "", Long.valueOf(0L));
                    sPreUploadedByKey.remove(cloudKey);
                    Log.i(LOG_TAG, "Forwarded pre-uploaded file from My Documents to uid=" + targetUid);
                    return h04;
                }
            }
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "Forward pre-uploaded file failed", t);
        }
        return null;
    }

    private static String tryDispatch(String chatUid, String text, JSONArray attachments)
    {
        boolean hasText = text != null && text.length() > 0;
        List<JSONObject> imageItems = new ArrayList<JSONObject>();
        List<JSONObject> videoItems = new ArrayList<JSONObject>();
        List<JSONObject> fileItems = new ArrayList<JSONObject>();
        if (attachments != null)
        {
            for (int i = 0; i < attachments.length(); i = i + 1)
            {
                JSONObject att = attachments.optJSONObject(i);
                if (att == null)
                {
                    continue;
                }
                String path = att.optString(KEY_ATT_PATH, "").trim();
                if (path.length() == 0)
                {
                    continue;
                }
                String kind = att.optString(KEY_ATT_KIND, KIND_FILE);
                if (KIND_IMAGE.equals(kind) == true)
                {
                    imageItems.add(att);
                }
                else if (KIND_VIDEO.equals(kind) == true)
                {
                    videoItems.add(att);
                }
                else
                {
                    fileItems.add(att);
                }
            }
        }
        boolean hasImages = imageItems.isEmpty() == false;
        boolean hasVideos = videoItems.isEmpty() == false;
        boolean hasFiles = fileItems.isEmpty() == false;
        if (hasText == false && hasImages == false && hasVideos == false && hasFiles == false)
        {
            return "empty_text";
        }
        String targetUid = chatUid;
        if (targetUid == null || targetUid.length() == 0)
        {
            Object active = getActiveSender();
            if (active != null)
            {
                targetUid = extractSenderChatUid(active);
            }
        }
        if (targetUid == null || targetUid.length() == 0)
        {
            targetUid = sLastChatUid;
        }
        if (hasImages == false && hasVideos == false && hasFiles == false)
        {
            return tryDispatchText(targetUid, text);
        }
        if (targetUid == null || targetUid.length() == 0)
        {
            return "empty_chat_uid";
        }
        String firstError = null;
        if (hasText == true)
        {
            String textErr = tryDispatchText(targetUid, text);
            if (textErr != null && firstError == null)
            {
                firstError = textErr;
            }
        }
        List<Object> cloudToDelete = new ArrayList<Object>();
        for (int i = 0; i < imageItems.size(); i = i + 1)
        {
            JSONObject imgItem = imageItems.get(i);
            String imgPath = imgItem.optString(KEY_ATT_PATH, "").trim();
            String cloudKey = imgItem.optString(KEY_ATT_CLOUD_KEY, "").trim();
            Object forwardedMsg = tryForwardPreUploadedPhoto(targetUid, cloudKey);
            if (forwardedMsg != null)
            {
                cloudToDelete.add(forwardedMsg);
                continue;
            }
            String imgErr = tryDispatchPhoto(targetUid, imgPath, "");
            if (imgErr != null && firstError == null)
            {
                firstError = imgErr;
            }
        }
        for (int i = 0; i < videoItems.size(); i = i + 1)
        {
            JSONObject vidItem = videoItems.get(i);
            String vidPath = vidItem.optString(KEY_ATT_PATH, "").trim();
            String cloudKey = vidItem.optString(KEY_ATT_CLOUD_KEY, "").trim();
            Object forwardedMsg = tryForwardPreUploadedVideo(targetUid, cloudKey);
            if (forwardedMsg != null)
            {
                cloudToDelete.add(forwardedMsg);
                continue;
            }
            String vidErr = tryDispatchVideo(targetUid, vidPath, "");
            if (vidErr != null && firstError == null)
            {
                firstError = vidErr;
            }
        }
        for (int i = 0; i < fileItems.size(); i = i + 1)
        {
            JSONObject fileItem = fileItems.get(i);
            String cloudKey = fileItem.optString(KEY_ATT_CLOUD_KEY, "").trim();
            Object forwardedMsg = tryForwardPreUploadedFile(targetUid, cloudKey);
            if (forwardedMsg != null)
            {
                cloudToDelete.add(forwardedMsg);
                continue;
            }
            String fileErr = tryDispatchFile(
                targetUid,
                fileItem.optString(KEY_ATT_PATH, "").trim(),
                fileItem.optString(KEY_ATT_NAME, "").trim()
            );
            if (fileErr != null && firstError == null)
            {
                firstError = fileErr;
            }
        }
        if (cloudToDelete.isEmpty() == false)
        {
            scheduleDeleteBatchFromMyDocuments(cloudToDelete);
        }
        return firstError;
    }

    private static void ensureAlarmReceiverRegistered(Context context)
    {
        if (context == null || sAlarmReceiverRegistered == true)
        {
            return;
        }
        try
        {
            final Context appCtx = context.getApplicationContext();
            BroadcastReceiver receiver = new BroadcastReceiver()
            {
                @Override
                public void onReceive(Context ctx, Intent intent)
                {
                    if (intent == null)
                    {
                        return;
                    }
                    if (ACTION_SCHEDULED_MESSAGE.equals(intent.getAction()) == false)
                    {
                        return;
                    }
                    acquireTimedWakeLock(appCtx, 180000L);
                    MAIN_HANDLER.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            checkAndDispatchDue(appCtx);
                            scheduleNextPoll(appCtx);
                        }
                    });
                }
            };
            IntentFilter filter = new IntentFilter(ACTION_SCHEDULED_MESSAGE);
            if (Build.VERSION.SDK_INT >= 33)
            {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            }
            else
            {
                appCtx.registerReceiver(receiver, filter);
            }
            sAlarmReceiverRegistered = true;
            Log.i(LOG_TAG, "Registered dynamic alarm receiver for scheduled messages");
        }
        catch (Throwable t)
        {
            Log.w(LOG_TAG, "Failed to register alarm receiver", t);
        }
    }

    private static void acquireTimedWakeLock(Context context, long timeoutMs)
    {
        if (context == null)
        {
            return;
        }
        try
        {
            Object svc = context.getSystemService(Context.POWER_SERVICE);
            if ((svc instanceof android.os.PowerManager) == false)
            {
                return;
            }
            android.os.PowerManager pm = (android.os.PowerManager) svc;
            android.os.PowerManager.WakeLock wl = pm.newWakeLock(
                android.os.PowerManager.PARTIAL_WAKE_LOCK,
                "HTZaloPatches:ScheduledDispatch"
            );
            wl.setReferenceCounted(false);
            wl.acquire(timeoutMs);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void registerAlarmFallback(Context context, long id, long triggerAtMs)
    {
        try
        {
            ensureAlarmReceiverRegistered(context);
            Object svc = context.getSystemService(Context.ALARM_SERVICE);
            if ((svc instanceof AlarmManager) == false)
            {
                return;
            }
            AlarmManager am = (AlarmManager) svc;
            Intent intent = new Intent(ACTION_SCHEDULED_MESSAGE);
            intent.setPackage(context.getPackageName());
            intent.putExtra(KEY_ID, id);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23)
            {
                flags = flags | PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(context, (int) (id & 0x7fffffff), intent, flags);
            if (Build.VERSION.SDK_INT >= 23)
            {
                try
                {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
                    return;
                }
                catch (Throwable ignored)
                {
                }
                try
                {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
                    return;
                }
                catch (Throwable ignored)
                {
                }
            }
            am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void deleteById(Context context, long targetId)
    {
        JSONArray arr = loadQueue(context);
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            long id = obj.optLong(KEY_ID, 0L);
            if (id != targetId)
            {
                next.put(obj);
            }
        }
        saveQueue(context, next);
    }

    private static void deleteByIds(Context context, Set<Long> targetIds)
    {
        if (targetIds == null || targetIds.isEmpty() == true)
        {
            return;
        }
        JSONArray arr = loadQueue(context);
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i = i + 1)
        {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null)
            {
                continue;
            }
            long id = obj.optLong(KEY_ID, 0L);
            if (targetIds.contains(Long.valueOf(id)) == false)
            {
                next.put(obj);
            }
        }
        saveQueue(context, next);
    }

    private static void deleteAll(Context context)
    {
        saveQueue(context, new JSONArray());
    }

    private static File getStoreFile(Context context)
    {
        File dir = new File(context.getFilesDir(), FOLDER_NAME);
        if (dir.exists() == false)
        {
            dir.mkdirs();
        }
        return new File(dir, FILE_NAME);
    }

    private static JSONArray loadQueue(Context context)
    {
        File file = getStoreFile(context);
        if (file.exists() == false)
        {
            return new JSONArray();
        }
        FileInputStream fis = null;
        try
        {
            fis = new FileInputStream(file);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n = fis.read(buf);
            while (n > 0)
            {
                baos.write(buf, 0, n);
                n = fis.read(buf);
            }
            String raw = new String(baos.toByteArray(), "UTF-8");
            return new JSONArray(raw);
        }
        catch (Throwable ignored)
        {
            return new JSONArray();
        }
        finally
        {
            if (fis != null)
            {
                try
                {
                    fis.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static void saveQueue(Context context, JSONArray arr)
    {
        File file = getStoreFile(context);
        FileOutputStream fos = null;
        try
        {
            fos = new FileOutputStream(file, false);
            byte[] data = arr.toString().getBytes("UTF-8");
            fos.write(data);
            fos.flush();
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            if (fos != null)
            {
                try
                {
                    fos.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static Context resolveContext(Object target)
    {
        try
        {
            Method m = target.getClass().getMethod("getContext");
            Object res = m.invoke(target);
            if (res instanceof Context)
            {
                return (Context) res;
            }
        }
        catch (Throwable ignored)
        {
        }
        try
        {
            Method m = target.getClass().getMethod("K");
            Object res = m.invoke(target);
            if (res instanceof Context)
            {
                return (Context) res;
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static String resolveChatUid(Object chatView)
    {
        try
        {
            Field[] fields = chatView.getClass().getDeclaredFields();
            for (int i = 0; i < fields.length; i = i + 1)
            {
                Field f = fields[i];
                String name = f.getName();
                if (f.getType() == String.class)
                {
                    if ("chatUid".equals(name) == true || "uid".equals(name) == true)
                    {
                        f.setAccessible(true);
                        Object val = f.get(chatView);
                        if (val instanceof String)
                        {
                            return (String) val;
                        }
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return "";
    }

    private static Context resolveDialogContext(Context context)
    {
        Activity activity = findActivity(context);
        if (activity != null)
        {
            return activity;
        }
        Activity current = ActivityResultBridge.getCurrentActivity();
        if (current != null)
        {
            return current;
        }
        return context;
    }

    private static Activity findActivity(Context context)
    {
        Context current = context;
        int depth = 0;
        while (current != null && depth < 16)
        {
            if ((current instanceof Activity) == true)
            {
                return (Activity) current;
            }
            if ((current instanceof ContextWrapper) == true)
            {
                Context base = ((ContextWrapper) current).getBaseContext();
                if (base != current)
                {
                    current = base;
                }
                else
                {
                    return null;
                }
            }
            else
            {
                return null;
            }
            depth = depth + 1;
        }
        return null;
    }

    private static void applyDialogWindowStyle(Dialog dialog, Context context, float widthRatio, float heightRatio)
    {
        Window window = dialog.getWindow();
        if (window == null)
        {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(0));
        WindowManager.LayoutParams params = window.getAttributes();
        params.dimAmount = 0.55f;
        params.flags = params.flags | WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        window.setAttributes(params);

        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int width = (int) (screenWidth * widthRatio);
        int height = WindowManager.LayoutParams.WRAP_CONTENT;
        if (heightRatio > 0.0f)
        {
            int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
            height = (int) (screenHeight * heightRatio);
        }
        window.setLayout(width, height);
    }

    private static View buildDivider(Context context, int color)
    {
        View divider = new View(context);
        divider.setBackgroundColor(color);
        divider.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1)));
        return divider;
    }

    private static GradientDrawable rounded(Context context, int color, int radiusDp, int strokeColor)
    {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0)
        {
            drawable.setStroke(dp(context, 1), strokeColor);
        }
        return drawable;
    }

    private static Drawable borderlessBackground(Context context)
    {
        try
        {
            TypedValue value = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true) == true && value.resourceId != 0)
            {
                return context.getDrawable(value.resourceId);
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static int withAlpha(int color, float alpha)
    {
        int a = (int) (alpha * 255.0f);
        int red = Color.red(color);
        int green = Color.green(color);
        int blue = Color.blue(color);
        return Color.argb(a, red, green, blue);
    }

    private static int dp(Context context, int value)
    {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    private static final class ManageDialogState
    {
        Context dialogCtx;
        Context appCtx;
        ThemePalette palette;
        TextView countBadge;
        TextView subtitleView;
        LinearLayout listContainer;
        LinearLayout actionBar;
        View actionBarDivider;
        LinearLayout normalControls;
        HorizontalScrollView selectionControls;
        TextView selectAllBtn;
        TextView deleteSelectedBtn;
        boolean selectionMode = false;
        final List<Long> currentIds = new ArrayList<Long>();
        final Set<Long> selectedIds = new LinkedHashSet<Long>();
        final List<ManageCardHolder> cardHolders = new ArrayList<ManageCardHolder>();
    }

    private static final class ManageCardHolder
    {
        long id;
        LinearLayout card;
        CheckBox checkBox;
    }

    private static final class ThemePalette
    {
        final int primary;
        final int secondary;
        final int accent;
        final int background;
        final int divider;
        final int card;

        ThemePalette(Context context)
        {
            this.primary = resolveAttrColor(context, android.R.attr.textColorPrimary, -15658735);
            this.secondary = resolveAttrColor(context, android.R.attr.textColorSecondary, -9079435);
            this.accent = resolveAttrColor(context, android.R.attr.colorAccent, -16750337);
            int bgFallback = resolveAttrColor(context, android.R.attr.colorBackground, -1);
            this.background = resolveAttrColor(context, android.R.attr.colorBackgroundFloating, bgFallback);
            this.divider = withAlpha(this.secondary, 0.16f);
            this.card = withAlpha(this.primary, 0.05f);
        }

        private static int resolveAttrColor(Context context, int attribute, int fallback)
        {
            TypedValue value = new TypedValue();
            if (context.getTheme().resolveAttribute(attribute, value, true) == true)
            {
                if (value.resourceId != 0)
                {
                    return context.getColor(value.resourceId);
                }
                return value.data;
            }
            return fallback;
        }
    }
}
