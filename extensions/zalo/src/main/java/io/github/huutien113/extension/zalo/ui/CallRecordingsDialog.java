package io.github.huutien113.extension.zalo.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.media.CallRecordingStore;
import io.github.huutien113.extension.zalo.settings.ActivityResultBridge;

public final class CallRecordingsDialog
{
    public static final int REQUEST_CODE_EXPORT = 3838;
    private static File pendingExport = null;
    private static List<File> pendingMultiExport = null;
    private static volatile boolean sInitialized = false;

    static
    {
        ensureInitialized();
    }

    private final Activity activity;
    private final LinearLayout listContainer;
    private final int colorPrimary;
    private final int colorSecondary;
    private final int colorAccent;
    private final int colorBackground;
    private final int colorDivider;
    private final int colorCard;
    private final List<File> currentFiles = new ArrayList<File>();
    private final Set<File> selectedFiles = new LinkedHashSet<File>();
    private final List<RowHolder> rowHolders = new ArrayList<RowHolder>();
    private boolean selectionMode = false;
    private Dialog dialog = null;
    private TextView countBadge = null;
    private LinearLayout actionBar = null;
    private View actionBarDivider = null;
    private TextView selectModeBtn = null;
    private HorizontalScrollView selectionControls = null;
    private TextView selectAllBtn = null;
    private TextView exportSelectedBtn = null;
    private TextView deleteSelectedBtn = null;
    private TextView cancelSelectionBtn = null;
    private MediaPlayer player = null;
    private File playingFile = null;
    private RowHolder playingRow = null;
    private boolean isSeeking = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable progressTick = new Runnable()
    {
        @Override
        public void run()
        {
            if (player == null || playingRow == null)
            {
                return;
            }
            try
            {
                int duration = player.getDuration();
                int position = player.getCurrentPosition();
                if (duration > 0 && isSeeking == false)
                {
                    playingRow.progress.setMax(duration);
                    playingRow.progress.setProgress(position);
                    playingRow.timeText.setText(formatMillis(position) + " / " + formatMillis(duration));
                }
                handler.postDelayed(this, 250L);
            }
            catch (Throwable ignored)
            {
            }
        }
    };

    private CallRecordingsDialog(Activity activity)
    {
        this.activity = activity;
        this.listContainer = new LinearLayout(activity);
        this.listContainer.setOrientation(LinearLayout.VERTICAL);
        this.colorPrimary = resolveColor(android.R.attr.textColorPrimary, -15658735);
        this.colorSecondary = resolveColor(android.R.attr.textColorSecondary, -9079435);
        this.colorAccent = resolveColor(android.R.attr.colorAccent, -16750337);
        int bgFallback = resolveColor(android.R.attr.colorBackground, -1);
        this.colorBackground = resolveColor(android.R.attr.colorBackgroundFloating, bgFallback);
        this.colorDivider = withAlpha(this.colorSecondary, 0.16f);
        this.colorCard = withAlpha(this.colorPrimary, 0.05f);
    }

    public static synchronized void ensureInitialized()
    {
        if (sInitialized == true)
        {
            return;
        }
        sInitialized = true;
        ActivityResultBridge.registerActivityResultHandler(new ActivityResultBridge.ActivityResultHandler()
        {
            @Override
            public boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data)
            {
                if (requestCode != REQUEST_CODE_EXPORT)
                {
                    return false;
                }
                if (activity != null)
                {
                    return handleActivityResult(activity, resultCode, data);
                }
                return true;
            }
        });
    }

    public static void openRecordingsDialog(Activity activity)
    {
        show(activity);
    }

    public static void show(Context context)
    {
        ensureInitialized();
        Activity activity = findActivity(context);
        if (activity == null)
        {
            activity = ActivityResultBridge.getCurrentActivity();
        }
        if (activity == null)
        {
            if (context != null)
            {
                String msg = "Không thể mở bản ghi âm ở đây";
                if (ZaloStrings.isEnglish(context) == true)
                {
                    msg = "Cannot open recordings here";
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        CallRecordingsDialog instance = new CallRecordingsDialog(activity);
        instance.showDialog();
    }

    public static boolean handleActivityResult(final Activity activity, int resultCode, Intent data)
    {
        final List<File> multi = pendingMultiExport;
        pendingMultiExport = null;
        final File single = pendingExport;
        pendingExport = null;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null)
        {
            return true;
        }
        if (multi != null && multi.isEmpty() == false)
        {
            final Uri treeUri = data.getData();
            new Thread(new Runnable()
            {
                @Override
                public void run()
                {
                    int exportedCount = 0;
                    int totalCount = multi.size();
                    try
                    {
                        ContentResolver resolver = activity.getContentResolver();
                        String treeDocId = DocumentsContract.getTreeDocumentId(treeUri);
                        Uri parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId);
                        byte[] buffer = new byte[16384];
                        for (int i = 0; i < multi.size(); i = i + 1)
                        {
                            File sourceFile = multi.get(i);
                            if (sourceFile == null || sourceFile.isFile() == false)
                            {
                                continue;
                            }
                            Uri destUri = DocumentsContract.createDocument(resolver, parentDocUri, "audio/x-wav", sourceFile.getName());
                            if (destUri == null)
                            {
                                continue;
                            }
                            InputStream input = null;
                            OutputStream output = null;
                            try
                            {
                                input = new FileInputStream(sourceFile);
                                output = resolver.openOutputStream(destUri);
                                if (output != null)
                                {
                                    int read = input.read(buffer);
                                    while (read > 0)
                                    {
                                        output.write(buffer, 0, read);
                                        read = input.read(buffer);
                                    }
                                    output.flush();
                                    exportedCount = exportedCount + 1;
                                }
                            }
                            catch (Throwable ignored)
                            {
                            }
                            finally
                            {
                                if (input != null)
                                {
                                    try
                                    {
                                        input.close();
                                    }
                                    catch (Throwable ignored)
                                    {
                                    }
                                }
                                if (output != null)
                                {
                                    try
                                    {
                                        output.close();
                                    }
                                    catch (Throwable ignored)
                                    {
                                    }
                                }
                            }
                        }
                    }
                    catch (Throwable ignored)
                    {
                    }
                    final int finalExported = exportedCount;
                    final int finalTotal = totalCount;
                    new Handler(Looper.getMainLooper()).post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            String msg;
                            if (ZaloStrings.isEnglish(activity) == true)
                            {
                                msg = "Exported " + finalExported + "/" + finalTotal + " recordings";
                            }
                            else
                            {
                                msg = "Đã xuất " + finalExported + "/" + finalTotal + " bản ghi âm";
                            }
                            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }).start();
            return true;
        }
        if (single == null)
        {
            return true;
        }
        Uri uri = data.getData();
        InputStream input = null;
        OutputStream output = null;
        try
        {
            input = new FileInputStream(single);
            output = activity.getContentResolver().openOutputStream(uri);
            if (output == null)
            {
                throw new IOException("Cannot open export destination");
            }
            byte[] buffer = new byte[16384];
            int read = input.read(buffer);
            while (read > 0)
            {
                output.write(buffer, 0, read);
                read = input.read(buffer);
            }
            output.flush();
            String successMsg = "Đã xuất bản ghi âm";
            if (ZaloStrings.isEnglish(activity) == true)
            {
                successMsg = "Recording exported";
            }
            Toast.makeText(activity, successMsg, Toast.LENGTH_SHORT).show();
            return true;
        }
        catch (Throwable ignored)
        {
            String failMsg = "Xuất bản ghi âm thất bại";
            if (ZaloStrings.isEnglish(activity) == true)
            {
                failMsg = "Export failed";
            }
            Toast.makeText(activity, failMsg, Toast.LENGTH_SHORT).show();
            return true;
        }
        finally
        {
            if (input != null)
            {
                try
                {
                    input.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (output != null)
            {
                try
                {
                    output.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private void showDialog()
    {
        boolean english = ZaloStrings.isEnglish(this.activity);
        LinearLayout root = new LinearLayout(this.activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(rounded(this.colorBackground, dp(24), withAlpha(this.colorPrimary, 0.08f)));
        root.setClipToOutline(true);
        root.addView(buildHeader(english));
        root.addView(buildDivider());
        root.addView(buildActionBar(english));
        this.actionBarDivider = buildDivider();
        root.addView(this.actionBarDivider);

        ScrollView scroll = new ScrollView(this.activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(12), dp(8), dp(12), dp(8));
        scroll.addView(this.listContainer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));

        root.addView(buildDivider());
        root.addView(buildFooter(english));

        this.dialog = new Dialog(this.activity);
        this.dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        this.dialog.setContentView(root);
        this.dialog.setCanceledOnTouchOutside(true);
        this.dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
        {
            @Override
            public void onDismiss(DialogInterface d)
            {
                stopPlayback();
            }
        });
        this.dialog.show();

        Window window = this.dialog.getWindow();
        if (window != null)
        {
            window.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.55f;
            params.flags = params.flags | WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            window.setAttributes(params);

            int screenWidth = this.activity.getResources().getDisplayMetrics().widthPixels;
            int screenHeight = this.activity.getResources().getDisplayMetrics().heightPixels;
            int width = (int) (screenWidth * 0.92f);
            int height = (int) (screenHeight * 0.72f);
            window.setLayout(width, height);
        }
        refresh();
    }

    private View buildHeader(boolean english)
    {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout.setGravity(16);
        linearLayout.setPadding(dp(20), dp(18), dp(12), dp(14));

        LinearLayout titles = new LinearLayout(this.activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView title = new TextView(this.activity);
        if (english == true)
        {
            title.setText("Call recordings");
        }
        else
        {
            title.setText("Bản ghi âm cuộc gọi");
        }
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20.0f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(this.colorPrimary);
        titles.addView(title);

        TextView subtitle = new TextView(this.activity);
        if (english == true)
        {
            subtitle.setText("Stored privately in Zalo. No storage permission.");
        }
        else
        {
            subtitle.setText("Lưu riêng trong Zalo. Không cần quyền bộ nhớ.");
        }
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        subtitle.setTextColor(this.colorSecondary);
        subtitle.setPadding(0, dp(2), 0, 0);
        titles.addView(subtitle);
        linearLayout.addView(titles);

        this.countBadge = new TextView(this.activity);
        this.countBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        this.countBadge.setTypeface(Typeface.DEFAULT_BOLD);
        this.countBadge.setTextColor(Color.WHITE);
        this.countBadge.setGravity(17);
        this.countBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        this.countBadge.setBackground(rounded(this.colorAccent, dp(20), 0));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeParams.setMarginEnd(dp(2));
        linearLayout.addView(this.countBadge, badgeParams);

        TextView close = new TextView(this.activity);
        close.setText("✕");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.0f);
        close.setTextColor(this.colorSecondary);
        close.setGravity(17);
        close.setBackground(borderlessBackground());
        close.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dismiss();
            }
        });
        linearLayout.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));
        return linearLayout;
    }

    private View buildActionBar(boolean english)
    {
        this.actionBar = new LinearLayout(this.activity);
        this.actionBar.setOrientation(LinearLayout.HORIZONTAL);
        this.actionBar.setGravity(Gravity.CENTER_VERTICAL);
        this.actionBar.setPadding(dp(12), dp(8), dp(12), dp(8));

        String selectLabel = "Chọn bản ghi âm";
        if (english == true)
        {
            selectLabel = "Select recordings";
        }
        this.selectModeBtn = createToolbarButton(selectLabel, this.colorAccent, withAlpha(this.colorAccent, 0.12f));
        this.selectModeBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                stopPlayback();
                selectionMode = true;
                selectedFiles.clear();
                refresh();
            }
        });
        this.actionBar.addView(this.selectModeBtn);

        this.selectionControls = new HorizontalScrollView(this.activity);
        this.selectionControls.setHorizontalScrollBarEnabled(false);
        this.selectionControls.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout buttonsRow = new LinearLayout(this.activity);
        buttonsRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonsRow.setGravity(Gravity.CENTER_VERTICAL);

        String selectAllLabel = "Chọn tất cả";
        if (english == true)
        {
            selectAllLabel = "Select all";
        }
        this.selectAllBtn = createToolbarButton(selectAllLabel, this.colorAccent, withAlpha(this.colorAccent, 0.12f));
        this.selectAllBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                toggleSelectAll();
            }
        });
        buttonsRow.addView(this.selectAllBtn);

        this.exportSelectedBtn = createToolbarButton("", this.colorAccent, withAlpha(this.colorAccent, 0.12f));
        this.exportSelectedBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                exportSelected();
            }
        });
        buttonsRow.addView(this.exportSelectedBtn);

        this.deleteSelectedBtn = createToolbarButton("", 0xFFD32F2F, withAlpha(0xFFD32F2F, 0.12f));
        this.deleteSelectedBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirmDeleteSelected();
            }
        });
        buttonsRow.addView(this.deleteSelectedBtn);

        String cancelLabel = "Hủy";
        if (english == true)
        {
            cancelLabel = "Cancel";
        }
        this.cancelSelectionBtn = createToolbarButton(cancelLabel, this.colorSecondary, this.colorCard);
        this.cancelSelectionBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                selectionMode = false;
                selectedFiles.clear();
                refresh();
            }
        });
        buttonsRow.addView(this.cancelSelectionBtn);

        this.selectionControls.addView(buttonsRow);
        this.actionBar.addView(this.selectionControls);
        return this.actionBar;
    }

    private TextView createToolbarButton(String text, int textColor, int bgColor)
    {
        TextView btn = new TextView(this.activity);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(textColor);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(12), dp(7), dp(12), dp(7));
        btn.setBackground(rounded(bgColor, dp(12), 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        btn.setLayoutParams(lp);
        return btn;
    }

    private void updateSelectionBar()
    {
        if (this.actionBar == null || this.selectModeBtn == null || this.selectionControls == null)
        {
            return;
        }
        if (this.selectionMode == false)
        {
            this.selectModeBtn.setVisibility(View.VISIBLE);
            this.selectionControls.setVisibility(View.GONE);
            return;
        }
        this.selectModeBtn.setVisibility(View.GONE);
        this.selectionControls.setVisibility(View.VISIBLE);
        boolean english = ZaloStrings.isEnglish(this.activity);
        int count = this.selectedFiles.size();
        boolean allSelected = false;
        if (this.currentFiles.isEmpty() == false && count >= this.currentFiles.size())
        {
            allSelected = true;
        }
        if (allSelected == true)
        {
            if (english == true)
            {
                this.selectAllBtn.setText("Deselect all");
            }
            else
            {
                this.selectAllBtn.setText("Bỏ chọn tất cả");
            }
        }
        else
        {
            if (english == true)
            {
                this.selectAllBtn.setText("Select all");
            }
            else
            {
                this.selectAllBtn.setText("Chọn tất cả");
            }
        }
        if (english == true)
        {
            this.exportSelectedBtn.setText("Export (" + count + ")");
            this.deleteSelectedBtn.setText("Delete (" + count + ")");
        }
        else
        {
            this.exportSelectedBtn.setText("Xuất (" + count + ")");
            this.deleteSelectedBtn.setText("Xóa (" + count + ")");
        }
    }

    private void toggleSelectAll()
    {
        if (this.currentFiles.isEmpty() == true)
        {
            return;
        }
        if (this.selectedFiles.size() < this.currentFiles.size())
        {
            this.selectedFiles.clear();
            this.selectedFiles.addAll(this.currentFiles);
        }
        else
        {
            this.selectedFiles.clear();
        }
        for (int i = 0; i < this.rowHolders.size(); i = i + 1)
        {
            RowHolder holder = this.rowHolders.get(i);
            boolean checked = this.selectedFiles.contains(holder.file);
            if (holder.checkBox != null)
            {
                holder.checkBox.setChecked(checked);
            }
            applyCardSelectionStyle(holder);
        }
        updateSelectionBar();
    }

    private void toggleItemSelection(RowHolder holder)
    {
        if (this.selectionMode == false || holder == null || holder.file == null)
        {
            return;
        }
        if (this.selectedFiles.contains(holder.file) == true)
        {
            this.selectedFiles.remove(holder.file);
        }
        else
        {
            this.selectedFiles.add(holder.file);
        }
        if (holder.checkBox != null)
        {
            holder.checkBox.setChecked(this.selectedFiles.contains(holder.file));
        }
        applyCardSelectionStyle(holder);
        updateSelectionBar();
    }

    private void applyCardSelectionStyle(RowHolder holder)
    {
        if (holder == null || holder.card == null)
        {
            return;
        }
        if (this.selectionMode == true && this.selectedFiles.contains(holder.file) == true)
        {
            holder.card.setBackground(rounded(withAlpha(this.colorAccent, 0.14f), dp(16), this.colorAccent));
        }
        else
        {
            holder.card.setBackground(rounded(this.colorCard, dp(16), 0));
        }
    }

    private View buildFooter(boolean english)
    {
        LinearLayout footer = new LinearLayout(this.activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(16);
        footer.setPadding(dp(20), dp(8), dp(12), dp(12));

        TextView note = new TextView(this.activity);
        if (english == true)
        {
            note.setText("Files saved to Zalo private folder");
        }
        else
        {
            note.setText("Tệp lưu trong thư mục riêng của Zalo");
        }
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        note.setTextColor(this.colorSecondary);
        note.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        footer.addView(note);

        TextView done = new TextView(this.activity);
        if (english == true)
        {
            done.setText("Close");
        }
        else
        {
            done.setText("Đóng");
        }
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setTextColor(this.colorAccent);
        done.setPadding(dp(12), dp(8), dp(12), dp(8));
        done.setBackground(borderlessBackground());
        done.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dismiss();
            }
        });
        footer.addView(done);
        return footer;
    }

    private View buildDivider()
    {
        View divider = new View(this.activity);
        divider.setBackgroundColor(this.colorDivider);
        divider.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        return divider;
    }

    private void refresh()
    {
        stopPlayback();
        this.listContainer.removeAllViews();
        this.rowHolders.clear();
        List<File> files = CallRecordingStore.list(this.activity);
        this.currentFiles.clear();
        this.currentFiles.addAll(files);

        if (this.countBadge != null)
        {
            this.countBadge.setText(String.valueOf(files.size()));
        }
        if (files.isEmpty() == true)
        {
            this.selectionMode = false;
            this.selectedFiles.clear();
            if (this.actionBar != null)
            {
                this.actionBar.setVisibility(View.GONE);
            }
            if (this.actionBarDivider != null)
            {
                this.actionBarDivider.setVisibility(View.GONE);
            }
            this.listContainer.addView(createEmptyState(ZaloStrings.isEnglish(this.activity)));
            return;
        }
        if (this.actionBar != null)
        {
            this.actionBar.setVisibility(View.VISIBLE);
        }
        if (this.actionBarDivider != null)
        {
            this.actionBarDivider.setVisibility(View.VISIBLE);
        }
        List<File> stillPresent = new ArrayList<File>();
        Object[] selectedArr = this.selectedFiles.toArray();
        for (int i = 0; i < selectedArr.length; i = i + 1)
        {
            File selected = (File) selectedArr[i];
            if (files.contains(selected) == true)
            {
                stillPresent.add(selected);
            }
        }
        this.selectedFiles.clear();
        this.selectedFiles.addAll(stillPresent);
        updateSelectionBar();

        for (int i = 0; i < files.size(); i = i + 1)
        {
            File file = files.get(i);
            this.listContainer.addView(createRow(file));
        }
    }

    private View createEmptyState(boolean english)
    {
        LinearLayout empty = new LinearLayout(this.activity);
        empty.setOrientation(LinearLayout.VERTICAL);
        empty.setGravity(17);
        empty.setPadding(dp(24), dp(24), dp(24), dp(24));
        empty.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        ImageView icon = new ImageView(this.activity);
        icon.setImageResource(android.R.drawable.ic_btn_speak_now);
        icon.setColorFilter(this.colorSecondary);
        icon.setAlpha(0.4f);
        empty.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

        TextView title = new TextView(this.activity);
        if (english == true)
        {
            title.setText("No recordings yet");
        }
        else
        {
            title.setText("Chưa có bản ghi âm");
        }
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(this.colorPrimary);
        title.setGravity(17);
        title.setPadding(0, dp(14), 0, 0);
        empty.addView(title);

        TextView hint = new TextView(this.activity);
        if (english == true)
        {
            hint.setText("Make or receive a call to start recording.");
        }
        else
        {
            hint.setText("Thực hiện hoặc nhận cuộc gọi để bắt đầu ghi âm.");
        }
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        hint.setTextColor(this.colorSecondary);
        hint.setGravity(17);
        hint.setPadding(0, dp(4), 0, 0);
        empty.addView(hint);
        return empty;
    }

    private View createRow(final File file)
    {
        boolean english = ZaloStrings.isEnglish(this.activity);
        final RowHolder holder = new RowHolder();
        holder.file = file;

        LinearLayout linearLayout = new LinearLayout(this.activity);
        holder.card = linearLayout;
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        linearLayout.setPadding(dp(12), dp(12), dp(8), dp(12));
        applyCardSelectionStyle(holder);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dp(8));
        linearLayout.setLayoutParams(cardParams);

        LinearLayout linearLayout2 = new LinearLayout(this.activity);
        linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout2.setGravity(16);

        CheckBox checkBox = new CheckBox(this.activity);
        holder.checkBox = checkBox;
        checkBox.setButtonTintList(ColorStateList.valueOf(this.colorAccent));
        checkBox.setClickable(false);
        checkBox.setFocusable(false);
        LinearLayout.LayoutParams cbParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbParams.setMarginEnd(dp(6));
        checkBox.setLayoutParams(cbParams);
        if (this.selectionMode == true)
        {
            checkBox.setVisibility(View.VISIBLE);
            checkBox.setChecked(this.selectedFiles.contains(file));
        }
        else
        {
            checkBox.setVisibility(View.GONE);
        }
        linearLayout2.addView(checkBox);

        FrameLayout play = new FrameLayout(this.activity);
        int[] gradientColors = new int[2];
        gradientColors[0] = this.colorAccent;
        gradientColors[1] = lighten(this.colorAccent, 0.22f);
        GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradientColors);
        circle.setShape(GradientDrawable.OVAL);
        play.setBackground(new RippleDrawable(ColorStateList.valueOf(872415231), circle, null));

        holder.playIcon = new ImageView(this.activity);
        holder.playIcon.setImageResource(android.R.drawable.ic_media_play);
        holder.playIcon.setColorFilter(Color.WHITE);
        play.addView(holder.playIcon, new FrameLayout.LayoutParams(dp(16), dp(16), 17));
        play.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                togglePlayback(holder);
            }
        });
        linearLayout2.addView(play, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout info = new LinearLayout(this.activity);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        infoParams.setMargins(dp(12), 0, dp(8), 0);
        info.setLayoutParams(infoParams);

        TextView title = new TextView(this.activity);
        title.setText(CallRecordingStore.displayTitle(file));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(this.colorPrimary);
        info.addView(title);

        TextView meta = new TextView(this.activity);
        meta.setText(CallRecordingStore.displayMeta(file));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        meta.setTextColor(this.colorSecondary);
        meta.setPadding(0, dp(2), 0, 0);
        info.addView(meta);
        linearLayout2.addView(info);

        String exportDesc = "Xuất";
        if (english == true)
        {
            exportDesc = "Export";
        }
        ImageButton exportBtn = actionButton(android.R.drawable.ic_menu_share, exportDesc);
        exportBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                export(file);
            }
        });

        String deleteDesc = "Xóa";
        if (english == true)
        {
            deleteDesc = "Delete";
        }
        ImageButton deleteBtn = actionButton(android.R.drawable.ic_menu_delete, deleteDesc);
        deleteBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirmDelete(file);
            }
        });

        if (this.selectionMode == true)
        {
            exportBtn.setVisibility(View.GONE);
            deleteBtn.setVisibility(View.GONE);
            linearLayout.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    toggleItemSelection(holder);
                }
            });
        }
        else
        {
            exportBtn.setVisibility(View.VISIBLE);
            deleteBtn.setVisibility(View.VISIBLE);
        }

        linearLayout2.addView(exportBtn);
        linearLayout2.addView(deleteBtn);
        linearLayout.addView(linearLayout2);

        holder.playbackBar = new LinearLayout(this.activity);
        holder.playbackBar.setOrientation(LinearLayout.HORIZONTAL);
        holder.playbackBar.setGravity(Gravity.CENTER_VERTICAL);
        holder.playbackBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barParams.setMargins(0, dp(8), dp(4), 0);

        TextView rewindBtn = seekChipButton("-5s");
        rewindBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                seekBy(-5000);
            }
        });
        holder.playbackBar.addView(rewindBtn);

        holder.progress = new SeekBar(this.activity);
        holder.progress.setMax(100);
        holder.progress.setProgressTintList(ColorStateList.valueOf(this.colorAccent));
        holder.progress.setThumbTintList(ColorStateList.valueOf(this.colorAccent));
        holder.progress.setProgressBackgroundTintList(ColorStateList.valueOf(withAlpha(this.colorPrimary, 0.15f)));
        holder.progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progressValue, boolean fromUser)
            {
                if (fromUser == true && holder.timeText != null)
                {
                    holder.timeText.setText(formatMillis(progressValue) + " / " + formatMillis(seekBar.getMax()));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar)
            {
                isSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar)
            {
                isSeeking = false;
                if (player != null && holder.file.equals(playingFile) == true)
                {
                    int targetPos = seekBar.getProgress();
                    player.seekTo(targetPos);
                    if (holder.timeText != null)
                    {
                        holder.timeText.setText(formatMillis(targetPos) + " / " + formatMillis(seekBar.getMax()));
                    }
                }
            }
        });
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        holder.playbackBar.addView(holder.progress, progressParams);

        TextView forwardBtn = seekChipButton("+5s");
        forwardBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                seekBy(5000);
            }
        });
        holder.playbackBar.addView(forwardBtn);

        holder.timeText = new TextView(this.activity);
        holder.timeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        holder.timeText.setTextColor(this.colorSecondary);
        holder.timeText.setPadding(dp(6), 0, 0, 0);
        holder.timeText.setText("00:00 / 00:00");
        holder.playbackBar.addView(holder.timeText);

        linearLayout.addView(holder.playbackBar, barParams);

        this.rowHolders.add(holder);
        return linearLayout;
    }

    private ImageButton actionButton(int drawable, String description)
    {
        ImageButton button = new ImageButton(this.activity);
        button.setImageResource(drawable);
        button.setColorFilter(this.colorSecondary);
        button.setBackground(borderlessBackground());
        button.setContentDescription(description);
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(36), dp(36));
        params.setMarginStart(dp(2));
        button.setLayoutParams(params);
        return button;
    }

    private void togglePlayback(RowHolder holder)
    {
        if (this.player != null && holder.file.equals(this.playingFile) == true)
        {
            stopPlayback();
            return;
        }
        stopPlayback();
        try
        {
            MediaPlayer next = new MediaPlayer();
            next.setDataSource(holder.file.getAbsolutePath());
            next.setOnCompletionListener(new MediaPlayer.OnCompletionListener()
            {
                @Override
                public void onCompletion(MediaPlayer mp)
                {
                    stopPlayback();
                }
            });
            next.prepare();
            next.start();
            this.player = next;
            this.playingFile = holder.file;
            this.playingRow = holder;
            holder.playIcon.setImageResource(android.R.drawable.ic_media_pause);
            int maxDuration = 1;
            if (next.getDuration() > 1)
            {
                maxDuration = next.getDuration();
            }
            holder.progress.setMax(maxDuration);
            holder.progress.setProgress(0);
            holder.timeText.setText("00:00 / " + formatMillis(maxDuration));
            holder.playbackBar.setVisibility(View.VISIBLE);
            this.isSeeking = false;
            this.handler.post(this.progressTick);
        }
        catch (Throwable ignored)
        {
            stopPlayback();
            String err = "Không thể phát bản ghi âm này";
            if (ZaloStrings.isEnglish(this.activity) == true)
            {
                err = "Cannot play this recording";
            }
            Toast.makeText(this.activity, err, Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPlayback()
    {
        this.handler.removeCallbacks(this.progressTick);
        if (this.player != null)
        {
            if (this.player.isPlaying() == true)
            {
                this.player.stop();
            }
            try
            {
                this.player.release();
            }
            catch (Throwable ignored)
            {
            }
            this.player = null;
        }
        if (this.playingRow != null)
        {
            this.playingRow.playIcon.setImageResource(android.R.drawable.ic_media_play);
            this.playingRow.progress.setProgress(0);
            this.playingRow.timeText.setText("00:00 / 00:00");
            this.playingRow.playbackBar.setVisibility(View.GONE);
            this.playingRow = null;
        }
        this.isSeeking = false;
        this.playingFile = null;
    }

    private TextView seekChipButton(String label)
    {
        TextView btn = new TextView(this.activity);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        btn.setTextColor(this.colorAccent);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(6), dp(4), dp(6), dp(4));
        btn.setBackground(borderlessBackground());
        return btn;
    }

    private void seekBy(int deltaMs)
    {
        if (this.player == null || this.playingRow == null)
        {
            return;
        }
        try
        {
            int duration = this.player.getDuration();
            int current = this.player.getCurrentPosition();
            int target = current + deltaMs;
            if (target < 0)
            {
                target = 0;
            }
            if (duration > 0 && target > duration)
            {
                target = duration;
            }
            this.player.seekTo(target);
            this.playingRow.progress.setProgress(target);
            this.playingRow.timeText.setText(formatMillis(target) + " / " + formatMillis(duration));
        }
        catch (Throwable ignored)
        {
        }
    }

    private String formatMillis(int ms)
    {
        int clamped = ms;
        if (clamped < 0)
        {
            clamped = 0;
        }
        int totalSeconds = clamped / 1000;
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        String minStr = String.valueOf(minutes);
        if (minutes < 10)
        {
            minStr = "0" + minStr;
        }
        String secStr = String.valueOf(seconds);
        if (seconds < 10)
        {
            secStr = "0" + secStr;
        }
        return minStr + ":" + secStr;
    }

    private void exportSelected()
    {
        if (this.selectedFiles.isEmpty() == true)
        {
            String msg = "Chưa chọn bản ghi âm nào";
            if (ZaloStrings.isEnglish(this.activity) == true)
            {
                msg = "No recordings selected";
            }
            Toast.makeText(this.activity, msg, Toast.LENGTH_SHORT).show();
            return;
        }
        List<File> filesToExport = new ArrayList<File>(this.selectedFiles);
        if (filesToExport.size() == 1)
        {
            export(filesToExport.get(0));
            return;
        }
        exportMultiple(filesToExport);
    }

    private void exportMultiple(List<File> files)
    {
        pendingExport = null;
        pendingMultiExport = new ArrayList<File>(files);
        try
        {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            this.activity.startActivityForResult(intent, REQUEST_CODE_EXPORT);
        }
        catch (Throwable ignored)
        {
            pendingMultiExport = null;
            String fail = "Xuất bản ghi âm thất bại";
            if (ZaloStrings.isEnglish(this.activity) == true)
            {
                fail = "Export failed";
            }
            Toast.makeText(this.activity, fail, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDeleteSelected()
    {
        final boolean english = ZaloStrings.isEnglish(this.activity);
        if (this.selectedFiles.isEmpty() == true)
        {
            String msg = "Chưa chọn bản ghi âm nào";
            if (english == true)
            {
                msg = "No recordings selected";
            }
            Toast.makeText(this.activity, msg, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<File> targets = new ArrayList<File>(this.selectedFiles);
        int count = targets.size();
        String title = "Xóa bản ghi âm?";
        String message = "Xóa " + count + " bản ghi âm đã chọn?";
        String cancel = "Hủy";
        String delete = "Xóa";
        if (english == true)
        {
            title = "Delete recordings?";
            message = "Delete " + count + " selected recordings?";
            cancel = "Cancel";
            delete = "Delete";
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this.activity);
        builder.setTitle(title);
        builder.setMessage(message);
        builder.setNegativeButton(cancel, null);
        builder.setPositiveButton(delete, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                if (playingFile != null && targets.contains(playingFile) == true)
                {
                    stopPlayback();
                }
                int deletedCount = 0;
                for (int i = 0; i < targets.size(); i = i + 1)
                {
                    File target = targets.get(i);
                    if (target != null && target.delete() == true)
                    {
                        deletedCount = deletedCount + 1;
                    }
                }
                selectionMode = false;
                selectedFiles.clear();
                String okMsg;
                if (english == true)
                {
                    okMsg = "Deleted " + deletedCount + " recordings";
                }
                else
                {
                    okMsg = "Đã xóa " + deletedCount + " bản ghi âm";
                }
                Toast.makeText(activity, okMsg, Toast.LENGTH_SHORT).show();
                refresh();
            }
        });
        builder.show();
    }

    private void confirmDelete(final File file)
    {
        final boolean english = ZaloStrings.isEnglish(this.activity);
        String title = "Xóa bản ghi âm?";
        String cancel = "Hủy";
        String delete = "Xóa";
        if (english == true)
        {
            title = "Delete recording?";
            cancel = "Cancel";
            delete = "Delete";
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this.activity);
        builder.setTitle(title);
        builder.setMessage(file.getName());
        builder.setNegativeButton(cancel, null);
        builder.setPositiveButton(delete, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                if (file.equals(playingFile) == true)
                {
                    stopPlayback();
                }
                boolean deleted = file.delete();
                if (deleted == true)
                {
                    String ok = "Đã xóa bản ghi âm";
                    if (english == true)
                    {
                        ok = "Recording deleted";
                    }
                    Toast.makeText(activity, ok, Toast.LENGTH_SHORT).show();
                    refresh();
                    return;
                }
                String fail = "Không thể xóa bản ghi âm";
                if (english == true)
                {
                    fail = "Cannot delete recording";
                }
                Toast.makeText(activity, fail, Toast.LENGTH_SHORT).show();
            }
        });
        builder.show();
    }

    private void export(File file)
    {
        pendingMultiExport = null;
        pendingExport = file;
        try
        {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/x-wav");
            intent.putExtra(Intent.EXTRA_TITLE, file.getName());
            this.activity.startActivityForResult(intent, REQUEST_CODE_EXPORT);
        }
        catch (Throwable ignored)
        {
            pendingExport = null;
            String fail = "Xuất bản ghi âm thất bại";
            if (ZaloStrings.isEnglish(this.activity) == true)
            {
                fail = "Export failed";
            }
            Toast.makeText(this.activity, fail, Toast.LENGTH_SHORT).show();
        }
    }

    private void dismiss()
    {
        if (this.dialog != null)
        {
            try
            {
                this.dialog.dismiss();
            }
            catch (Throwable ignored)
            {
            }
            this.dialog = null;
        }
    }

    private int resolveColor(int attribute, int fallback)
    {
        TypedValue value = new TypedValue();
        if (this.activity.getTheme().resolveAttribute(attribute, value, true) == true)
        {
            if (value.resourceId != 0)
            {
                return this.activity.getColor(value.resourceId);
            }
            return value.data;
        }
        return fallback;
    }

    private GradientDrawable rounded(int color, int radius, int strokeColor)
    {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        if (strokeColor != 0)
        {
            drawable.setStroke(dp(1), strokeColor);
        }
        return drawable;
    }

    private Drawable borderlessBackground()
    {
        try
        {
            TypedValue value = new TypedValue();
            if (this.activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true) == true && value.resourceId != 0)
            {
                return this.activity.getDrawable(value.resourceId);
            }
            return null;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static int withAlpha(int color, float alpha)
    {
        int a = (int) (alpha * 255.0f);
        int red = Color.red(color);
        int green = Color.green(color);
        int blue = Color.blue(color);
        return Color.argb(a, red, green, blue);
    }

    private static int lighten(int color, float amount)
    {
        int r = (int) (Color.red(color) + ((255 - Color.red(color)) * amount));
        int g = (int) (Color.green(color) + ((255 - Color.green(color)) * amount));
        int b = (int) (Color.blue(color) + ((255 - Color.blue(color)) * amount));
        int red = Math.min(255, r);
        int green = Math.min(255, g);
        int blue = Math.min(255, b);
        return Color.rgb(red, green, blue);
    }

    private int dp(int value)
    {
        float density = this.activity.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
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

    private static final class RowHolder
    {
        File file;
        LinearLayout card;
        CheckBox checkBox;
        ImageView playIcon;
        LinearLayout playbackBar;
        SeekBar progress;
        TextView timeText;

        RowHolder()
        {
        }
    }
}
