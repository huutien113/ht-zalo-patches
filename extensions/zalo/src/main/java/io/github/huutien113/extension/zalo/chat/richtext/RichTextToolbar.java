package io.github.huutien113.extension.zalo.chat.richtext;

import android.os.Build;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.huutien113.extension.zalo.chat.richtext.RichTextRun.Kind;
import io.github.huutien113.extension.zalo.ZaloConfig;

/**
 * Formatting toolbar UI of the "Rich text formatting" patch, in Zalo's chat input bar.
 *
 * <p>Hooks: {@link #onRightFunctions} at the end of {@code ChatInputBar.setupLayoutRightFunctions}
 * puts the "Aa" button first in the right-functions group (more / mic / image), so it hides with
 * them while the input has text. {@link #onInputBarCreated} at the end of the input bar constructor
 * adds the toolbar row at the bottom of the bar, directly under the input row, and gives the input
 * row a matching bottom margin while the toolbar is open. The composer's own selection popup (cut /
 * copy / paste) opens above the selected text, so it no longer covers the toolbar. Popovers (size,
 * color) are PopupWindows above the toolbar, over the input row.
 */
public final class RichTextToolbar {
    private RichTextToolbar() { }

    private static final String TAG = "RichTextToolbar";
    private static final int CONTROLLER_KEY = 0x7E4E5A21;
    private static final String TOGGLE_TAG = "ht_rich_text_aa";


    private static final int ROW_HEIGHT_DP = 40;
    private static final int BUTTON_WIDTH_DP = 40;
    private static final int BUTTON_HEIGHT_DP = 36;
    private static final int ICON_DP = 20;
    private static final long OPEN_MS = 200;
    private static final long CLOSE_MS = 160;
    private static final long POPOVER_OPEN_MS = 180;
    private static final long POPOVER_CLOSE_MS = 120;
    /** A tap on the open popover's own button right after the outside touch closed it must not reopen it. */
    private static final long REOPEN_GUARD_MS = 400;

    private static final int POPOVER_SIZE = 1;
    private static final int POPOVER_COLOR = 2;

    private static final int[] SIZE_PRESETS = {
        13, RichTextStyle.NORMAL_SIZE, 14, 15, 16, 17, 18, 19, 20
    };

    // ---- Hooks ----

    /** Hook: end of the ChatInputBar constructor (all child views exist). */
    public static void onInputBarCreated(FrameLayout bar) {
        try {
            if (bar == null) {
                RichTextLog.logW(TAG, RichTextLog.UI + "input bar: skipped (bar is null)");
                return;
            }
            if (!RichTextSend.isEnabled()) {
                RichTextLog.logI(TAG, RichTextLog.UI + "input bar: skipped (feature disabled)");
                return;
            }
            Controller controller = Controller.of(bar, true);
            if (controller != null) controller.install();
        } catch (RuntimeException | LinkageError failure) {
            RichTextLog.logSwallowedOnce(TAG, "formatting toolbar setup failed", failure);
        }
    }

    /** Hook: end of ChatInputBar.setupLayoutRightFunctions, after Zalo refilled {@code functions}. */
    public static void onRightFunctions(FrameLayout bar, LinearLayout functions) {
        try {
            String skip = bar == null ? "bar is null" : functions == null ? "functions group is null"
                : !RichTextSend.isEnabled() ? "feature disabled" : null;
            // Zalo refills the group often: log the skip reason only when it changes.
            if (RIGHT_FUNCTIONS.changed(skip == null ? "ok" : skip) && skip != null) {
                RichTextLog.logI(TAG, RichTextLog.UI + "Aa: skipped (" + skip + ")");
            }
            if (skip != null) {
                // Turned off after the bar was built: drop the Aa button and fold the toolbar away.
                Controller existing = bar == null || functions == null ? null : Controller.of(bar, false);
                if (existing != null) existing.onFeatureDisabled();
                return;
            }
            Controller controller = Controller.of(bar, true);
            if (controller != null) controller.placeToggle(functions);
        } catch (RuntimeException | LinkageError failure) {
            RichTextLog.logSwallowedOnce(TAG, "Aa button setup failed", failure);
        }
    }

    /**
     * Binds an always-open formatting toolbar to any {@code edit} outside the chat input bar (the conversation
     * notes editor). {@code bar} is a wrap-content FrameLayout that holds {@code inputRow}, a placeholder child
     * of height 0 with margin layout params: the toolbar row is added behind it and grows the bar by moving the
     * placeholder's bottom margin, so put the bar right under the EditText. There is no Aa button, the
     * "Rich text formatting" toggle in Nezumi's Settings does not apply, and the open state is not saved.
     * Returns the editor (for {@link RichTextEditor#applyRuns}), or null when the toolbar could not be set up.
     */
    public static RichTextEditor attach(FrameLayout bar, ViewGroup inputRow, EditText edit) {
        try {
            if (bar == null || inputRow == null || edit == null || inputRow.getParent() != bar) {
                RichTextLog.logW(TAG, RichTextLog.UI + "standalone toolbar: skipped (bad views)");
                return null;
            }
            Controller controller = new Controller(bar, inputRow, edit, true);
            bar.setTag(CONTROLLER_KEY, controller);
            controller.composerSource = "standalone EditText";
            controller.install();
            return controller.editor;
        } catch (RuntimeException | LinkageError failure) {
            RichTextLog.logSwallowedOnce(TAG, "standalone toolbar setup failed", failure);
            return null;
        }
    }

    private static final RichTextLog.Latch RIGHT_FUNCTIONS = new RichTextLog.Latch();
    /** Both hooks look the composer up again while it is missing: sampled. */
    private static final RichTextLog.Sampler NO_COMPOSER = new RichTextLog.Sampler();

    // ---- Controller ----

    private static final class Controller implements RichTextEditor.Listener {
        private final FrameLayout bar;
        private final ViewGroup inputRow;
        private final EditText edit;
        /** Bound by {@link #attach}: always open, independent of the chat composer's toggle. */
        private final boolean standalone;
        private final Context context;
        private final float density;
        private final boolean dark;
        private final boolean vietnamese;
        private final int accent;
        private final int accentFill;
        private final int iconColor;
        private final int dividerColor;
        private final int separatorColor;
        private final int textColor;
        private final int popoverColor;
        private final int rowHeight;

        private RichTextEditor editor;
        private FrameLayout host;
        private ToggleButton toggle;
        private ToolButton bold;
        private ToolButton italic;
        private ToolButton underline;
        private ToolButton strike;
        private ToolButton size;
        private TextView scaleButton;
        private ToolButton color;
        private ToolButton bullets;
        private ToolButton numbers;
        private ToolButton outdent;
        private ToolButton indent;
        private boolean installed;
        private boolean open;
        private int revealed;
        private ValueAnimator animator;
        private int animatorTarget = -1;

        private PopupWindow popover;
        private View popoverCard;
        private int popoverKind;
        private View popoverAnchor;
        private int guardKind;
        private long guardUntil;

        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::onGlobalLayout;
        /** How the composer was found (log only). */
        private String composerSource = "?";
        private final RichTextLog.Sampler placements = new RichTextLog.Sampler();
        private final RichTextLog.Latch visibility = new RichTextLog.Latch();

        static Controller of(FrameLayout bar, boolean create) {
            Object existing = bar.getTag(CONTROLLER_KEY);
            if (existing instanceof Controller) return (Controller) existing;
            if (!create) return null;
            EditText edit = findComposer(bar);
            if (edit == null || !(edit.getParent() instanceof ViewGroup)) {
                if (NO_COMPOSER.next()) {
                    RichTextLog.logW(TAG, RichTextLog.UI + "input bar: skipped (composer EditText not found"
                        + " in the input bar" + (edit != null ? ", it has no parent group" : "") + ") seen=" + NO_COMPOSER.count());
                }
                return null;
            }
            Controller controller = new Controller(bar, edit);
            bar.setTag(CONTROLLER_KEY, controller);
            int id = bar.getContext().getResources().getIdentifier("chatinput_text", "id", bar.getContext().getPackageName());
            controller.composerSource = id != 0 && edit.getId() == id ? "id chatinput_text" : "first EditText (id lookup failed)";
            return controller;
        }

        private static EditText findComposer(FrameLayout bar) {
            Context context = bar.getContext();
            int id = context.getResources().getIdentifier("chatinput_text", "id", context.getPackageName());
            View view = id == 0 ? null : bar.findViewById(id);
            if (view instanceof EditText) return (EditText) view;
            return firstEditText(bar);
        }

        private static EditText firstEditText(View view) {
            if (view instanceof EditText) return (EditText) view;
            if (!(view instanceof ViewGroup)) return null;
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                EditText found = firstEditText(group.getChildAt(index));
                if (found != null) return found;
            }
            return null;
        }

        private Controller(FrameLayout bar, EditText edit) {
            this(bar, (ViewGroup) edit.getParent(), edit, false);
        }

        private Controller(FrameLayout bar, ViewGroup inputRow, EditText edit, boolean standalone) {
            this.bar = bar;
            this.edit = edit;
            this.standalone = standalone;
            this.inputRow = inputRow;
            this.context = bar.getContext();
            this.density = context.getResources().getDisplayMetrics().density;
            this.dark = isDarkTheme(context);
            this.vietnamese = isVietnameseLocale(context);
            this.accent = accentColorForTheme(dark);
            this.accentFill = (accent & 0x00FFFFFF) | (dark ? 0x33000000 : 0x1F000000);
            this.iconColor = colorResource(context, "chat_bar_icon_color_statelist",
                attrColor(context, "icon_01", dark ? 0xFFB9BDC1 : 0xFF5A6981));
            this.dividerColor = attrColor(context, "divider_01", dark ? 0xFF3A3D41 : 0xFFE1E4E8);
            this.separatorColor = attrColor(context, "ChatSeparator", dividerColor);
            this.textColor = attrColor(context, "text_01", dark ? 0xFFE6E8EA : 0xFF081C36);
            this.popoverColor = dark ? 0xFF2B2D31 : 0xFFFFFFFF;
            this.rowHeight = dp(ROW_HEIGHT_DP);
            this.open = standalone || ZaloConfig.getBoolean(context, "rich_text_toolbar_open", false);
        }

        private int dp(float value) {
            return Math.round(value * density);
        }

        private String text(String vi, String en) {
            return vietnamese ? vi : en;
        }

        /** The "Rich text formatting" toggle for the chat input bar; a standalone toolbar is always on. */
        private boolean enabled() {
            return standalone || RichTextSend.isEnabled();
        }

        // ---- Aa button ----

        void placeToggle(LinearLayout functions) {
            if (toggle == null) {
                toggle = new ToggleButton(context, iconColor, accent);
                toggle.setTag(TOGGLE_TAG);
                String label = text("Định dạng văn bản", "Text formatting");
                toggle.setContentDescription(label);
                if (Build.VERSION.SDK_INT >= 26) toggle.setTooltipText(label);
                TypedValue ripple = new TypedValue();
                if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)) {
                    toggle.setBackgroundResource(ripple.resourceId);
                }
                toggle.setOnClickListener(view -> onToggleClicked());
            }
            if (!installed) {
                // The feature was off when the input bar was built: install now, outside Zalo's refill.
                bar.post(() -> {
                    try {
                        ensureInstalled("Aa placed");
                    } catch (RuntimeException failure) {
                        RichTextLog.logSwallowedOnce(TAG, "lazy toolbar setup failed", failure);
                    }
                });
            }
            toggle.setVisibility(View.VISIBLE);
            if (toggle.getParent() instanceof ViewGroup) ((ViewGroup) toggle.getParent()).removeView(toggle);
            int width = dimension("input_bar_button_width", functions.getChildCount() > 0
                && functions.getChildAt(0).getLayoutParams() != null ? functions.getChildAt(0).getLayoutParams().width : dp(48));
            ViewGroup.LayoutParams functionsParams = functions.getLayoutParams();
            int height = functionsParams != null && functionsParams.height > 0 ? functionsParams.height
                : dimension("min_height_input_row", dp(48));
            toggle.setPadding(dp(8), 0, dp(8), 0);
            toggle.setActive(open);
            functions.addView(toggle, 0, new LinearLayout.LayoutParams(width, height));
            if (placements.next()) {
                RichTextLog.logI(TAG, RichTextLog.UI + "Aa: added at 0 of " + functions.getChildCount()
                    + " size=" + width + "x" + height + " active=" + open + " placements=" + placements.count());
            }
        }

        private void onToggleClicked() {
            try {
                if (!enabled()) {
                    RichTextLog.logI(TAG, RichTextLog.UI + "Aa: tapped while the feature is off, hiding");
                    onFeatureDisabled();
                    return;
                }
                ensureInstalled("Aa tapped");
                setOpen(!open, true);
            } catch (RuntimeException failure) {
                RichTextLog.logSwallowedOnce(TAG, "Aa action failed", failure);
            }
        }

        /** Installs the toolbar if {@link #onInputBarCreated} skipped it because the feature was off then. */
        private void ensureInstalled(String reason) {
            if (installed || !enabled()) return;
            RichTextLog.logI(TAG, RichTextLog.UI + "input bar: lazy install (" + reason + ")");
            install();
        }

        /**
         * The feature was turned off while this bar exists: hide the Aa button and fold the toolbar
         * away. The saved open state is kept for when the feature is turned back on.
         */
        void onFeatureDisabled() {
            boolean wasShown = toggle != null && toggle.getVisibility() == View.VISIBLE;
            boolean wasRevealed = revealed > 0;
            if (toggle != null) {
                toggle.setVisibility(View.GONE);
                if (toggle.getParent() instanceof ViewGroup) ((ViewGroup) toggle.getParent()).removeView(toggle);
            }
            closePopover(false);
            sync(false);
            if (wasShown || wasRevealed) {
                RichTextLog.logI(TAG, RichTextLog.UI + "feature turned off: Aa removed, toolbar hidden"
                    + " installed=" + installed + " wasOpen=" + open);
            }
        }

        private int dimension(String name, int fallback) {
            Resources resources = context.getResources();
            int id = resources.getIdentifier(name, "dimen", context.getPackageName());
            if (id == 0) return fallback;
            try {
                return resources.getDimensionPixelSize(id);
            } catch (Resources.NotFoundException failure) {
                return fallback;
            }
        }

        // ---- Toolbar row ----

        void install() {
            if (installed) return;
            installed = true;
            editor = new RichTextEditor(edit, this);
            host = new FrameLayout(context);
            host.setClipChildren(true);
            host.setVisibility(View.GONE);
            // The row hangs from the host's top edge, so it unrolls downward from the input row.
            host.addView(buildRow(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight,
                Gravity.TOP));
            View border = new View(context);
            border.setBackgroundColor(separatorColor);
            border.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            host.addView(border, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1, Gravity.TOP));
            int index = bar.indexOfChild(inputRow);
            bar.addView(host, index < 0 ? bar.getChildCount() : index + 1,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM));
            bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View view) {
                    try {
                        view.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
                        sync(false);
                    } catch (RuntimeException failure) {
                        RichTextLog.logSwallowedOnce(TAG, "toolbar attach failed", failure);
                    }
                }

                @Override
                public void onViewDetachedFromWindow(View view) {
                    try {
                        view.getViewTreeObserver().removeOnGlobalLayoutListener(layoutListener);
                        closePopover(false);
                        if (animator != null) animator.cancel();
                    } catch (RuntimeException failure) {
                        RichTextLog.logSwallowedOnce(TAG, "toolbar detach failed", failure);
                    }
                }
            });
            if (bar.isAttachedToWindow()) bar.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
            sync(false);
            onStateChanged();
            RichTextLog.logI(TAG, RichTextLog.UI + "input bar: toolbar installed composer=" + composerSource
                + " inputRowIndex=" + index + "/" + bar.getChildCount() + " open=" + open + " attached=" + bar.isAttachedToWindow());
        }

        private View buildRow() {
            HorizontalScrollView scroll = new HorizontalScrollView(context);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setHorizontalFadingEdgeEnabled(true);
            scroll.setFadingEdgeLength(dp(24));
            scroll.setFillViewport(false);
            // The size popover follows its button while the row scrolls.
            scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
                if (popover != null && popover.isShowing()) positionPopover(false);
            });
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), 0, dp(4), 0);
            bold = addButton(row, RichTextIcons.BOLD, text("In đậm", "Bold"), () -> editor.toggleInline(Kind.BOLD));
            italic = addButton(row, RichTextIcons.ITALIC, text("In nghiêng", "Italic"), () -> editor.toggleInline(Kind.ITALIC));
            underline = addButton(row, RichTextIcons.UNDERLINE, text("Gạch chân", "Underline"),
                () -> editor.toggleInline(Kind.UNDERLINE));
            strike = addButton(row, RichTextIcons.STRIKE, text("Gạch ngang", "Strikethrough"),
                () -> editor.toggleInline(Kind.STRIKE));
            addSeparator(row);
            size = addButton(row, RichTextIcons.SIZE, text("Cỡ chữ", "Text size"), null);
            size.setOnClickListener(view -> togglePopover(POPOVER_SIZE, view));
            scaleButton = new TextView(context);
            scaleButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            scaleButton.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            scaleButton.setGravity(Gravity.CENTER);
            scaleButton.setSingleLine(true);
            scaleButton.setPadding(dp(8), 0, dp(8), 0);
            scaleButton.setContentDescription(text("Tỉ lệ cỡ chữ tin nhắn", "Message text scale"));
            scaleButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    try {
                        closePopover(false);
                        showScaleDialog();
                    } catch (RuntimeException failure) {
                        RichTextLog.logSwallowedOnce(TAG, "scale dialog open failed", failure);
                    }
                }
            });
            LinearLayout.LayoutParams scaleBtnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28));
            scaleBtnParams.leftMargin = dp(2);
            scaleBtnParams.rightMargin = dp(2);
            row.addView(scaleButton, scaleBtnParams);
            updateScaleButton();
            color = addButton(row, null, text("Màu chữ", "Text color"), null);
            color.setOnClickListener(view -> togglePopover(POPOVER_COLOR, view));
            addSeparator(row);
            bullets = addButton(row, RichTextIcons.LIST_BULLETED, text("Danh sách dấu đầu dòng", "Bulleted list"),
                () -> editor.toggleList(RichTextRun.LIST_BULLET));
            numbers = addButton(row, RichTextIcons.LIST_NUMBERED, text("Danh sách đánh số", "Numbered list"),
                () -> editor.toggleList(RichTextRun.LIST_NUMBERED));
            addSeparator(row);
            outdent = addButton(row, RichTextIcons.INDENT_DECREASE, text("Giảm thụt lề", "Decrease indent"),
                () -> editor.changeIndent(-1));
            indent = addButton(row, RichTextIcons.INDENT_INCREASE, text("Tăng thụt lề", "Increase indent"),
                () -> editor.changeIndent(1));
            addSeparator(row);
            addButton(row, RichTextIcons.CLEAR, text("Xóa định dạng", "Clear formatting"), editor::clearFormatting);
            scroll.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, rowHeight));
            return scroll;
        }

        private ToolButton addButton(LinearLayout row, String icon, String label, Runnable action) {
            ToolButton button = new ToolButton(context, icon, density, iconColor, accent, accentFill);
            button.setContentDescription(label);
            if (Build.VERSION.SDK_INT >= 26) button.setTooltipText(label);
            if (action != null) {
                button.setOnClickListener(view -> {
                    try {
                        closePopover(true);
                        action.run();
                    } catch (RuntimeException failure) {
                        RichTextLog.logSwallowedOnce(TAG, "formatting action failed", failure);
                    }
                });
            }
            row.addView(button, new LinearLayout.LayoutParams(dp(BUTTON_WIDTH_DP), dp(BUTTON_HEIGHT_DP)));
            return button;
        }

        private void addSeparator(LinearLayout row) {
            View separator = new View(context);
            separator.setBackgroundColor(dividerColor);
            separator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(20));
            params.leftMargin = dp(4);
            params.rightMargin = dp(4);
            row.addView(separator, params);
        }

        private void setOpen(boolean value, boolean animate) {
            RichTextLog.logI(TAG, RichTextLog.UI + "toolbar " + (value ? "opened" : "closed")
                + " inputRowVisible=" + (inputRow.getVisibility() == View.VISIBLE));
            open = value;
            if (standalone == false) ZaloConfig.setBoolean(context, "rich_text_toolbar_open", value);
            if (toggle != null) toggle.setActive(value);
            if (!value) closePopover(true);
            sync(animate);
        }

        private boolean shouldShow() {
            return installed && open && inputRow.getVisibility() == View.VISIBLE && enabled();
        }

        /** Moves the toolbar towards its open or closed height, animated or at once. */
        private void sync(boolean animate) {
            if (!installed) return;
            int target = shouldShow() ? rowHeight : 0;
            if (animator != null) {
                if (animatorTarget == target) return;
                animator.cancel();
            }
            if (revealed == target && (target > 0) == (host.getVisibility() == View.VISIBLE)) return;
            if (!animate || !bar.isAttachedToWindow() || bar.getWidth() == 0) {
                applyReveal(target);
                return;
            }
            int from = revealed;
            ValueAnimator next = ValueAnimator.ofInt(from, target);
            next.setDuration(target > from ? OPEN_MS : CLOSE_MS);
            next.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
            next.addUpdateListener(animation -> applyReveal((int) animation.getAnimatedValue()));
            next.addListener(new AnimatorListenerAdapter() {
                private boolean cancelled;

                @Override
                public void onAnimationCancel(Animator animation) {
                    cancelled = true;
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (animator == animation) {
                        animator = null;
                        animatorTarget = -1;
                    }
                    if (!cancelled) applyReveal(target);
                }
            });
            animator = next;
            animatorTarget = target;
            next.start();
        }

        /**
         * The toolbar shows {@code pixels} of its height under the input row; the input row's bottom
         * margin grows by the same amount so the bar's wrap-content height includes the toolbar.
         */
        private void applyReveal(int pixels) {
            revealed = Math.max(0, Math.min(rowHeight, pixels));
            host.setVisibility(revealed > 0 ? View.VISIBLE : View.GONE);
            host.setAlpha(rowHeight == 0 ? 1f : revealed / (float) rowHeight);
            ViewGroup.LayoutParams hostParams = host.getLayoutParams();
            if (hostParams.height != revealed) {
                hostParams.height = revealed;
                host.setLayoutParams(hostParams);
            }
            if (inputRow.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams rowParams = (ViewGroup.MarginLayoutParams) inputRow.getLayoutParams();
                if (rowParams.bottomMargin != revealed) {
                    rowParams.bottomMargin = revealed;
                    inputRow.setLayoutParams(rowParams);
                }
            }
        }

        private void onGlobalLayout() {
            try {
                // Zalo swaps the input row for other panels (photo quality, blocked notice): follow it.
                if (installed && animator == null) sync(false);
                if (popover != null && popover.isShowing() && !enabled()) closePopover(false);
                if (popover != null && popover.isShowing()) {
                    if (!host.isShown()) closePopover(false);
                    else positionPopover(false);
                }
                logVisibility();
            } catch (RuntimeException failure) {
                RichTextLog.logSwallowedOnce(TAG, "toolbar layout sync failed", failure);
            }
        }

        /**
         * Logs where the toolbar and the Aa button stand when that changes (not per layout pass):
         * the row follows the input row, which Zalo swaps out for photo / blocked panels, and Zalo
         * hides the right-functions group (with Aa) while the composer has text.
         */
        private void logVisibility() {
            if (!installed) return;
            String row = !open ? "closed" : !enabled() ? "hidden (feature disabled)"
                : inputRow.getVisibility() != View.VISIBLE ? "hidden (input row not visible)" : "open";
            String aa = toggle == null ? "none" : toggle.isShown() ? "shown" : "hidden";
            String state = "toolbar=" + row + " aa=" + aa;
            if (visibility.changed(state)) RichTextLog.logI(TAG, RichTextLog.UI + state);
        }

        @Override
        public void onStateChanged() {
            if (!installed || editor == null) return;
            RichTextEditor.State state = editor.state();
            bold.setActive(state.style.bold);
            italic.setActive(state.style.italic);
            underline.setActive(state.style.underline);
            strike.setActive(state.style.strike);
            size.setActive(popoverKind == POPOVER_SIZE || state.style.size != RichTextStyle.NORMAL_SIZE);
            color.setActive(popoverKind == POPOVER_COLOR);
            color.setColorBar(state.style.color == RichTextStyle.NO_COLOR ? edit.getCurrentTextColor()
                : 0xFF000000 | state.style.color);
            bullets.setActive(state.bulletList);
            numbers.setActive(state.numberedList);
            outdent.setEnabled(state.canOutdent);
            indent.setEnabled(state.canIndent);
            updateScaleButton();
            if (popover != null && popoverCard != null) updatePopoverSelection(state.style);
        }

        private void updateScaleButton() {
            if (scaleButton == null) {
                return;
            }
            int percent = RichTextSend.getTextScalePercent();
            scaleButton.setText(String.valueOf(percent) + "%");
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            if (percent != 100) {
                scaleButton.setTextColor(accent);
                bg.setColor(accentFill);
                bg.setStroke(Math.max(1, dp(1)), accent);
            } else {
                scaleButton.setTextColor(textColor);
                if (dark == true) {
                    bg.setColor(0xFF3A3D42);
                } else {
                    bg.setColor(0xFFEEF0F2);
                }
                bg.setStroke(0, 0);
            }
            scaleButton.setBackground(bg);
        }

        private void showScaleDialog() {
            final Dialog dialog = new Dialog(context);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }

            final int[] scaleState = new int[] { RichTextSend.getTextScalePercent() };
            final int[] presets = new int[] { 40, 70, 100, 150, 200, 300, 450, 600 };

            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(dp(20), dp(18), dp(20), dp(16));
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(popoverColor);
            cardBg.setCornerRadius(dp(16));
            if (dark == true) {
                cardBg.setStroke(Math.max(1, dp(1)), dividerColor);
            }
            container.setBackground(cardBg);

            TextView title = new TextView(context);
            title.setText(text("Tỉ lệ cỡ chữ tin nhắn", "Message text scale"));
            title.setTextColor(textColor);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            container.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView subtitle = new TextView(context);
            subtitle.setText(text(
                "Áp dụng toàn bộ tin nhắn khi gửi (tương thích Zalo gốc).",
                "Applies to the entire sent message (works on stock Zalo)."
            ));
            subtitle.setTextColor(iconColor);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subParams.topMargin = dp(4);
            subParams.bottomMargin = dp(12);
            container.addView(subtitle, subParams);

            FrameLayout previewBox = new FrameLayout(context);
            GradientDrawable previewBg = new GradientDrawable();
            previewBg.setCornerRadius(dp(12));
            if (dark == true) {
                previewBg.setColor(0xFF1E1F22);
            } else {
                previewBg.setColor(0xFFF3F4F6);
            }
            previewBox.setBackground(previewBg);
            LinearLayout.LayoutParams previewBoxParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(96));
            previewBoxParams.bottomMargin = dp(12);

            final TextView previewText = new TextView(context);
            previewText.setText("Aa Xin chào");
            previewText.setTextColor(textColor);
            previewText.setGravity(Gravity.CENTER);
            previewText.setSingleLine(true);
            previewBox.addView(previewText, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            container.addView(previewBox, previewBoxParams);

            final TextView valueLabel = new TextView(context);
            valueLabel.setTextColor(accent);
            valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            valueLabel.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            valueLabel.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            valueParams.bottomMargin = dp(4);
            container.addView(valueLabel, valueParams);

            final SeekBar seekBar = new SeekBar(context);
            seekBar.setMax(560);
            seekBar.setProgress(scaleState[0] - 40);
            if (Build.VERSION.SDK_INT >= 21) {
                ColorStateList tint = ColorStateList.valueOf(accent);
                seekBar.setProgressTintList(tint);
                seekBar.setThumbTintList(tint);
            }
            LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            seekParams.bottomMargin = dp(10);
            container.addView(seekBar, seekParams);

            final List<TextView> presetChips = new ArrayList<TextView>();
            final Runnable refreshUi = new Runnable() {
                @Override
                public void run() {
                    int pct = scaleState[0];
                    if (pct == 100) {
                        valueLabel.setText("100% (" + text("Mặc định", "Default") + ")");
                    } else {
                        valueLabel.setText(String.valueOf(pct) + "%");
                    }
                    float previewSp = 15f * ((float) pct / 100f);
                    if (previewSp < 8f) {
                        previewSp = 8f;
                    }
                    if (previewSp > 52f) {
                        previewSp = 52f;
                    }
                    previewText.setTextSize(TypedValue.COMPLEX_UNIT_SP, previewSp);
                    for (int i = 0; i < presetChips.size(); i = i + 1) {
                        TextView chip = presetChips.get(i);
                        boolean active = presets[i] == pct;
                        GradientDrawable chipBg = new GradientDrawable();
                        chipBg.setCornerRadius(dp(12));
                        if (active == true) {
                            chip.setTextColor(accent);
                            chipBg.setColor(accentFill);
                            chipBg.setStroke(Math.max(1, dp(1)), accent);
                        } else {
                            chip.setTextColor(textColor);
                            if (dark == true) {
                                chipBg.setColor(0xFF3A3D42);
                            } else {
                                chipBg.setColor(0xFFEEF0F2);
                            }
                        }
                        chip.setBackground(chipBg);
                    }
                }
            };

            HorizontalScrollView presetScroll = new HorizontalScrollView(context);
            presetScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout presetRow = new LinearLayout(context);
            presetRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < presets.length; i = i + 1) {
                final int presetVal = presets[i];
                TextView chip = new TextView(context);
                chip.setText(String.valueOf(presetVal) + "%");
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                chip.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(10), dp(6), dp(10), dp(6));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        scaleState[0] = presetVal;
                        seekBar.setProgress(presetVal - 40);
                        refreshUi.run();
                    }
                });
                LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    chipParams.leftMargin = dp(6);
                }
                presetRow.addView(chip, chipParams);
                presetChips.add(chip);
            }
            presetScroll.addView(presetRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams presetScrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            presetScrollParams.bottomMargin = dp(14);
            container.addView(presetScroll, presetScrollParams);

            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar barView, int progress, boolean fromUser) {
                    scaleState[0] = 40 + progress;
                    refreshUi.run();
                }

                @Override
                public void onStartTrackingTouch(SeekBar barView) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar barView) {
                }
            });

            refreshUi.run();

            LinearLayout buttonsRow = new LinearLayout(context);
            buttonsRow.setOrientation(LinearLayout.HORIZONTAL);
            buttonsRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

            TextView resetBtn = new TextView(context);
            resetBtn.setText(text("Đặt lại (100%)", "Reset (100%)"));
            resetBtn.setTextColor(textColor);
            resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            resetBtn.setGravity(Gravity.CENTER);
            resetBtn.setPadding(dp(14), dp(9), dp(14), dp(9));
            GradientDrawable resetBg = new GradientDrawable();
            resetBg.setCornerRadius(dp(10));
            if (dark == true) {
                resetBg.setColor(0xFF3A3D42);
            } else {
                resetBg.setColor(0xFFEEF0F2);
            }
            resetBtn.setBackground(resetBg);
            resetBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    RichTextSend.setTextScalePercent(100);
                    updateScaleButton();
                    dialog.dismiss();
                }
            });
            LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            resetParams.rightMargin = dp(8);
            buttonsRow.addView(resetBtn, resetParams);

            TextView applyBtn = new TextView(context);
            applyBtn.setText(text("Áp dụng", "Apply"));
            applyBtn.setTextColor(Color.WHITE);
            applyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            applyBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            applyBtn.setGravity(Gravity.CENTER);
            applyBtn.setPadding(dp(18), dp(9), dp(18), dp(9));
            GradientDrawable applyBg = new GradientDrawable();
            applyBg.setCornerRadius(dp(10));
            applyBg.setColor(accent);
            applyBtn.setBackground(applyBg);
            applyBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    RichTextSend.setTextScalePercent(scaleState[0]);
                    updateScaleButton();
                    dialog.dismiss();
                }
            });
            buttonsRow.addView(applyBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            container.addView(buttonsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            int dialogWidth = Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.9f);
            int maxDialogWidth = dp(360);
            if (dialogWidth > maxDialogWidth) {
                dialogWidth = maxDialogWidth;
            }
            dialog.setContentView(container, new ViewGroup.LayoutParams(
                dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
            dialog.show();
            if (window != null) {
                window.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        }

        // ---- Popovers ----

        private void togglePopover(int kind, View anchor) {
            try {
                if (popover != null && popoverKind == kind) {
                    closePopover(true);
                    return;
                }
                if (guardKind == kind && SystemClock.uptimeMillis() < guardUntil) {
                    guardKind = 0;
                    return;
                }
                closePopover(false);
                openPopover(kind, anchor);
            } catch (RuntimeException failure) {
                RichTextLog.logW(TAG, RichTextLog.UI + "popover " + popoverName(kind) + " open failed: "
                    + failure.getClass().getSimpleName());
                RichTextLog.logSwallowedOnce(TAG, "popover failed", failure);
            }
        }

        private void openPopover(int kind, View anchor) {
            RichTextConfig config = RichTextConfig.current();
            int pad = dp(8);
            FrameLayout root = new FrameLayout(context);
            root.setPadding(pad, pad, pad, pad);
            root.setClipToPadding(false);
            root.setClipChildren(false);
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable background = new GradientDrawable();
            background.setColor(popoverColor);
            background.setCornerRadius(dp(12));
            if (dark) background.setStroke(Math.max(1, dp(1) / 2), dividerColor);
            card.setBackground(background);
            card.setElevation(dp(6));
            card.setPadding(dp(6), dp(6), dp(6), dp(6));
            RichTextStyle style = editor.state().style;
            int width;
            if (kind == POPOVER_SIZE) {
                buildSizeChips(card, config, style);
                width = ViewGroup.LayoutParams.WRAP_CONTENT;
            } else {
                buildSwatches(card, config, style);
                width = Math.max(host.getWidth(), dp(280));
            }
            root.addView(card, new FrameLayout.LayoutParams(
                kind == POPOVER_SIZE ? ViewGroup.LayoutParams.WRAP_CONTENT : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            int maxRootWidth = bar.getRootView().getWidth() - dp(16);
            if (maxRootWidth < dp(200)) {
                maxRootWidth = bar.getRootView().getWidth();
            }
            int widthSpec = width == ViewGroup.LayoutParams.WRAP_CONTENT
                ? View.MeasureSpec.makeMeasureSpec(maxRootWidth, View.MeasureSpec.AT_MOST)
                : View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
            root.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));

            PopupWindow window = new PopupWindow(root, root.getMeasuredWidth(), root.getMeasuredHeight(), false);
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setOutsideTouchable(true);
            window.setTouchable(true);
            window.setAnimationStyle(0);
            window.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
            window.setTouchInterceptor((view, event) -> {
                if (event.getAction() != MotionEvent.ACTION_OUTSIDE) return false;
                guardKind = kind;
                guardUntil = SystemClock.uptimeMillis() + REOPEN_GUARD_MS;
                closePopover(true);
                return true;
            });
            window.setOnDismissListener(() -> {
                if (popover == window) {
                    popover = null;
                    popoverCard = null;
                    popoverKind = 0;
                    onStateChanged();
                }
            });
            popover = window;
            popoverCard = card;
            popoverKind = kind;
            popoverAnchor = anchor;
            positionPopover(true);
            onStateChanged();
            RichTextLog.logI(TAG, RichTextLog.UI + "popover " + popoverName(kind) + " opened items="
                + card.getChildCount() + " size=" + config.sizeMin + ".." + config.sizeMax + " colors=" + config.colors.size());

            // Open: 8dp slide up, scale .97 -> 1 and fade in, pivoting on the edge next to the toolbar.
            card.setAlpha(0f);
            card.setTranslationY(dp(8));
            card.setScaleX(0.97f);
            card.setScaleY(0.97f);
            card.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View view, int left, int top, int right, int bottom, int oldLeft,
                        int oldTop, int oldRight, int oldBottom) {
                    view.removeOnLayoutChangeListener(this);
                    view.setPivotX(anchorCenterIn(view));
                    view.setPivotY(view.getHeight());
                    view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                        .setDuration(POPOVER_OPEN_MS).setInterpolator(new DecelerateInterpolator()).start();
                }
            });
        }

        /** Anchor button center in {@code card} coordinates (pivot for the open animation). */
        private float anchorCenterIn(View card) {
            if (popoverAnchor == null) return card.getWidth() / 2f;
            int[] anchor = new int[2];
            int[] target = new int[2];
            popoverAnchor.getLocationOnScreen(anchor);
            card.getLocationOnScreen(target);
            float center = anchor[0] + popoverAnchor.getWidth() / 2f - target[0];
            return Math.max(0f, Math.min(card.getWidth(), center));
        }

        private void positionPopover(boolean show) {
            PopupWindow window = popover;
            if (window == null) return;
            View root = window.getContentView();
            int[] hostLocation = new int[2];
            host.getLocationInWindow(hostLocation);
            int windowWidth = bar.getRootView().getWidth();
            int width = root.getMeasuredWidth();
            int x;
            if (popoverKind == POPOVER_COLOR || popoverAnchor == null) {
                x = hostLocation[0];
            } else {
                int[] anchorLocation = new int[2];
                popoverAnchor.getLocationInWindow(anchorLocation);
                x = anchorLocation[0] + popoverAnchor.getWidth() / 2 - width / 2;
            }
            x = Math.max(0, Math.min(Math.max(0, windowWidth - width), x));
            // The card's bottom edge sits 4dp above the toolbar (over the input row); the root's bottom
            // padding is shadow room.
            int height = root.getMeasuredHeight();
            int y = hostLocation[1] - height + dp(8) - dp(4);
            // Keep it inside the visible window area (status bar on top, keyboard below).
            Rect visible = new Rect();
            bar.getWindowVisibleDisplayFrame(visible);
            int[] barScreen = new int[2];
            int[] barWindow = new int[2];
            bar.getLocationOnScreen(barScreen);
            bar.getLocationInWindow(barWindow);
            int windowTop = barScreen[1] - barWindow[1];
            int minY = Math.max(0, visible.top - windowTop);
            int maxY = visible.bottom - windowTop - height;
            if (visible.isEmpty() || maxY < minY) maxY = Integer.MAX_VALUE;
            y = Math.max(minY, Math.min(maxY, y));
            if (show) window.showAtLocation(bar, Gravity.TOP | Gravity.START, x, y);
            else window.update(x, y, -1, -1);
        }

        private static String popoverName(int kind) {
            if (kind == POPOVER_SIZE) {
                return "SIZE";
            }
            if (kind == POPOVER_COLOR) {
                return "COLOR";
            }
            return String.valueOf(kind);
        }

        private void closePopover(boolean animate) {
            PopupWindow window = popover;
            View card = popoverCard;
            popover = null;
            popoverCard = null;
            popoverKind = 0;
            popoverAnchor = null;
            if (window == null) return;
            if (!animate || card == null || !window.isShowing()) {
                dismissQuietly(window);
            } else {
                card.animate().cancel();
                card.animate().alpha(0f).setDuration(POPOVER_CLOSE_MS).setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> dismissQuietly(window)).start();
            }
            onStateChanged();
        }

        private static void dismissQuietly(PopupWindow window) {
            try {
                if (window.isShowing()) window.dismiss();
            } catch (RuntimeException failure) {
                RichTextLog.logSwallowedOnce(TAG, "popover dismiss failed", failure);
            }
        }

        private void buildSizeChips(LinearLayout card, RichTextConfig config, RichTextStyle style) {
            HorizontalScrollView scroll = new HorizontalScrollView(context);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setHorizontalFadingEdgeEnabled(true);
            scroll.setFadingEdgeLength(dp(18));

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            for (int index = 0; index < SIZE_PRESETS.length; index++) {
                int rawSize = SIZE_PRESETS[index];
                final int token;
                String label;
                float previewDp;
                if (rawSize == RichTextStyle.NORMAL_SIZE) {
                    token = RichTextStyle.NORMAL_SIZE;
                    label = text("Thường", "Normal");
                    previewDp = 14f;
                } else {
                    token = config.clampSize(rawSize);
                    label = String.valueOf(token);
                    if (token < 12) {
                        previewDp = 12f;
                    } else if (token > 20) {
                        previewDp = 20f;
                    } else {
                        previewDp = token;
                    }
                }
                TextView chip = new TextView(context);
                chip.setText(label);
                chip.setGravity(Gravity.CENTER);
                chip.setSingleLine(true);
                chip.setTextColor(textColor);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, previewDp);
                chip.setMinHeight(dp(36));
                chip.setMinWidth(dp(40));
                chip.setPadding(dp(10), dp(4), dp(10), dp(4));
                if (token == RichTextStyle.NORMAL_SIZE) {
                    chip.setContentDescription(label);
                } else {
                    chip.setContentDescription(text("Cỡ chữ ", "Font size ") + token);
                }
                chip.setTag(new int[] { POPOVER_SIZE, token });
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        try {
                            editor.setSize(token);
                            closePopover(true);
                        } catch (RuntimeException failure) {
                            RichTextLog.logSwallowedOnce(TAG, "size action failed", failure);
                        }
                    }
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (index > 0) {
                    params.leftMargin = dp(2);
                }
                row.addView(chip, params);
            }
            scroll.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            updatePopoverSelection(card, style);
        }

        private void buildSwatches(LinearLayout card, RichTextConfig config, RichTextStyle style) {
            HorizontalScrollView scroll = new HorizontalScrollView(context);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setHorizontalFadingEdgeEnabled(true);
            scroll.setFadingEdgeLength(dp(18));

            LinearLayout swatchRow = new LinearLayout(context);
            swatchRow.setOrientation(LinearLayout.HORIZONTAL);
            swatchRow.setGravity(Gravity.CENTER_VERTICAL);

            for (String hex : config.colors) {
                final int rgb;
                try {
                    rgb = Integer.parseInt(hex.substring(1), 16);
                } catch (NumberFormatException failure) {
                    continue;
                }
                FrameLayout cell = new FrameLayout(context);
                Swatch swatch = new Swatch(context, 0xFF000000 | rgb, accent, dividerColor, density);
                swatch.setContentDescription(text("Màu ", "Color ") + hex);
                swatch.setTag(new int[] { POPOVER_COLOR, rgb });
                swatch.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        try {
                            editor.setColor(rgb);
                            closePopover(true);
                        } catch (RuntimeException failure) {
                            RichTextLog.logSwallowedOnce(TAG, "color action failed", failure);
                        }
                    }
                });
                cell.addView(swatch, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
                swatchRow.addView(cell, new LinearLayout.LayoutParams(dp(38), dp(40)));
            }
            scroll.addView(swatchRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.addView(scroll, new LinearLayout.LayoutParams(0, dp(40), 1f));

            View sep = new View(context);
            sep.setBackgroundColor(dividerColor);
            LinearLayout.LayoutParams sepParams = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(22));
            sepParams.leftMargin = dp(4);
            sepParams.rightMargin = dp(4);
            card.addView(sep, sepParams);

            TextView none = new TextView(context);
            none.setText(text("Bỏ màu", "No color"));
            none.setTextColor(textColor);
            none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            none.setGravity(Gravity.CENTER);
            none.setSingleLine(true);
            none.setPadding(dp(10), 0, dp(10), 0);
            none.setTag(new int[] { POPOVER_COLOR, RichTextStyle.NO_COLOR });
            none.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    try {
                        editor.setColor(RichTextStyle.NO_COLOR);
                        closePopover(true);
                    } catch (RuntimeException failure) {
                        RichTextLog.logSwallowedOnce(TAG, "no-color action failed", failure);
                    }
                }
            });
            LinearLayout.LayoutParams noneParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
            noneParams.rightMargin = dp(2);
            card.addView(none, noneParams);
            updatePopoverSelection(card, style);
        }

        private void collectTaggedItems(ViewGroup parent, List<View> items) {
            for (int index = 0; index < parent.getChildCount(); index++) {
                View child = parent.getChildAt(index);
                if (child.getTag() instanceof int[]) {
                    items.add(child);
                } else if (child instanceof ViewGroup) {
                    collectTaggedItems((ViewGroup) child, items);
                }
            }
        }

        private void updatePopoverSelection(RichTextStyle style) {
            if (popoverCard instanceof LinearLayout) updatePopoverSelection((LinearLayout) popoverCard, style);
        }

        private void updatePopoverSelection(LinearLayout card, RichTextStyle style) {
            List<View> items = new ArrayList<>();
            collectTaggedItems(card, items);
            for (int i = 0; i < items.size(); i++) {
                View item = items.get(i);
                if ((item.getTag() instanceof int[]) == false) {
                    continue;
                }
                int[] tag = (int[]) item.getTag();
                boolean selected;
                if (tag[0] == POPOVER_SIZE) {
                    selected = style.size == tag[1];
                } else {
                    selected = style.color == tag[1];
                }
                item.setSelected(selected);
                if (item instanceof Swatch) {
                    item.invalidate();
                } else if (item instanceof TextView) {
                    TextView chip = (TextView) item;
                    if (selected == true) {
                        chip.setTextColor(accent);
                    } else {
                        chip.setTextColor(textColor);
                    }
                    GradientDrawable fill = new GradientDrawable();
                    if (tag[0] == POPOVER_SIZE) {
                        fill.setCornerRadius(dp(8));
                    } else {
                        fill.setCornerRadius(dp(15));
                    }
                    if (selected == true) {
                        fill.setColor(accentFill);
                    } else if (tag[0] == POPOVER_COLOR) {
                        if (dark == true) {
                            fill.setColor(0xFF3A3D42);
                        } else {
                            fill.setColor(0xFFEEF0F2);
                        }
                    } else {
                        fill.setColor(0);
                    }
                    chip.setBackground(fill);
                }
            }
        }
    }

    // ---- Theme ----

    /** Zalo's own Light/Dark/System choice ({@code themeId} attr, 1 = dark), else the system night mode. */
    static boolean isDarkTheme(Context context) {
        int attr = context.getResources().getIdentifier("themeId", "attr", context.getPackageName());
        if (attr != 0) {
            TypedValue value = new TypedValue();
            if (context.getTheme().resolveAttribute(attr, value, true)
                    && value.type >= TypedValue.TYPE_FIRST_INT && value.type <= TypedValue.TYPE_LAST_INT) {
                return value.data == 1;
            }
        }
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int attrColor(Context context, String name, int fallback) {
        int attr = context.getResources().getIdentifier(name, "attr", context.getPackageName());
        if (attr == 0) return fallback;
        TypedValue value = new TypedValue();
        if (!context.getTheme().resolveAttribute(attr, value, true)) return fallback;
        try {
            if (value.resourceId != 0) return context.getColorStateList(value.resourceId).getDefaultColor();
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
        } catch (RuntimeException failure) {
            RichTextLog.logSwallowedOnce(TAG, "theme color " + name + " unavailable", failure);
        }
        return fallback;
    }

    private static int colorResource(Context context, String name, int fallback) {
        int id = context.getResources().getIdentifier(name, "color", context.getPackageName());
        if (id == 0) return fallback;
        try {
            return context.getColorStateList(id).getDefaultColor();
        } catch (RuntimeException failure) {
            RichTextLog.logSwallowedOnce(TAG, "color " + name + " unavailable", failure);
            return fallback;
        }
    }

    // ---- Views ----

    /**
     * A 40x36dp toolbar button: a 24dp-viewport icon drawn at 20dp, centered. Active or pressed: a
     * tinted rounded background and the accent icon color. Disabled: a faded icon.
     */
    private static final class ToolButton extends View {
        private final Path icon;
        private final float density;
        private final int iconColor;
        private final int accent;
        private final int accentFill;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private boolean active;
        /** Color button only: the "A" glyph with a color bar under it. */
        private final boolean colorButton;
        private int barColor = 0xFF000000;

        ToolButton(Context context, String iconData, float density, int iconColor, int accent, int accentFill) {
            super(context);
            this.colorButton = iconData == null;
            this.icon = RichTextIcons.path(colorButton ? RichTextIcons.COLOR_GLYPH : iconData);
            this.density = density;
            this.iconColor = iconColor;
            this.accent = accent;
            this.accentFill = accentFill;
            setClickable(true);
            setFocusable(false);
        }

        void setActive(boolean value) {
            if (active == value) return;
            active = value;
            setSelected(value);
            invalidate();
        }

        void setColorBar(int value) {
            if (barColor == value) return;
            barColor = value;
            invalidate();
        }

        @Override
        public void setEnabled(boolean enabled) {
            if (enabled == isEnabled()) return;
            super.setEnabled(enabled);
            invalidate();
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean highlighted = isEnabled() && (active || isPressed());
            if (highlighted) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accentFill);
                float inset = 2 * density;
                bounds.set(inset, inset, getWidth() - inset, getHeight() - inset);
                canvas.drawRoundRect(bounds, 8 * density, 8 * density, paint);
            }
            int color = highlighted ? accent : iconColor;
            if (!isEnabled()) color = (color & 0x00FFFFFF) | 0x61000000;
            float iconSize = ICON_DP * density;
            float scale = iconSize / 24f;
            float left = (getWidth() - iconSize) / 2f;
            float top = (getHeight() - iconSize) / 2f;
            if (colorButton) {
                // Glyph (viewport y 3..17), a 5dp gap, then a 3dp bar: the whole stack is centered.
                float glyph = (RichTextIcons.COLOR_GLYPH_BOTTOM - RichTextIcons.COLOR_GLYPH_TOP) * scale;
                float stack = glyph + 5 * density + 3 * density;
                top = (getHeight() - stack) / 2f - RichTextIcons.COLOR_GLYPH_TOP * scale;
                float barTop = top + RichTextIcons.COLOR_GLYPH_BOTTOM * scale + 5 * density;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(barColor);
                bounds.set(left + 4 * scale, barTop, left + 20 * scale, barTop + 3 * density);
                canvas.drawRoundRect(bounds, 1.5f * density, 1.5f * density, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            int save = canvas.save();
            canvas.translate(left, top);
            canvas.scale(scale, scale);
            canvas.drawPath(icon, paint);
            canvas.restoreToCount(save);
        }
    }

    /** The "Aa" input bar button: Zalo bar icon color, accent while the toolbar is open. */
    private static final class ToggleButton extends ImageView {
        private final AaDrawable drawable;
        private final int iconColor;
        private final int accent;

        ToggleButton(Context context, int iconColor, int accent) {
            super(context);
            this.iconColor = iconColor;
            this.accent = accent;
            this.drawable = new AaDrawable(context.getResources().getDisplayMetrics().density);
            drawable.setColor(iconColor);
            setImageDrawable(drawable);
            setScaleType(ScaleType.CENTER);
            setClickable(true);
            setFocusable(false);
        }

        void setActive(boolean value) {
            setSelected(value);
            drawable.setColor(value ? accent : iconColor);
        }
    }

    /** "Aa" glyph, 24dp. */
    private static final class AaDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        AaDrawable(float density) {
            this.density = density;
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextAlign(Paint.Align.LEFT);
        }

        void setColor(int color) {
            paint.setColor(color);
            invalidateSelf();
        }

        @Override
        public int getIntrinsicWidth() {
            return Math.round(24 * density);
        }

        @Override
        public int getIntrinsicHeight() {
            return Math.round(24 * density);
        }

        @Override
        public void draw(Canvas canvas) {
            float big = 17 * density;
            float small = 13 * density;
            paint.setTextSize(big);
            float widthA = paint.measureText("A");
            paint.setTextSize(small);
            float widthB = paint.measureText("a");
            float spacing = 0.5f * density;
            float total = widthA + spacing + widthB;
            float left = getBounds().exactCenterX() - total / 2f;
            paint.setTextSize(big);
            float baseline = getBounds().exactCenterY() - (paint.ascent() + paint.descent()) / 2f;
            canvas.drawText("A", left, baseline, paint);
            paint.setTextSize(small);
            canvas.drawText("a", left + widthA + spacing, baseline, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter filter) {
            paint.setColorFilter(filter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** A round 30dp color swatch; a ring marks the current color. */
    private static final class Swatch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final int accent;
        private final int border;
        private final float density;

        Swatch(Context context, int color, int accent, int border, float density) {
            super(context);
            this.color = color;
            this.accent = accent;
            this.border = border;
            this.density = density;
            setClickable(true);
            setFocusable(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float radius = Math.min(cx, cy);
            float fill = isSelected() ? radius - 4 * density : radius - 0.5f * density;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawCircle(cx, cy, fill, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density / 2f));
            paint.setColor(border);
            canvas.drawCircle(cx, cy, fill, paint);
            if (isSelected()) {
                paint.setStrokeWidth(2 * density);
                paint.setColor(accent);
                canvas.drawCircle(cx, cy, radius - density, paint);
            }
        }
    }

    private static int accentColorForTheme(boolean dark) {
        if (dark == true) {
            return 0xFF3385FF;
        }
        return 0xFF0068FF;
    }

    private static boolean isVietnameseLocale(Context context) {
        try {
            if (context == null) {
                return false;
            }
            Configuration config = context.getResources().getConfiguration();
            java.util.Locale locale = null;
            if (Build.VERSION.SDK_INT >= 24) {
                if (config.getLocales().size() > 0) {
                    locale = config.getLocales().get(0);
                }
            } else {
                locale = config.locale;
            }
            if (locale == null) {
                return false;
            }
            String lang = locale.getLanguage();
            if (lang == null) {
                return false;
            }
            return lang.equalsIgnoreCase("vi");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
