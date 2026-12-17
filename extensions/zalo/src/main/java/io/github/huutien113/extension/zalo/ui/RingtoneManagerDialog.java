package io.github.huutien113.extension.zalo.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.media.AudioTrimmer;
import io.github.huutien113.extension.zalo.media.CustomRingtoneHelper;

public final class RingtoneManagerDialog
{
    private static WeakReference<RingtoneManagerDialog> activeInstanceRef = null;

    private final Context context;
    private final LinearLayout listContainer;
    private final TextView statusView;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private AlertDialog dialog = null;
    private MediaPlayer player = null;
    private File playingFile = null;
    private RowHolder playingRow = null;
    private boolean isSeeking = false;

    private MediaPlayer trimPlayer = null;
    private int trimPlayEndMs = 0;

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

    private RingtoneManagerDialog(Context context)
    {
        this.context = context;
        this.listContainer = new LinearLayout(context);
        this.listContainer.setOrientation(LinearLayout.VERTICAL);
        this.statusView = new TextView(context);
        this.statusView.setTextSize(13);
    }

    public static void show(Context context)
    {
        if (context == null)
        {
            return;
        }
        Context target = context;
        Activity activity = findActivity(context);
        if (activity != null)
        {
            target = activity;
        }
        if (activeInstanceRef != null)
        {
            RingtoneManagerDialog prev = activeInstanceRef.get();
            if (prev != null && prev.dialog != null && prev.dialog.isShowing() == true)
            {
                prev.stopPlayback();
                prev.dialog.dismiss();
            }
        }
        RingtoneManagerDialog instance = new RingtoneManagerDialog(target);
        activeInstanceRef = new WeakReference<RingtoneManagerDialog>(instance);
        instance.showDialog();
    }

    public static void refreshIfShowing()
    {
        try
        {
            new Handler(Looper.getMainLooper()).post(new Runnable()
            {
                @Override
                public void run()
                {
                    if (activeInstanceRef == null)
                    {
                        return;
                    }
                    RingtoneManagerDialog instance = activeInstanceRef.get();
                    if (instance == null || instance.dialog == null || instance.dialog.isShowing() == false)
                    {
                        return;
                    }
                    instance.populateContent();
                }
            });
        }
        catch (Throwable ignored)
        {
        }
    }

    private void showDialog()
    {
        try
        {
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            int pad12 = dp(12);
            root.setPadding(pad12, dp(8), pad12, dp(4));

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(4), 0, dp(4), dp(8));

            statusView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            header.addView(statusView);

            TextView clearBtn = new TextView(context);
            clearBtn.setText(ZaloStrings.tr(context, "bgManagerBtnClearAll"));
            clearBtn.setTextSize(13);
            clearBtn.setTextColor(0xFFD32F2F);
            clearBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
            clearBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    confirmClearAll();
                }
            });
            header.addView(clearBtn);
            root.addView(header);

            ScrollView scrollView = new ScrollView(context);
            scrollView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380), 1.0f));
            scrollView.addView(listContainer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(scrollView);

            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(ZaloStrings.tr(context, "manageRingtoneFilesTitle"));
            builder.setView(root);
            builder.setPositiveButton(ZaloStrings.tr(context, "ringtoneManagerBtnAdd"), null);
            builder.setNeutralButton(ZaloStrings.tr(context, "bgManagerBtnRandom"), null);
            builder.setNegativeButton(ZaloStrings.tr(context, "bgManagerBtnClose"), null);

            dialog = builder.create();
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(DialogInterface d)
                {
                    stopPlayback();
                    stopTrimPlayback();
                    activeInstanceRef = null;
                }
            });

            populateContent();
            dialog.show();

            Button addButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            if (addButton != null)
            {
                addButton.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        CustomRingtoneHelper.openRingtonePicker(context);
                    }
                });
            }

            Button randomButton = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
            if (randomButton != null)
            {
                randomButton.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_RINGTONE, "");
                        Toast.makeText(context, ZaloStrings.tr(context, "ringtoneManagerRandomToast"), Toast.LENGTH_SHORT).show();
                        populateContent();
                    }
                });
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private void populateContent()
    {
        stopPlayback();
        listContainer.removeAllViews();

        List<File> files = CustomRingtoneHelper.listCustomRingtoneFiles();
        String selectedName = ZaloConfig.getString(ZaloConfig.KEY_SELECTED_RINGTONE, "");
        boolean isFixedMode = false;
        if (selectedName != null && selectedName.isEmpty() == false)
        {
            for (int i = 0; i < files.size(); i = i + 1)
            {
                File f = files.get(i);
                if (f.getName().equals(selectedName) == true)
                {
                    isFixedMode = true;
                    break;
                }
            }
        }

        String countText;
        if (ZaloStrings.isEnglish(context) == true)
        {
            countText = "Saved " + files.size() + " ringtone files";
        }
        else
        {
            countText = "Đã lưu " + files.size() + " tệp nhạc chuông";
        }
        String modeText;
        if (isFixedMode == true)
        {
            modeText = ZaloStrings.tr(context, "ringtoneManagerModeFixed");
        }
        else
        {
            modeText = ZaloStrings.tr(context, "bgManagerModeRandom");
        }
        statusView.setText(countText + "  •  " + modeText);

        if (files.isEmpty() == true)
        {
            TextView emptyView = new TextView(context);
            emptyView.setText(ZaloStrings.tr(context, "ringtoneManagerEmpty"));
            emptyView.setGravity(Gravity.CENTER);
            emptyView.setPadding(dp(16), dp(36), dp(16), dp(36));
            listContainer.addView(emptyView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }

        for (int i = 0; i < files.size(); i = i + 1)
        {
            final File file = files.get(i);
            boolean isSelected = false;
            if (selectedName != null && file.getName().equals(selectedName) == true)
            {
                isSelected = true;
            }
            listContainer.addView(createRowView(file, isSelected));
        }
    }

    private View createRowView(final File file, boolean isSelected)
    {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, dp(4), 0, dp(4));
        card.setLayoutParams(cardLp);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(10));
        cardBg.setColor(0x14888888);
        if (isSelected == true)
        {
            cardBg.setStroke(dp(2), 0xFF0068FF);
        }
        card.setBackground(cardBg);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        final RowHolder holder = new RowHolder();
        holder.file = file;

        ImageView playIcon = new ImageView(context);
        playIcon.setImageResource(android.R.drawable.ic_media_play);
        playIcon.setColorFilter(0xFF0068FF);
        playIcon.setPadding(dp(4), dp(4), dp(8), dp(4));
        playIcon.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                togglePlayback(holder);
            }
        });
        holder.playIcon = playIcon;
        topRow.addView(playIcon, new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout infoCol = new LinearLayout(context);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        infoCol.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                showItemActions(file);
            }
        });

        TextView nameView = new TextView(context);
        nameView.setText(file.getName());
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        nameView.setTypeface(Typeface.DEFAULT_BOLD);
        nameView.setSingleLine(true);
        infoCol.addView(nameView);

        TextView metaView = new TextView(context);
        int durationMs = getAudioDurationMs(file);
        String meta = formatSize(file.length());
        if (durationMs > 0)
        {
            meta = formatMillis(durationMs) + "  •  " + meta;
        }
        if (isSelected == true)
        {
            meta = "[" + ZaloStrings.tr(context, "bgManagerBadgeActive") + "]  " + meta;
        }
        metaView.setText(meta);
        metaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        infoCol.addView(metaView);

        topRow.addView(infoCol);

        TextView menuBtn = new TextView(context);
        menuBtn.setText("⋮");
        menuBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        menuBtn.setTypeface(Typeface.DEFAULT_BOLD);
        menuBtn.setGravity(Gravity.CENTER);
        menuBtn.setPadding(dp(10), dp(4), dp(8), dp(4));
        menuBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                showItemActions(file);
            }
        });
        topRow.addView(menuBtn);
        card.addView(topRow);

        LinearLayout playbackBar = new LinearLayout(context);
        playbackBar.setOrientation(LinearLayout.VERTICAL);
        playbackBar.setVisibility(View.GONE);
        playbackBar.setPadding(0, dp(6), 0, 0);

        SeekBar progress = new SeekBar(context);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser)
            {
                if (fromUser == true && player != null && holder == playingRow)
                {
                    holder.timeText.setText(formatMillis(value) + " / " + formatMillis(seekBar.getMax()));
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
                if (player != null && holder == playingRow)
                {
                    try
                    {
                        player.seekTo(seekBar.getProgress());
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            }
        });
        playbackBar.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout controlsRow = new LinearLayout(context);
        controlsRow.setOrientation(LinearLayout.HORIZONTAL);
        controlsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView back5 = seekChip("-5s");
        back5.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                seekBy(-5000);
            }
        });
        controlsRow.addView(back5);

        TextView fwd5 = seekChip("+5s");
        fwd5.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                seekBy(5000);
            }
        });
        controlsRow.addView(fwd5);

        TextView timeText = new TextView(context);
        timeText.setText("00:00 / 00:00");
        timeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        timeText.setGravity(Gravity.END);
        timeText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        controlsRow.addView(timeText);

        playbackBar.addView(controlsRow);
        card.addView(playbackBar);

        holder.playbackBar = playbackBar;
        holder.progress = progress;
        holder.timeText = timeText;
        return card;
    }

    private void showItemActions(final File file)
    {
        try
        {
            String[] actions = new String[]
            {
                ZaloStrings.tr(context, "ringtoneManagerActionSetFixed"),
                ZaloStrings.tr(context, "ringtoneManagerActionTrim"),
                ZaloStrings.tr(context, "ringtoneManagerActionRename"),
                ZaloStrings.tr(context, "ringtoneManagerActionDelete")
            };
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(file.getName());
            builder.setItems(actions, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface d, int which)
                {
                    if (which == 0)
                    {
                        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_RINGTONE, file.getName());
                        Toast.makeText(context, ZaloStrings.tr(context, "ringtoneManagerSelectedToast"), Toast.LENGTH_SHORT).show();
                        populateContent();
                    }
                    else if (which == 1)
                    {
                        stopPlayback();
                        showTrimDialog(file);
                    }
                    else if (which == 2)
                    {
                        showRenameDialog(file);
                    }
                    else if (which == 3)
                    {
                        CustomRingtoneHelper.deleteCustomRingtone(file);
                        Toast.makeText(context, ZaloStrings.tr(context, "ringtoneManagerDeletedToast"), Toast.LENGTH_SHORT).show();
                        populateContent();
                    }
                }
            });
            builder.setNegativeButton(ZaloStrings.tr(context, "bgManagerBtnClose"), null);
            builder.show();
        }
        catch (Throwable ignored)
        {
        }
    }

    private void showRenameDialog(final File file)
    {
        String fullName = file.getName();
        int dot = fullName.lastIndexOf('.');
        String baseName = fullName;
        String ext = "";
        if (dot > 0)
        {
            baseName = fullName.substring(0, dot);
            ext = fullName.substring(dot);
        }
        final String finalExt = ext;
        final EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(baseName);
        input.setSelection(baseName.length());

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(ZaloStrings.tr(context, "ringtoneRenameTitle"));
        builder.setView(input);
        builder.setPositiveButton(ZaloStrings.tr(context, "save"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                String raw = input.getText().toString().trim().replaceAll("[\\\\/:*?\"<>|]", "_");
                if (raw.isEmpty() == true)
                {
                    Toast.makeText(context, ZaloStrings.tr(context, "ringtoneRenameFailed"), Toast.LENGTH_SHORT).show();
                    return;
                }
                File target = new File(file.getParentFile(), raw + finalExt);
                if (target.exists() == true)
                {
                    Toast.makeText(context, ZaloStrings.tr(context, "ringtoneRenameFailed"), Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean wasSelected = file.getName().equals(ZaloConfig.getString(ZaloConfig.KEY_SELECTED_RINGTONE, ""));
                if (file.renameTo(target) == true)
                {
                    if (wasSelected == true)
                    {
                        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_RINGTONE, target.getName());
                    }
                    Toast.makeText(context, ZaloStrings.tr(context, "ringtoneRenameSuccess"), Toast.LENGTH_SHORT).show();
                    populateContent();
                }
                else
                {
                    Toast.makeText(context, ZaloStrings.tr(context, "ringtoneRenameFailed"), Toast.LENGTH_SHORT).show();
                }
            }
        });
        builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
        builder.show();
    }

    private void showTrimDialog(final File file)
    {
        final int totalMs = getAudioDurationMs(file);
        if (totalMs <= 1000)
        {
            Toast.makeText(context, ZaloStrings.tr(context, "ringtoneTrimTooShort"), Toast.LENGTH_SHORT).show();
            return;
        }

        final int[] range = new int[] { 0, totalMs };

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(8));

        final TextView rangeLabel = new TextView(context);
        rangeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        rangeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        rangeLabel.setText(ZaloStrings.trFormat(context, "ringtoneTrimRange", formatMillis(range[0]), formatMillis(range[1])));
        root.addView(rangeLabel);

        final TextView startLabel = new TextView(context);
        startLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        startLabel.setPadding(0, dp(10), 0, dp(2));
        startLabel.setText(ZaloStrings.trFormat(context, "ringtoneTrimStart", formatMillis(range[0])));
        root.addView(startLabel);

        final SeekBar startSeek = new SeekBar(context);
        startSeek.setMax(totalMs);
        startSeek.setProgress(0);
        root.addView(startSeek);

        LinearLayout startFineRow = new LinearLayout(context);
        startFineRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView startMinus = seekChip("-1s");
        TextView startPlus = seekChip("+1s");
        startFineRow.addView(startMinus);
        startFineRow.addView(startPlus);
        root.addView(startFineRow);

        final TextView endLabel = new TextView(context);
        endLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        endLabel.setPadding(0, dp(10), 0, dp(2));
        endLabel.setText(ZaloStrings.trFormat(context, "ringtoneTrimEnd", formatMillis(range[1])));
        root.addView(endLabel);

        final SeekBar endSeek = new SeekBar(context);
        endSeek.setMax(totalMs);
        endSeek.setProgress(totalMs);
        root.addView(endSeek);

        LinearLayout endFineRow = new LinearLayout(context);
        endFineRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView endMinus = seekChip("-1s");
        TextView endPlus = seekChip("+1s");
        endFineRow.addView(endMinus);
        endFineRow.addView(endPlus);
        root.addView(endFineRow);

        final Button previewBtn = new Button(context);
        previewBtn.setText(ZaloStrings.tr(context, "ringtoneTrimPreview"));
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        previewLp.setMargins(0, dp(12), 0, 0);
        root.addView(previewBtn, previewLp);

        final Runnable updateLabels = new Runnable()
        {
            @Override
            public void run()
            {
                startLabel.setText(ZaloStrings.trFormat(context, "ringtoneTrimStart", formatMillis(range[0])));
                endLabel.setText(ZaloStrings.trFormat(context, "ringtoneTrimEnd", formatMillis(range[1])));
                rangeLabel.setText(ZaloStrings.trFormat(context, "ringtoneTrimRange", formatMillis(range[0]), formatMillis(range[1])));
            }
        };

        startSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser)
            {
                if (fromUser == false)
                {
                    return;
                }
                int clamped = value;
                if (clamped >= range[1] - 500)
                {
                    clamped = range[1] - 500;
                    if (clamped < 0)
                    {
                        clamped = 0;
                    }
                    seekBar.setProgress(clamped);
                }
                range[0] = clamped;
                updateLabels.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar)
            {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar)
            {
            }
        });

        endSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser)
            {
                if (fromUser == false)
                {
                    return;
                }
                int clamped = value;
                if (clamped <= range[0] + 500)
                {
                    clamped = range[0] + 500;
                    if (clamped > totalMs)
                    {
                        clamped = totalMs;
                    }
                    seekBar.setProgress(clamped);
                }
                range[1] = clamped;
                updateLabels.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar)
            {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar)
            {
            }
        });

        startMinus.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                int next = range[0] - 1000;
                if (next < 0)
                {
                    next = 0;
                }
                range[0] = next;
                startSeek.setProgress(next);
                updateLabels.run();
            }
        });
        startPlus.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                int next = range[0] + 1000;
                if (next > range[1] - 500)
                {
                    next = range[1] - 500;
                }
                if (next < 0)
                {
                    next = 0;
                }
                range[0] = next;
                startSeek.setProgress(next);
                updateLabels.run();
            }
        });
        endMinus.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                int next = range[1] - 1000;
                if (next < range[0] + 500)
                {
                    next = range[0] + 500;
                }
                if (next > totalMs)
                {
                    next = totalMs;
                }
                range[1] = next;
                endSeek.setProgress(next);
                updateLabels.run();
            }
        });
        endPlus.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                int next = range[1] + 1000;
                if (next > totalMs)
                {
                    next = totalMs;
                }
                range[1] = next;
                endSeek.setProgress(next);
                updateLabels.run();
            }
        });

        previewBtn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (trimPlayer != null)
                {
                    stopTrimPlayback();
                    previewBtn.setText(ZaloStrings.tr(context, "ringtoneTrimPreview"));
                    return;
                }
                startTrimPlayback(file, range[0], range[1], previewBtn);
            }
        });

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(ZaloStrings.tr(context, "ringtoneTrimTitle"));
        builder.setView(root);
        builder.setPositiveButton(ZaloStrings.tr(context, "ringtoneTrimSaveAndSet"), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                stopTrimPlayback();
                executeTrim(file, range[0], range[1]);
            }
        });
        builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
        AlertDialog trimDialog = builder.create();
        trimDialog.setOnDismissListener(new DialogInterface.OnDismissListener()
        {
            @Override
            public void onDismiss(DialogInterface d)
            {
                stopTrimPlayback();
            }
        });
        trimDialog.show();
    }

    private void startTrimPlayback(File file, int startMs, int endMs, final Button previewBtn)
    {
        stopTrimPlayback();
        try
        {
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(file.getAbsolutePath());
            mp.prepare();
            mp.seekTo(startMs);
            mp.start();
            trimPlayer = mp;
            trimPlayEndMs = endMs;
            previewBtn.setText(ZaloStrings.tr(context, "ringtoneTrimStopPreview"));
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener()
            {
                @Override
                public void onCompletion(MediaPlayer p)
                {
                    stopTrimPlayback();
                    previewBtn.setText(ZaloStrings.tr(context, "ringtoneTrimPreview"));
                }
            });
            handler.postDelayed(new Runnable()
            {
                @Override
                public void run()
                {
                    if (trimPlayer == null)
                    {
                        return;
                    }
                    try
                    {
                        if (trimPlayer.getCurrentPosition() >= trimPlayEndMs)
                        {
                            stopTrimPlayback();
                            previewBtn.setText(ZaloStrings.tr(context, "ringtoneTrimPreview"));
                            return;
                        }
                        handler.postDelayed(this, 100L);
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            }, 100L);
        }
        catch (Throwable ignored)
        {
            stopTrimPlayback();
        }
    }

    private void stopTrimPlayback()
    {
        if (trimPlayer != null)
        {
            try
            {
                if (trimPlayer.isPlaying() == true)
                {
                    trimPlayer.stop();
                }
            }
            catch (Throwable ignored)
            {
            }
            try
            {
                trimPlayer.release();
            }
            catch (Throwable ignored)
            {
            }
            trimPlayer = null;
        }
    }

    private void executeTrim(final File sourceFile, final int startMs, final int endMs)
    {
        File dir = CustomRingtoneHelper.getCustomRingtoneDir(context);
        if (dir == null)
        {
            return;
        }
        String baseName = sourceFile.getName();
        int dot = baseName.lastIndexOf('.');
        if (dot > 0)
        {
            baseName = baseName.substring(0, dot);
        }
        if (baseName.length() > 24)
        {
            baseName = baseName.substring(0, 24);
        }
        final File outFile = new File(dir, baseName + "_cut_" + System.currentTimeMillis() + ".wav");
        Toast.makeText(context, ZaloStrings.tr(context, "ringtoneTrimWorking"), Toast.LENGTH_SHORT).show();

        new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                final boolean ok = AudioTrimmer.trimToWav(sourceFile, outFile, startMs, endMs);
                handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (ok == true)
                        {
                            ZaloConfig.setString(ZaloConfig.KEY_SELECTED_RINGTONE, outFile.getName());
                            Toast.makeText(context, ZaloStrings.tr(context, "ringtoneTrimSuccess"), Toast.LENGTH_SHORT).show();
                            populateContent();
                        }
                        else
                        {
                            Toast.makeText(context, ZaloStrings.tr(context, "ringtoneTrimFailed"), Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void togglePlayback(RowHolder holder)
    {
        if (player != null && holder.file.equals(playingFile) == true)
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
            player = next;
            playingFile = holder.file;
            playingRow = holder;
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
            isSeeking = false;
            handler.post(progressTick);
        }
        catch (Throwable ignored)
        {
            stopPlayback();
            Toast.makeText(context, ZaloStrings.tr(context, "ringtonePlayError"), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPlayback()
    {
        handler.removeCallbacks(progressTick);
        if (player != null)
        {
            try
            {
                if (player.isPlaying() == true)
                {
                    player.stop();
                }
            }
            catch (Throwable ignored)
            {
            }
            try
            {
                player.release();
            }
            catch (Throwable ignored)
            {
            }
            player = null;
        }
        if (playingRow != null)
        {
            playingRow.playIcon.setImageResource(android.R.drawable.ic_media_play);
            playingRow.progress.setProgress(0);
            playingRow.timeText.setText("00:00 / 00:00");
            playingRow.playbackBar.setVisibility(View.GONE);
            playingRow = null;
        }
        isSeeking = false;
        playingFile = null;
    }

    private void seekBy(int deltaMs)
    {
        if (player == null || playingRow == null)
        {
            return;
        }
        try
        {
            int duration = player.getDuration();
            int current = player.getCurrentPosition();
            int target = current + deltaMs;
            if (target < 0)
            {
                target = 0;
            }
            if (duration > 0 && target > duration)
            {
                target = duration;
            }
            player.seekTo(target);
            playingRow.progress.setProgress(target);
            playingRow.timeText.setText(formatMillis(target) + " / " + formatMillis(duration));
        }
        catch (Throwable ignored)
        {
        }
    }

    private void confirmClearAll()
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setMessage(ZaloStrings.tr(context, "ringtoneManagerClearConfirm"));
            builder.setPositiveButton(ZaloStrings.tr(context, "bgManagerBtnClearAll"), new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface d, int which)
                {
                    CustomRingtoneHelper.clearAllRingtones(context);
                    populateContent();
                }
            });
            builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
            builder.show();
        }
        catch (Throwable ignored)
        {
        }
    }

    private TextView seekChip(String label)
    {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setTextColor(0xFF0068FF);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(8), dp(4), dp(8), dp(4));
        return btn;
    }

    private static int getAudioDurationMs(File file)
    {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try
        {
            retriever.setDataSource(file.getAbsolutePath());
            String durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (durStr != null)
            {
                return Integer.parseInt(durStr);
            }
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
        return 0;
    }

    private static String formatMillis(int ms)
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

    private static String formatSize(long bytes)
    {
        if (bytes < 1024L)
        {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0)
        {
            return String.format(Locale.US, "%.1f KB", Double.valueOf(kb));
        }
        double mb = kb / 1024.0;
        return String.format(Locale.US, "%.2f MB", Double.valueOf(mb));
    }

    private static Activity findActivity(Context context)
    {
        Context ctx = context;
        int depth = 0;
        while (ctx != null && depth < 16)
        {
            if ((ctx instanceof Activity) == true)
            {
                return (Activity) ctx;
            }
            if ((ctx instanceof ContextWrapper) == true)
            {
                Context base = ((ContextWrapper) ctx).getBaseContext();
                if (base != ctx)
                {
                    ctx = base;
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

    private int dp(int value)
    {
        return (int) (value * context.getResources().getDisplayMetrics().density);
    }

    private static final class RowHolder
    {
        File file;
        ImageView playIcon;
        LinearLayout playbackBar;
        SeekBar progress;
        TextView timeText;
    }
}
