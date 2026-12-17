package io.github.huutien113.extension.zalo.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;

public final class BackgroundManagerDialog
{
    private static final int THUMB_MAX_SIZE = 260;
    private static final int PREVIEW_MAX_SIZE = 1080;

    private static WeakReference<AlertDialog> activeDialogRef = null;
    private static WeakReference<Context> activeContextRef = null;
    private static LinearLayout activeGridContainer = null;
    private static TextView activeStatusView = null;
    private static final List<Bitmap> thumbnailBitmaps = new ArrayList<Bitmap>();
    private static int loadGeneration = 0;

    private BackgroundManagerDialog()
    {
    }

    public static void show(final Context context)
    {
        if (context == null)
        {
            return;
        }
        try
        {
            if (activeDialogRef != null)
            {
                AlertDialog existing = activeDialogRef.get();
                if (existing != null && existing.isShowing() == true)
                {
                    existing.dismiss();
                }
            }
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            int pad12 = dp(context, 12);
            root.setPadding(pad12, dp(context, 8), pad12, dp(context, 4));

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(context, 4), 0, dp(context, 4), dp(context, 8));

            TextView statusView = new TextView(context);
            statusView.setTextSize(13);
            statusView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            header.addView(statusView);

            TextView clearBtn = new TextView(context);
            clearBtn.setText(ZaloStrings.tr(context, "bgManagerBtnClearAll"));
            clearBtn.setTextSize(13);
            clearBtn.setTextColor(0xFFD32F2F);
            clearBtn.setPadding(dp(context, 8), dp(context, 4), dp(context, 4), dp(context, 4));
            clearBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    confirmClearAll(context);
                }
            });
            header.addView(clearBtn);
            root.addView(header);

            ScrollView scrollView = new ScrollView(context);
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            scrollView.setLayoutParams(scrollLp);

            LinearLayout gridContainer = new LinearLayout(context);
            gridContainer.setOrientation(LinearLayout.VERTICAL);
            scrollView.addView(gridContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(scrollView);

            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(ZaloStrings.tr(context, "manageBackgroundImagesTitle"));
            builder.setView(root);
            builder.setPositiveButton(ZaloStrings.tr(context, "bgManagerBtnAdd"), null);
            builder.setNeutralButton(ZaloStrings.tr(context, "bgManagerBtnRandom"), null);
            builder.setNegativeButton(ZaloStrings.tr(context, "bgManagerBtnClose"), null);

            final AlertDialog dialog = builder.create();
            activeDialogRef = new WeakReference<AlertDialog>(dialog);
            activeContextRef = new WeakReference<Context>(context);
            activeGridContainer = gridContainer;
            activeStatusView = statusView;

            dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(DialogInterface d)
                {
                    loadGeneration = loadGeneration + 1;
                    activeDialogRef = null;
                    activeContextRef = null;
                    activeGridContainer = null;
                    activeStatusView = null;
                    recycleThumbnails();
                }
            });

            populateContent(context);
            dialog.show();

            Button addButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            if (addButton != null)
            {
                addButton.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        CustomBackgroundHelper.openImagePicker(context);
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
                        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_BACKGROUND, "");
                        CustomBackgroundHelper.refreshBackground();
                        Toast.makeText(context, ZaloStrings.tr(context, "bgManagerRandomToast"), Toast.LENGTH_SHORT).show();
                        populateContent(context);
                    }
                });
            }
        }
        catch (Throwable ignored)
        {
        }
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
                    if (activeDialogRef == null || activeContextRef == null)
                    {
                        return;
                    }
                    AlertDialog dialog = activeDialogRef.get();
                    Context context = activeContextRef.get();
                    if (dialog == null || context == null || dialog.isShowing() == false)
                    {
                        return;
                    }
                    populateContent(context);
                }
            });
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void populateContent(final Context context)
    {
        if (activeGridContainer == null || activeStatusView == null)
        {
            return;
        }
        loadGeneration = loadGeneration + 1;
        final int currentGen = loadGeneration;
        activeGridContainer.removeAllViews();
        recycleThumbnails();

        List<File> files = CustomBackgroundHelper.listCustomImageFiles();
        String selectedName = ZaloConfig.getString(ZaloConfig.KEY_SELECTED_BACKGROUND, "");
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
            countText = "Saved " + files.size() + " background images";
        }
        else
        {
            countText = "Đã lưu " + files.size() + " ảnh nền";
        }
        String modeText;
        if (isFixedMode == true)
        {
            modeText = ZaloStrings.tr(context, "bgManagerModeFixed");
        }
        else
        {
            modeText = ZaloStrings.tr(context, "bgManagerModeRandom");
        }
        activeStatusView.setText(countText + "  •  " + modeText);

        if (files.isEmpty() == true)
        {
            TextView emptyView = new TextView(context);
            emptyView.setText(ZaloStrings.tr(context, "bgManagerEmpty"));
            emptyView.setGravity(Gravity.CENTER);
            emptyView.setPadding(dp(context, 16), dp(context, 36), dp(context, 16), dp(context, 36));
            activeGridContainer.addView(emptyView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }

        final Handler mainHandler = new Handler(Looper.getMainLooper());
        int cardHeight = dp(context, 160);
        int margin4 = dp(context, 4);

        for (int i = 0; i < files.size(); i = i + 2)
        {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            row.setLayoutParams(rowLp);

            for (int col = 0; col < 2; col = col + 1)
            {
                int idx = i + col;
                if (idx >= files.size())
                {
                    View spacer = new View(context);
                    LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(0, cardHeight, 1.0f);
                    spacerLp.setMargins(margin4, margin4, margin4, margin4);
                    row.addView(spacer, spacerLp);
                    continue;
                }

                final File file = files.get(idx);
                boolean isSelected = false;
                if (selectedName != null && file.getName().equals(selectedName) == true)
                {
                    isSelected = true;
                }

                FrameLayout card = new FrameLayout(context);
                LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, cardHeight, 1.0f);
                cardLp.setMargins(margin4, margin4, margin4, margin4);
                card.setLayoutParams(cardLp);
                card.setBackgroundColor(0xFF222222);

                final ImageView imageView = new ImageView(context);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                card.addView(imageView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                if (isSelected == true)
                {
                    View borderView = new View(context);
                    GradientDrawable borderDrawable = new GradientDrawable();
                    borderDrawable.setColor(Color.TRANSPARENT);
                    borderDrawable.setStroke(dp(context, 3), 0xFF0068FF);
                    borderView.setBackground(borderDrawable);
                    card.addView(borderView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                    TextView badge = new TextView(context);
                    badge.setText(ZaloStrings.tr(context, "bgManagerBadgeActive"));
                    badge.setTextColor(Color.WHITE);
                    badge.setTextSize(11);
                    badge.setBackgroundColor(0xCC0068FF);
                    badge.setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2));
                    FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    badgeLp.gravity = Gravity.TOP | Gravity.START;
                    badgeLp.setMargins(dp(context, 4), dp(context, 4), 0, 0);
                    card.addView(badge, badgeLp);
                }

                card.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        showItemActions(context, file);
                    }
                });

                row.addView(card);

                new Thread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        final Bitmap thumb = CustomBackgroundHelper.decodeBitmapWithMaxSize(file, THUMB_MAX_SIZE);
                        if (thumb == null)
                        {
                            return;
                        }
                        mainHandler.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                if (currentGen != loadGeneration || activeDialogRef == null)
                                {
                                    thumb.recycle();
                                    return;
                                }
                                AlertDialog dlg = activeDialogRef.get();
                                if (dlg == null || dlg.isShowing() == false)
                                {
                                    thumb.recycle();
                                    return;
                                }
                                imageView.setImageBitmap(thumb);
                                thumbnailBitmaps.add(thumb);
                            }
                        });
                    }
                }).start();
            }

            activeGridContainer.addView(row);
        }
    }

    private static void showItemActions(final Context context, final File file)
    {
        try
        {
            String[] actions = new String[]
            {
                ZaloStrings.tr(context, "bgManagerActionSetFixed"),
                ZaloStrings.tr(context, "bgManagerActionPreview"),
                ZaloStrings.tr(context, "bgManagerActionDelete")
            };
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(file.getName());
            builder.setItems(actions, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    if (which == 0)
                    {
                        ZaloConfig.setString(ZaloConfig.KEY_SELECTED_BACKGROUND, file.getName());
                        CustomBackgroundHelper.refreshBackground();
                        Toast.makeText(context, ZaloStrings.tr(context, "bgManagerSelectedToast"), Toast.LENGTH_SHORT).show();
                        populateContent(context);
                    }
                    else if (which == 1)
                    {
                        showFullPreview(context, file);
                    }
                    else if (which == 2)
                    {
                        CustomBackgroundHelper.deleteCustomImage(file);
                        Toast.makeText(context, ZaloStrings.tr(context, "bgManagerDeletedToast"), Toast.LENGTH_SHORT).show();
                        populateContent(context);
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

    private static void showFullPreview(final Context context, final File file)
    {
        try
        {
            FrameLayout container = new FrameLayout(context);
            int pad8 = dp(context, 8);
            container.setPadding(pad8, pad8, pad8, pad8);

            final ImageView previewImage = new ImageView(context);
            previewImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            previewImage.setAdjustViewBounds(true);
            container.addView(previewImage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 420)));

            final Bitmap[] holder = new Bitmap[1];
            final boolean[] dismissed = new boolean[1];

            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(file.getName());
            builder.setView(container);
            builder.setNegativeButton(ZaloStrings.tr(context, "bgManagerBtnClose"), null);
            final AlertDialog previewDialog = builder.create();
            previewDialog.setOnDismissListener(new DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(DialogInterface d)
                {
                    dismissed[0] = true;
                    if (holder[0] != null && holder[0].isRecycled() == false)
                    {
                        holder[0].recycle();
                        holder[0] = null;
                    }
                }
            });
            previewDialog.show();

            final Handler mainHandler = new Handler(Looper.getMainLooper());
            new Thread(new Runnable()
            {
                @Override
                public void run()
                {
                    final Bitmap full = CustomBackgroundHelper.decodeBitmapWithMaxSize(file, PREVIEW_MAX_SIZE);
                    if (full == null)
                    {
                        return;
                    }
                    mainHandler.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            if (dismissed[0] == true || previewDialog.isShowing() == false)
                            {
                                full.recycle();
                                return;
                            }
                            holder[0] = full;
                            previewImage.setImageBitmap(full);
                        }
                    });
                }
            }).start();
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void confirmClearAll(final Context context)
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setMessage(ZaloStrings.tr(context, "bgManagerClearConfirm"));
            builder.setPositiveButton(ZaloStrings.tr(context, "bgManagerBtnClearAll"), new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    CustomBackgroundHelper.clearAllImages(context);
                    populateContent(context);
                }
            });
            builder.setNegativeButton(ZaloStrings.tr(context, "cancel"), null);
            builder.show();
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void recycleThumbnails()
    {
        for (int i = 0; i < thumbnailBitmaps.size(); i = i + 1)
        {
            Bitmap bmp = thumbnailBitmaps.get(i);
            if (bmp != null && bmp.isRecycled() == false)
            {
                bmp.recycle();
            }
        }
        thumbnailBitmaps.clear();
    }

    private static int dp(Context context, int value)
    {
        return (int) (value * context.getResources().getDisplayMetrics().density);
    }
}
