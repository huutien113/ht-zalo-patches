package io.github.huutien113.extension.zalo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

import io.github.huutien113.extension.zalo.ZaloConfig;

public final class LiquidGlassTabBarHelper
{
    private static final String LOG_TAG = "HTZaloPatches";
    private static final String TAG = "dx_liquid_glass_tabbar_host";
    private static final WeakHashMap<FrameLayout, TabBarReplacement> ATTACHED = new WeakHashMap<FrameLayout, TabBarReplacement>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ThreadLocal<TabProgressArgs> TAB_PROGRESS_ARGS = new ThreadLocal<TabProgressArgs>();
    private static WeakReference<FrameLayout> lastMainRoot = new WeakReference<FrameLayout>(null);
    private static volatile boolean sListenerInstalled = false;

    private static final class TabProgressArgs
    {
        final View view;
        final float progress;

        TabProgressArgs(View view, float progress)
        {
            this.view = view;
            this.progress = progress;
        }
    }

    private LiquidGlassTabBarHelper()
    {
    }

    public static int getDarkModeInt()
    {
        return 0;
    }

    private static boolean isDark()
    {
        if (getDarkModeInt() != 0)
        {
            return true;
        }
        return false;
    }

    private static void ensureConfigListener()
    {
        if (sListenerInstalled == true)
        {
            return;
        }
        sListenerInstalled = true;
        ZaloConfig.addListener(new ZaloConfig.OnConfigChangedListener()
        {
            @Override
            public void onConfigChanged(String key)
            {
                if (ZaloConfig.KEY_ENABLE_LIQUID_GLASS_TABBAR.equals(key) == true)
                {
                    MAIN_HANDLER.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_LIQUID_GLASS_TABBAR, false) == true)
                            {
                                FrameLayout root = lastMainRoot.get();
                                if (root != null)
                                {
                                    scheduleAttach(root);
                                }
                            }
                            else
                            {
                                ArrayList<TabBarReplacement> copy = new ArrayList<TabBarReplacement>(ATTACHED.values());
                                for (int i = 0; i < copy.size(); i = i + 1)
                                {
                                    TabBarReplacement replacement = copy.get(i);
                                    if (replacement != null)
                                    {
                                        replacement.detach();
                                    }
                                }
                                ATTACHED.clear();
                            }
                        }
                    });
                }
                else if (ZaloConfig.KEY_LIQUID_GLASS_THEME.equals(key) == true || ZaloConfig.KEY_LIQUID_GLASS_BUBBLE.equals(key) == true)
                {
                    MAIN_HANDLER.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            ArrayList<TabBarReplacement> copy = new ArrayList<TabBarReplacement>(ATTACHED.values());
                            for (int i = 0; i < copy.size(); i = i + 1)
                            {
                                TabBarReplacement replacement = copy.get(i);
                                if (replacement != null)
                                {
                                    replacement.refreshTheme();
                                }
                            }
                        }
                    });
                }
            }
        });
    }

    public static void onMainTabViewCreated(View view)
    {
        ensureConfigListener();
        if ((view instanceof FrameLayout) == true)
        {
            FrameLayout root = (FrameLayout) view;
            lastMainRoot = new WeakReference<FrameLayout>(root);
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_LIQUID_GLASS_TABBAR, false) == true)
            {
                scheduleAttach(root);
            }
        }
    }

    public static void onTabProgressEnter(View tabView, float progress)
    {
        TAB_PROGRESS_ARGS.set(new TabProgressArgs(tabView, progress));
    }

    public static void onTabProgressExit()
    {
        TabProgressArgs args = TAB_PROGRESS_ARGS.get();
        TAB_PROGRESS_ARGS.remove();
        if (args == null)
        {
            return;
        }
        onTabProgress(args.view, args.progress);
    }

    public static void onTabProgress(View tabView, float progress)
    {
        ensureConfigListener();
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_LIQUID_GLASS_TABBAR, false) == false)
        {
            return;
        }
        if (tabView != null && progress >= 0.5f)
        {
            ArrayList<TabBarReplacement> copy = new ArrayList<TabBarReplacement>(ATTACHED.values());
            for (int i = 0; i < copy.size(); i = i + 1)
            {
                TabBarReplacement replacement = copy.get(i);
                if (replacement != null)
                {
                    replacement.onTabViewActivated(tabView);
                }
            }
        }
    }

    private static boolean isDescendantOf(View view, View potentialParent)
    {
        if (view == null || potentialParent == null)
        {
            return false;
        }
        ViewParent current = view.getParent();
        int depth = 0;
        while (current != null && depth < 16)
        {
            if (current == potentialParent)
            {
                return true;
            }
            current = current.getParent();
            depth = depth + 1;
        }
        return false;
    }

    private static void scheduleAttach(final FrameLayout root)
    {
        root.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    ViewGroup bar = findBottomTabBar(root);
                    if (bar == null || TAG.equals(bar.getTag()) == true)
                    {
                        return;
                    }
                    TabBarReplacement existing = ATTACHED.get(root);
                    if (existing != null && existing.original == bar)
                    {
                        return;
                    }
                    if (existing != null)
                    {
                        existing.detach();
                    }
                    ATTACHED.put(root, new TabBarReplacement(root, bar));
                }
                catch (Throwable t)
                {
                    Log.e(LOG_TAG, "scheduleAttach failed", t);
                }
            }
        });
    }

    private static List<View> getVisibleChildren(ViewGroup group)
    {
        List<View> result = new ArrayList<View>();
        int count = group.getChildCount();
        for (int i = 0; i < count; i = i + 1)
        {
            View child = group.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE && child.getWidth() > 0)
            {
                result.add(child);
            }
        }
        return result;
    }

    private static void collectTabBarCandidates(ViewGroup root, ViewGroup current, int rootWidth, int rootHeight, int minHeight, int maxHeight, List<ViewGroup> out)
    {
        if (current.getVisibility() != View.VISIBLE || TAG.equals(current.getTag()) == true)
        {
            return;
        }
        if (current != root && isLikelyTabBar(current, root, rootWidth, rootHeight, minHeight, maxHeight) == true)
        {
            out.add(current);
        }
        int count = current.getChildCount();
        for (int i = 0; i < count; i = i + 1)
        {
            View child = current.getChildAt(i);
            if ((child instanceof ViewGroup) == true)
            {
                collectTabBarCandidates(root, (ViewGroup) child, rootWidth, rootHeight, minHeight, maxHeight, out);
            }
        }
    }

    private static boolean isLikelyTabBar(ViewGroup candidate, ViewGroup root, int rootWidth, int rootHeight, int minHeight, int maxHeight)
    {
        int width = candidate.getWidth();
        int height = candidate.getHeight();
        if (width < rootWidth * 0.78f || height < minHeight || height > maxHeight)
        {
            return false;
        }

        int[] candidateLocation = new int[2];
        int[] rootLocation = new int[2];
        candidate.getLocationInWindow(candidateLocation);
        root.getLocationInWindow(rootLocation);
        if (candidateLocation[1] - rootLocation[1] < rootHeight * 0.73f)
        {
            return false;
        }

        List<View> children = getVisibleChildren(candidate);
        if (children.size() < 2 || children.size() > 7)
        {
            return false;
        }

        int maxCenter = Integer.MIN_VALUE;
        for (int i = 0; i < children.size(); i = i + 1)
        {
            View child = children.get(i);
            if (child.getWidth() <= 0 || child.getHeight() <= 0)
            {
                return false;
            }
            int center = child.getLeft() + child.getWidth() / 2;
            if (center <= maxCenter)
            {
                return false;
            }
            maxCenter = center;
        }
        return true;
    }

    private static int scoreCandidate(ViewGroup candidate, ViewGroup root, int rootHeight)
    {
        int score = 40;
        String name = candidate.getClass().getName().toLowerCase(Locale.ROOT);
        if (name.contains("tab") == true || name.contains("bottom") == true)
        {
            score = score + 50;
        }
        if (candidate.getId() != View.NO_ID)
        {
            try
            {
                String entry = candidate.getResources().getResourceEntryName(candidate.getId()).toLowerCase(Locale.ROOT);
                if (entry.contains("tab") == true || entry.contains("bottom") == true)
                {
                    score = score + 50;
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        List<View> visibleChildren = getVisibleChildren(candidate);
        int children = visibleChildren.size();
        if (children >= 3 && children <= 6)
        {
            score = score + 30;
        }
        for (int i = 0; i < visibleChildren.size(); i = i + 1)
        {
            View child = visibleChildren.get(i);
            if (child.isClickable() == true)
            {
                score = score + 6;
            }
        }
        int[] location = new int[2];
        int[] rootLocation = new int[2];
        candidate.getLocationInWindow(location);
        root.getLocationInWindow(rootLocation);
        int bottom = location[1] - rootLocation[1] + candidate.getHeight();
        if (bottom >= rootHeight - 180)
        {
            score = score + 20;
        }
        return score;
    }

    private static ViewGroup findBottomTabBar(ViewGroup root)
    {
        int width = root.getWidth();
        int height = root.getHeight();
        if (width <= 0 || height <= 0)
        {
            return null;
        }

        float density = root.getResources().getDisplayMetrics().density;
        int minHeight = Math.round(38.0f * density);
        int maxHeight = Math.round(112.0f * density);

        List<ViewGroup> candidates = new ArrayList<ViewGroup>();
        collectTabBarCandidates(root, root, width, height, minHeight, maxHeight, candidates);
        if (candidates.isEmpty() == true)
        {
            return null;
        }

        ViewGroup best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < candidates.size(); i = i + 1)
        {
            ViewGroup candidate = candidates.get(i);
            int score = scoreCandidate(candidate, root, height);
            if (score > bestScore)
            {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    private static final class TabBarReplacement
    {
        private final FrameLayout root;
        private final FrameLayout host;
        private final ViewGroup original;
        private final LiquidGlassTabBarView glass;
        private final ViewGroup.LayoutParams originalParams;
        private final Drawable originalBarBackground;
        private final List<ViewGroup> clearedAncestors = new ArrayList<ViewGroup>();
        private final List<Drawable> clearedAncestorBackgrounds = new ArrayList<Drawable>();
        private final List<View> clearedChildren = new ArrayList<View>();
        private final List<Drawable> clearedChildBackgrounds = new ArrayList<Drawable>();
        private final List<View> hiddenDividers = new ArrayList<View>();
        private final ViewGroup originalParent;
        private final View.OnLayoutChangeListener layoutListener;
        private int selectedTabIndex = -1;
        private boolean initialized = false;

        TabBarReplacement(final FrameLayout root, ViewGroup bar)
        {
            this.root = root;
            this.host = new FrameLayout(bar.getContext());
            this.host.setId(View.generateViewId());
            this.host.setBackgroundColor(Color.TRANSPARENT);
            this.host.setClipChildren(false);
            this.host.setClipToPadding(false);
            this.original = bar;
            this.originalParams = bar.getLayoutParams();
            this.originalBarBackground = bar.getBackground();

            this.glass = new LiquidGlassTabBarView(bar.getContext());
            FrameLayout.LayoutParams glassParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            this.glass.setLayoutParams(glassParams);
            this.glass.setClickable(false);
            this.glass.setFocusable(false);

            ViewGroup parent = (ViewGroup) bar.getParent();
            this.originalParent = parent;

            float density = bar.getResources().getDisplayMetrics().density;
            int dividerMaxPx = Math.round(4.0f * density);

            ViewGroup anc = parent;
            int guard = 0;
            while (anc != null && anc != root && guard < 8)
            {
                clearedAncestors.add(anc);
                clearedAncestorBackgrounds.add(anc.getBackground());
                anc.setBackgroundColor(Color.TRANSPARENT);
                anc.setOutlineProvider(null);
                anc.setElevation(0.0f);
                anc.setClipChildren(false);
                anc.setClipToPadding(false);
                ViewParent next = anc.getParent();
                if ((next instanceof ViewGroup) == true)
                {
                    anc = (ViewGroup) next;
                }
                else
                {
                    anc = null;
                }
                guard = guard + 1;
            }

            if (parent != null)
            {
                int parentCount = parent.getChildCount();
                for (int i = 0; i < parentCount; i = i + 1)
                {
                    View sibling = parent.getChildAt(i);
                    if (sibling == null || sibling == bar || sibling == host)
                    {
                        continue;
                    }
                    int sh = sibling.getHeight();
                    ViewGroup.LayoutParams slp = sibling.getLayoutParams();
                    int lpH = 0;
                    if (slp != null)
                    {
                        lpH = slp.height;
                    }
                    if ((sh > 0 && sh <= dividerMaxPx) || (lpH > 0 && lpH <= dividerMaxPx))
                    {
                        if (sibling.getVisibility() == View.VISIBLE)
                        {
                            hiddenDividers.add(sibling);
                            sibling.setVisibility(View.INVISIBLE);
                        }
                    }
                }
            }

            bar.setBackgroundColor(Color.TRANSPARENT);
            int barCount = bar.getChildCount();
            for (int i = 0; i < barCount; i = i + 1)
            {
                View child = bar.getChildAt(i);
                if ((child instanceof ViewGroup) == true && child.getBackground() != null)
                {
                    clearedChildren.add(child);
                    clearedChildBackgrounds.add(child.getBackground());
                    child.setBackgroundColor(Color.TRANSPARENT);
                }
            }

            int index = parent.indexOfChild(bar);
            parent.removeView(bar);
            host.addView(glass);
            host.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            host.setTag(TAG);
            parent.addView(host, index, originalParams);

            this.layoutListener = new View.OnLayoutChangeListener()
            {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom)
                {
                    syncFromLayout();
                }
            };
            bar.addOnLayoutChangeListener(this.layoutListener);

            bar.post(new Runnable()
            {
                @Override
                public void run()
                {
                    syncFromLayout();
                }
            });
        }

        private float getBarScaleX()
        {
            int w = original.getWidth();
            if (w <= 0)
            {
                return 0.92f;
            }
            float inset = 28.0f * original.getResources().getDisplayMetrics().density;
            float s = (w - inset) / (float) w;
            if (s < 0.85f)
            {
                s = 0.85f;
            }
            if (s > 0.96f)
            {
                s = 0.96f;
            }
            return s;
        }

        private void applyBarScale()
        {
            int w = original.getWidth();
            int h = original.getHeight();
            if (w <= 0 || h <= 0)
            {
                return;
            }
            float scale = getBarScaleX();
            original.setPivotX(w / 2.0f);
            original.setPivotY(h / 2.0f);
            original.setScaleX(scale);
            original.setScaleY(0.96f);
        }

        private float transformX(float xInBar)
        {
            float pivotX = original.getWidth() / 2.0f;
            float s = original.getScaleX();
            return pivotX + ((xInBar - pivotX) * s) + original.getLeft();
        }

        private int indexOfTabView(View targetView)
        {
            List<View> children = getVisibleChildren(original);
            for (int i = 0; i < children.size(); i = i + 1)
            {
                View child = children.get(i);
                if (child == targetView || isDescendantOf(targetView, child) == true)
                {
                    return i;
                }
            }
            return -1;
        }

        private int detectWidestTabIndex(List<View> children)
        {
            if (children.isEmpty() == true)
            {
                return 0;
            }
            int minW = Integer.MAX_VALUE;
            int maxW = Integer.MIN_VALUE;
            int maxIdx = 0;
            for (int i = 0; i < children.size(); i = i + 1)
            {
                int w = children.get(i).getWidth();
                if (w < minW)
                {
                    minW = w;
                }
                if (w > maxW)
                {
                    maxW = w;
                    maxIdx = i;
                }
            }
            if (minW > 0 && maxW > (int) (minW * 1.12f))
            {
                return maxIdx;
            }
            return -1;
        }

        private float computeFixedBubbleWidth(List<View> children)
        {
            if (children.isEmpty() == true)
            {
                return 0.0f;
            }
            float scale = original.getScaleX();
            if (scale <= 0.0f)
            {
                scale = getBarScaleX();
            }
            if (children.size() == 1)
            {
                return children.get(0).getWidth() * scale * 0.88f;
            }
            int minW = Integer.MAX_VALUE;
            for (int i = 0; i < children.size(); i = i + 1)
            {
                int w = children.get(i).getWidth();
                if (w < minW)
                {
                    minW = w;
                }
            }
            int rowSpan = children.get(children.size() - 1).getRight() - children.get(0).getLeft();
            if (minW > 0 && rowSpan > 0)
            {
                float selectedTabW = rowSpan - ((children.size() - 1) * minW);
                if (selectedTabW < minW)
                {
                    selectedTabW = minW;
                }
                return selectedTabW * scale * 0.88f;
            }
            return children.get(0).getWidth() * scale * 0.88f;
        }

        private float computePredictedTabCenter(List<View> children, int index)
        {
            int count = children.size();
            if (count == 1)
            {
                float rawSingle = children.get(0).getLeft() + (children.get(0).getWidth() / 2.0f);
                return transformX(rawSingle);
            }
            int minW = Integer.MAX_VALUE;
            for (int i = 0; i < count; i = i + 1)
            {
                int w = children.get(i).getWidth();
                if (w < minW)
                {
                    minW = w;
                }
            }
            float rawRowLeft = children.get(0).getLeft();
            float rawRowRight = children.get(count - 1).getRight();
            float rowSpan = rawRowRight - rawRowLeft;
            float selectedTabW = rowSpan - ((count - 1) * minW);
            if (selectedTabW < minW)
            {
                selectedTabW = minW;
            }
            float rawCenterInBar = rawRowLeft + (index * minW) + (selectedTabW / 2.0f);
            return transformX(rawCenterInBar);
        }

        void onTabViewActivated(View tabView)
        {
            int idx = indexOfTabView(tabView);
            if (idx < 0)
            {
                return;
            }
            selectTab(idx, initialized);
        }

        void syncFromLayout()
        {
            applyBarScale();
            List<View> children = getVisibleChildren(original);
            if (children.isEmpty() == true)
            {
                return;
            }
            float bubbleW = computeFixedBubbleWidth(children);
            int widestIdx = detectWidestTabIndex(children);
            if (initialized == false)
            {
                int initIdx = 0;
                if (widestIdx >= 0)
                {
                    initIdx = widestIdx;
                }
                selectedTabIndex = initIdx;
                initialized = true;
                View tab = children.get(initIdx);
                float rawActual = tab.getLeft() + (tab.getWidth() / 2.0f);
                float center = transformX(rawActual);
                glass.setBubbleImmediate(center, bubbleW);
                return;
            }
            if (widestIdx >= 0 && widestIdx != selectedTabIndex && glass.isAnimating() == false)
            {
                selectTab(widestIdx, true);
                return;
            }
            if (glass.isAnimating() == false && selectedTabIndex >= 0 && selectedTabIndex < children.size())
            {
                if (widestIdx == selectedTabIndex)
                {
                    View current = children.get(selectedTabIndex);
                    float rawActual = current.getLeft() + (current.getWidth() / 2.0f);
                    float actualCenter = transformX(rawActual);
                    glass.setBubbleImmediate(actualCenter, bubbleW);
                }
            }
        }

        void selectTab(int index, boolean animate)
        {
            applyBarScale();
            List<View> children = getVisibleChildren(original);
            if (children.isEmpty() == true)
            {
                return;
            }
            if (index < 0)
            {
                index = 0;
            }
            if (index >= children.size())
            {
                index = children.size() - 1;
            }
            float bubbleW = computeFixedBubbleWidth(children);
            float targetCenter = computePredictedTabCenter(children, index);
            if (initialized == false || animate == false)
            {
                selectedTabIndex = index;
                initialized = true;
                glass.setBubbleImmediate(targetCenter, bubbleW);
                return;
            }
            if (index == selectedTabIndex)
            {
                return;
            }
            selectedTabIndex = index;
            glass.animateBubbleTo(targetCenter, bubbleW);
        }

        void refreshTheme()
        {
            glass.applyTheme();
        }

        void detach()
        {
            try
            {
                original.removeOnLayoutChangeListener(layoutListener);
                if (originalParent == null)
                {
                    return;
                }
                int index = originalParent.indexOfChild(host);
                if (index >= 0)
                {
                    originalParent.removeView(host);
                    host.removeView(glass);
                    host.removeView(original);
                    original.setScaleX(1.0f);
                    original.setScaleY(1.0f);
                    original.setBackground(originalBarBackground);
                    for (int i = 0; i < clearedChildren.size(); i = i + 1)
                    {
                        clearedChildren.get(i).setBackground(clearedChildBackgrounds.get(i));
                    }
                    for (int i = 0; i < hiddenDividers.size(); i = i + 1)
                    {
                        hiddenDividers.get(i).setVisibility(View.VISIBLE);
                    }
                    for (int i = 0; i < clearedAncestors.size(); i = i + 1)
                    {
                        clearedAncestors.get(i).setBackground(clearedAncestorBackgrounds.get(i));
                    }
                    originalParent.addView(original, index, originalParams);
                }
            }
            catch (Throwable t)
            {
                Log.e(LOG_TAG, "detach failed", t);
            }
        }
    }

    private static final class LiquidGlassTabBarView extends View
    {
        private static final long ANIM_DURATION_MS = 280L;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint highlightBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF capsule = new RectF();
        private final RectF innerCapsule = new RectF();
        private final RectF highlight = new RectF();
        private final float density;

        private float currentTabPos = -1.0f;
        private float animStartX = -1.0f;
        private float animTargetX = -1.0f;
        private long animStartTime = 0L;
        private boolean animating = false;
        private float fixedBubbleWidth = 0.0f;
        private int accentColor = 0xFF007AFF;
        private boolean isDark = false;

        LiquidGlassTabBarView(Context context)
        {
            super(context);
            density = getResources().getDisplayMetrics().density;
            borderPaint.setStyle(Paint.Style.STROKE);
            innerRimPaint.setStyle(Paint.Style.STROKE);
            highlightBorderPaint.setStyle(Paint.Style.STROKE);
            applyTheme();
        }

        boolean isAnimating()
        {
            return animating;
        }

        void applyTheme()
        {
            int theme = ZaloConfig.getLiquidGlassTheme();
            isDark = isDark();
            if (theme == 1)
            {
                accentColor = Color.parseColor("#FF4081");
            }
            else if (theme == 2)
            {
                accentColor = Color.parseColor("#00BCD4");
            }
            else if (isDark == true)
            {
                accentColor = Color.parseColor("#0A84FF");
            }
            else
            {
                accentColor = Color.parseColor("#007AFF");
            }
            updateShaders();
            invalidate();
        }

        private void updateShaders()
        {
            if (capsule.height() <= 0.0f)
            {
                if (isDark == true)
                {
                    fillPaint.setColor(0xDC161A20);
                    borderPaint.setColor(0x66FFFFFF);
                    innerRimPaint.setColor(0x28FFFFFF);
                }
                else
                {
                    fillPaint.setColor(0xF2F4F7FB);
                    borderPaint.setColor(0x30000000);
                    innerRimPaint.setColor(0x88FFFFFF);
                }
            }
            else
            {
                int topFill = 0xF2F7F9FC;
                int botFill = 0xF2EBF0F7;
                int[] rimColors = new int[] { 0x38000000, 0x18000000, 0x28000000 };
                int innerTop = 0x99FFFFFF;
                int innerBot = 0x22FFFFFF;
                if (isDark == true)
                {
                    topFill = 0xDC161A20;
                    botFill = 0xDC0C0F14;
                    rimColors = new int[] { 0x88FFFFFF, 0x20FFFFFF, 0x4CFFFFFF };
                    innerTop = 0x36FFFFFF;
                    innerBot = 0x08FFFFFF;
                }
                fillPaint.setShader(new LinearGradient(0.0f, capsule.top, 0.0f, capsule.bottom, topFill, botFill, Shader.TileMode.CLAMP));
                borderPaint.setShader(new LinearGradient(capsule.left, capsule.top, capsule.right, capsule.bottom, rimColors, null, Shader.TileMode.CLAMP));
                innerRimPaint.setShader(new LinearGradient(0.0f, innerCapsule.top, 0.0f, innerCapsule.bottom, innerTop, innerBot, Shader.TileMode.CLAMP));
            }
            borderPaint.setStrokeWidth(1.1f * density);
            innerRimPaint.setStrokeWidth(0.8f * density);
            highlightBorderPaint.setColor(colorWithAlpha(accentColor, 128));
            highlightBorderPaint.setStrokeWidth(0.9f * density);
        }

        private static int colorWithAlpha(int color, int alpha)
        {
            return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
        }

        void setBubbleImmediate(float centerX, float width)
        {
            if (width > 0.0f && width > fixedBubbleWidth)
            {
                fixedBubbleWidth = width;
            }
            currentTabPos = centerX;
            animStartX = centerX;
            animTargetX = centerX;
            animating = false;
            invalidate();
        }

        void animateBubbleTo(float targetCenterX, float width)
        {
            if (width > 0.0f && width > fixedBubbleWidth)
            {
                fixedBubbleWidth = width;
            }
            if (currentTabPos < 0.0f)
            {
                setBubbleImmediate(targetCenterX, width);
                return;
            }
            animStartX = currentTabPos;
            animTargetX = targetCenterX;
            animStartTime = SystemClock.uptimeMillis();
            animating = true;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh)
        {
            super.onSizeChanged(w, h, oldw, oldh);
            fixedBubbleWidth = 0.0f;
            float pad = 10.0f * density;
            float height = Math.min(h - 6.0f * density, 60.0f * density);
            float top = h - height - 4.0f * density;
            capsule.set(pad, top, w - pad, top + height);

            float inset = 1.2f * density;
            innerCapsule.set(capsule.left + inset, capsule.top + inset, capsule.right - inset, capsule.bottom - inset);
            updateShaders();
        }

        @Override
        protected void onDraw(Canvas canvas)
        {
            super.onDraw(canvas);
            boolean currentDark = isDark();
            if (currentDark != isDark)
            {
                applyTheme();
            }
            if (capsule.width() <= 0.0f || capsule.height() <= 0.0f)
            {
                return;
            }

            float radius = capsule.height() / 2.0f;
            canvas.drawRoundRect(capsule, radius, radius, fillPaint);

            float innerRadius = innerCapsule.height() / 2.0f;
            if (innerRadius > 0.0f)
            {
                canvas.drawRoundRect(innerCapsule, innerRadius, innerRadius, innerRimPaint);
            }
            canvas.drawRoundRect(capsule, radius, radius, borderPaint);

            if (ZaloConfig.getBoolean(ZaloConfig.KEY_LIQUID_GLASS_BUBBLE, true) == true && currentTabPos >= 0.0f)
            {
                float scaleW = 1.0f;
                float scaleH = 1.0f;
                if (animating == true)
                {
                    long elapsed = SystemClock.uptimeMillis() - animStartTime;
                    float rawT = (float) elapsed / (float) ANIM_DURATION_MS;
                    if (rawT >= 1.0f)
                    {
                        rawT = 1.0f;
                        animating = false;
                    }
                    float easedT;
                    if (rawT < 0.5f)
                    {
                        easedT = 4.0f * rawT * rawT * rawT;
                    }
                    else
                    {
                        float p = (-2.0f * rawT) + 2.0f;
                        easedT = 1.0f - ((p * p * p) / 2.0f);
                    }
                    currentTabPos = animStartX + ((animTargetX - animStartX) * easedT);
                    float shrink = (float) Math.sin(rawT * Math.PI);
                    scaleW = 1.0f - (0.46f * shrink);
                    scaleH = 1.0f - (0.22f * shrink);
                }

                float baseWidth = fixedBubbleWidth;
                if (baseWidth <= 0.0f)
                {
                    baseWidth = Math.max(54.0f * density, capsule.width() / 5.5f);
                }
                float baseHeight = capsule.height() - (8.0f * density);
                float drawWidth = baseWidth * scaleW;
                float drawHeight = baseHeight * scaleH;
                float centerY = capsule.centerY();
                float top = centerY - (drawHeight / 2.0f);
                float bottom = centerY + (drawHeight / 2.0f);
                float left = currentTabPos - (drawWidth / 2.0f);
                if (left < capsule.left + 4.0f * density)
                {
                    left = capsule.left + 4.0f * density;
                }
                if (left + drawWidth > capsule.right - 4.0f * density)
                {
                    left = capsule.right - drawWidth - 4.0f * density;
                }
                highlight.set(left, top, left + drawWidth, bottom);
                float hlRadius = highlight.height() / 2.0f;
                int hlTop = colorWithAlpha(accentColor, 82);
                int hlBot = colorWithAlpha(accentColor, 38);
                highlightPaint.setShader(new LinearGradient(0.0f, highlight.top, 0.0f, highlight.bottom, hlTop, hlBot, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(highlight, hlRadius, hlRadius, highlightPaint);
                canvas.drawRoundRect(highlight, hlRadius, hlRadius, highlightBorderPaint);

                if (animating == true)
                {
                    postInvalidateOnAnimation();
                }
            }
        }
    }
}
