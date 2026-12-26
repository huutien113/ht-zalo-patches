package io.github.huutien113.extension.zalo.messages;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;

public final class OfficialAccountsHelper
{
    private static final String ZALO_SYSTEM_UID = "68386082";
    private static final Map<String, String> KNOWN_OA_NAMES = new LinkedHashMap<String, String>();
    private static volatile boolean sNamesLoaded = false;

    private static volatile Method sOfficialFlagMethod = null;
    private static volatile Method sProfileCacheMethod = null;
    private static volatile Method sMessageThreadMethod = null;
    private static volatile Class<?> sConversationRowClass = null;

    private OfficialAccountsHelper()
    {
    }

    public static List filterOfficialAccounts(List items)
    {
        if (items == null)
        {
            return null;
        }
        if (items.isEmpty() == true)
        {
            return items;
        }
        boolean hideAll = ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_ALL_OA, false);
        Set<String> blocked = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_BLOCKED_UIDS, ""));
        Set<String> whitelist = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_WHITELIST_UIDS, ""));
        Set<String> known = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_KNOWN_UIDS, ""));
        boolean knownChanged = false;

        ArrayList<Object> filtered = new ArrayList<Object>(items.size());
        for (int i = 0; i < items.size(); i = i + 1)
        {
            Object item = items.get(i);
            boolean shouldHide = false;
            try
            {
                if (item != null && isConversationRow(item) == true)
                {
                    Object conversation = getFieldValue(item, "f");
                    if (conversation != null)
                    {
                        Object uidObj = getFieldValue(conversation, "b");
                        String uid = null;
                        if ((uidObj instanceof String) == true)
                        {
                            uid = (String) uidObj;
                        }
                        Object profile = getFieldValue(conversation, "a");
                        boolean official = isOfficialAccount(uid, known, profile);
                        if (official == true && uid != null && uid.isEmpty() == false)
                        {
                            if (known.add(uid) == true)
                            {
                                knownChanged = true;
                            }
                            recordKnownName(uid, profile);
                            shouldHide = shouldHideUid(uid, hideAll, blocked, whitelist);
                        }
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
            if (shouldHide == false)
            {
                filtered.add(item);
            }
        }
        if (knownChanged == true)
        {
            ZaloConfig.setString(ZaloConfig.KEY_OA_KNOWN_UIDS, joinUidSet(known));
        }
        return filtered;
    }

    public static boolean shouldSuppressNotification(Object profile, Object message)
    {
        try
        {
            if (message == null)
            {
                return false;
            }
            if (ZaloConfig.getBoolean(ZaloConfig.KEY_MUTE_OA_NOTIFICATIONS, true) == false)
            {
                return false;
            }
            String uid = messageThreadUid(message);
            if (uid == null || uid.isEmpty() == true || uid.startsWith("group_") == true)
            {
                return false;
            }
            boolean hideAll = ZaloConfig.getBoolean(ZaloConfig.KEY_HIDE_ALL_OA, false);
            Set<String> blocked = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_BLOCKED_UIDS, ""));
            Set<String> whitelist = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_WHITELIST_UIDS, ""));
            Set<String> known = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_KNOWN_UIDS, ""));
            boolean official = isOfficialAccount(uid, known, profile);
            if (official == false)
            {
                return false;
            }
            if (known.add(uid) == true)
            {
                ZaloConfig.setString(ZaloConfig.KEY_OA_KNOWN_UIDS, joinUidSet(known));
            }
            recordKnownName(uid, profile);
            return shouldHideUid(uid, hideAll, blocked, whitelist);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static boolean shouldHideUid(String uid, boolean hideAll, Set<String> blocked, Set<String> whitelist)
    {
        if (whitelist.contains(uid) == true)
        {
            return false;
        }
        if (blocked.contains(uid) == true)
        {
            return true;
        }
        if (hideAll == true)
        {
            return true;
        }
        return false;
    }

    private static boolean isOfficialAccount(String uid, Set<String> known, Object profile)
    {
        if (uid == null || uid.isEmpty() == true || uid.startsWith("group_") == true)
        {
            return false;
        }
        if (ZALO_SYSTEM_UID.equals(uid) == true)
        {
            return true;
        }
        if (known != null && known.contains(uid) == true)
        {
            return true;
        }
        if (hasOfficialFlag(cachedProfile(uid)) == true)
        {
            return true;
        }
        return hasOfficialFlag(profile);
    }

    private static boolean hasOfficialFlag(Object profile)
    {
        if (profile == null)
        {
            return false;
        }
        try
        {
            Method flag = sOfficialFlagMethod;
            if (flag == null || flag.getDeclaringClass().isInstance(profile) == false)
            {
                flag = profile.getClass().getMethod("F2");
                sOfficialFlagMethod = flag;
            }
            Object result = flag.invoke(profile);
            if ((result instanceof Boolean) == true)
            {
                return ((Boolean) result).booleanValue();
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    private static Object cachedProfile(String uid)
    {
        if (uid == null || uid.isEmpty() == true)
        {
            return null;
        }
        try
        {
            Method lookup = sProfileCacheMethod;
            if (lookup == null)
            {
                Class<?> cls = Class.forName("ank");
                lookup = cls.getMethod("l", String.class);
                sProfileCacheMethod = lookup;
            }
            return lookup.invoke(null, uid);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static String messageThreadUid(Object message)
    {
        try
        {
            Method thread = sMessageThreadMethod;
            if (thread == null || thread.getDeclaringClass().isInstance(message) == false)
            {
                thread = message.getClass().getMethod("K1");
                sMessageThreadMethod = thread;
            }
            Object uid = thread.invoke(message);
            if ((uid instanceof String) == true)
            {
                return (String) uid;
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static boolean isConversationRow(Object item)
    {
        try
        {
            Class<?> cls = sConversationRowClass;
            if (cls == null)
            {
                cls = Class.forName("gf4");
                sConversationRowClass = cls;
            }
            return cls.isInstance(item);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static Object getFieldValue(Object target, String fieldName)
    {
        if (target == null)
        {
            return null;
        }
        try
        {
            Field field = target.getClass().getField(fieldName);
            return field.get(target);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static void ensureNamesLoaded()
    {
        if (sNamesLoaded == true)
        {
            return;
        }
        synchronized (KNOWN_OA_NAMES)
        {
            if (sNamesLoaded == true)
            {
                return;
            }
            sNamesLoaded = true;
            try
            {
                String raw = ZaloConfig.getString(ZaloConfig.KEY_OA_KNOWN_NAMES, "");
                if (raw != null && raw.isEmpty() == false)
                {
                    JSONObject obj = new JSONObject(raw);
                    java.util.Iterator<String> keys = obj.keys();
                    while (keys.hasNext() == true)
                    {
                        String uid = keys.next();
                        String name = obj.optString(uid, "").trim();
                        if (uid != null && uid.isEmpty() == false && name.isEmpty() == false)
                        {
                            KNOWN_OA_NAMES.put(uid, name);
                        }
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static void persistKnownNames()
    {
        try
        {
            JSONObject obj = new JSONObject();
            synchronized (KNOWN_OA_NAMES)
            {
                for (Map.Entry<String, String> entry : KNOWN_OA_NAMES.entrySet())
                {
                    obj.put(entry.getKey(), entry.getValue());
                }
            }
            ZaloConfig.setString(ZaloConfig.KEY_OA_KNOWN_NAMES, obj.toString());
        }
        catch (Throwable ignored)
        {
        }
    }

    private static String extractProfileName(Object profile)
    {
        if (profile == null)
        {
            return null;
        }
        String[] fieldNames = new String[] { "displayName", "zaloName", "e", "d", "c" };
        Class<?> cls = profile.getClass();
        for (int i = 0; i < fieldNames.length; i = i + 1)
        {
            try
            {
                Field field = cls.getField(fieldNames[i]);
                Object val = field.get(profile);
                if ((val instanceof String) == true)
                {
                    String name = ((String) val).trim();
                    if (name.isEmpty() == false)
                    {
                        return name;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        String[] methodNames = new String[] { "getDisplayName", "getZaloName" };
        for (int i = 0; i < methodNames.length; i = i + 1)
        {
            try
            {
                Method method = cls.getMethod(methodNames[i]);
                Object val = method.invoke(profile);
                if ((val instanceof String) == true)
                {
                    String name = ((String) val).trim();
                    if (name.isEmpty() == false)
                    {
                        return name;
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }
        return null;
    }

    private static void recordKnownName(String uid, Object profile)
    {
        if (uid == null || uid.isEmpty() == true || profile == null)
        {
            return;
        }
        ensureNamesLoaded();
        String name = extractProfileName(profile);
        if (name == null || name.isEmpty() == true)
        {
            return;
        }
        boolean changed = false;
        synchronized (KNOWN_OA_NAMES)
        {
            String oldName = KNOWN_OA_NAMES.get(uid);
            if (name.equals(oldName) == false)
            {
                KNOWN_OA_NAMES.put(uid, name);
                changed = true;
            }
        }
        if (changed == true)
        {
            persistKnownNames();
        }
    }

    private static String getKnownName(String uid)
    {
        ensureNamesLoaded();
        String name = null;
        synchronized (KNOWN_OA_NAMES)
        {
            name = KNOWN_OA_NAMES.get(uid);
        }
        if (name != null && name.isEmpty() == false)
        {
            return name;
        }
        return null;
    }

    private static String getDisplayName(String uid)
    {
        String name = getKnownName(uid);
        if (name != null && name.isEmpty() == false)
        {
            return name + " (" + uid + ")";
        }
        return uid;
    }

    private static Set<String> parseUidSet(String raw)
    {
        LinkedHashSet<String> result = new LinkedHashSet<String>();
        if (raw == null || raw.isEmpty() == true)
        {
            return result;
        }
        String[] parts = raw.split(",");
        for (int i = 0; i < parts.length; i = i + 1)
        {
            String item = parts[i].trim();
            if (item.isEmpty() == false)
            {
                result.add(item);
            }
        }
        return result;
    }

    private static String joinUidSet(Set<String> values)
    {
        StringBuilder sb = new StringBuilder();
        ArrayList<String> list = new ArrayList<String>(values);
        Collections.sort(list);
        for (int i = 0; i < list.size(); i = i + 1)
        {
            if (i > 0)
            {
                sb.append(",");
            }
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    public static void openManageDialog(final Context context)
    {
        if (context == null)
        {
            return;
        }
        Context target = findActivity(context);
        if (target == null)
        {
            target = context;
        }
        OaManageDialog dialogHelper = new OaManageDialog(target);
        dialogHelper.show();
    }

    private static int getPriority(String uid, Set<String> blocked, Set<String> whitelist)
    {
        if (blocked.contains(uid) == true)
        {
            return 0;
        }
        if (whitelist.contains(uid) == true)
        {
            return 1;
        }
        return 2;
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

    private static final class OaManageDialog
    {
        private static final int COLOR_BLOCK_TEXT = 0xFFD32F2F;
        private static final int COLOR_ALLOW_TEXT = 0xFF2E7D32;

        private final Context context;
        private final int colorPrimary;
        private final int colorSecondary;
        private final int colorAccent;
        private final int colorBackground;
        private final int colorDivider;
        private final int colorCard;
        private final LinearLayout listContainer;
        private Dialog dialog = null;
        private TextView countBadge = null;
        private TextView footerNote = null;
        private String currentQuery = "";

        OaManageDialog(Context context)
        {
            this.context = context;
            this.listContainer = new LinearLayout(context);
            this.listContainer.setOrientation(LinearLayout.VERTICAL);
            this.colorPrimary = resolveColor(android.R.attr.textColorPrimary, -15658735);
            this.colorSecondary = resolveColor(android.R.attr.textColorSecondary, -9079435);
            this.colorAccent = resolveColor(android.R.attr.colorAccent, -16750337);
            int bgFallback = resolveColor(android.R.attr.colorBackground, -1);
            this.colorBackground = resolveColor(android.R.attr.colorBackgroundFloating, bgFallback);
            this.colorDivider = withAlpha(this.colorSecondary, 0.16f);
            this.colorCard = withAlpha(this.colorPrimary, 0.05f);
        }

        void show()
        {
            boolean english = ZaloStrings.isEnglish(this.context);

            LinearLayout root = new LinearLayout(this.context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(rounded(this.colorBackground, dp(24), withAlpha(this.colorPrimary, 0.08f)));
            root.setClipToOutline(true);

            root.addView(buildHeader(english));
            root.addView(buildDivider());
            root.addView(buildSearchBar(english));
            root.addView(buildDivider());

            ScrollView scroll = new ScrollView(this.context);
            scroll.setFillViewport(true);
            scroll.setClipToPadding(false);
            scroll.setPadding(dp(12), dp(8), dp(12), dp(8));
            scroll.addView(this.listContainer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
            root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));

            root.addView(buildDivider());
            root.addView(buildFooter(english));

            this.dialog = new Dialog(this.context);
            this.dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            this.dialog.setContentView(root);
            this.dialog.setCanceledOnTouchOutside(true);
            this.dialog.show();

            Window window = this.dialog.getWindow();
            if (window != null)
            {
                window.setBackgroundDrawable(new ColorDrawable(0));
                WindowManager.LayoutParams params = window.getAttributes();
                params.dimAmount = 0.55f;
                params.flags = params.flags | WindowManager.LayoutParams.FLAG_DIM_BEHIND;
                window.setAttributes(params);

                int screenWidth = this.context.getResources().getDisplayMetrics().widthPixels;
                int screenHeight = this.context.getResources().getDisplayMetrics().heightPixels;
                int width = (int) (screenWidth * 0.92f);
                int height = (int) (screenHeight * 0.72f);
                window.setLayout(width, height);
            }

            refresh();
        }

        private View buildHeader(boolean english)
        {
            LinearLayout header = new LinearLayout(this.context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(20), dp(18), dp(12), dp(14));

            LinearLayout titles = new LinearLayout(this.context);
            titles.setOrientation(LinearLayout.VERTICAL);
            titles.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

            LinearLayout titleRow = new LinearLayout(this.context);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView title = new TextView(this.context);
            title.setText(ZaloStrings.tr(this.context, "oaManageListTitle"));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.0f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title.setTextColor(this.colorPrimary);
            title.setSingleLine(true);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            titleParams.setMarginEnd(dp(8));
            titleRow.addView(title, titleParams);

            this.countBadge = new TextView(this.context);
            this.countBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
            this.countBadge.setTypeface(Typeface.DEFAULT_BOLD);
            this.countBadge.setTextColor(Color.WHITE);
            this.countBadge.setGravity(Gravity.CENTER);
            this.countBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
            this.countBadge.setBackground(rounded(this.colorAccent, dp(20), 0));
            this.countBadge.setText("0");
            titleRow.addView(this.countBadge);

            titles.addView(titleRow);

            TextView subtitle = new TextView(this.context);
            subtitle.setText(ZaloStrings.tr(this.context, "oaManageListDesc"));
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
            subtitle.setTextColor(this.colorSecondary);
            subtitle.setPadding(0, dp(2), 0, 0);
            titles.addView(subtitle);

            header.addView(titles);

            TextView addBtn = new TextView(this.context);
            if (english == true)
            {
                addBtn.setText("+ Add");
            }
            else
            {
                addBtn.setText("+ Thêm");
            }
            addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            addBtn.setTypeface(Typeface.DEFAULT_BOLD);
            addBtn.setTextColor(this.colorAccent);
            addBtn.setGravity(Gravity.CENTER);
            addBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
            addBtn.setBackground(rounded(withAlpha(this.colorAccent, 0.14f), dp(20), 0));
            addBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    openAddUidDialog();
                }
            });
            LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            addParams.setMarginStart(dp(6));
            addParams.setMarginEnd(dp(2));
            header.addView(addBtn, addParams);

            TextView close = new TextView(this.context);
            close.setText("✕");
            close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.0f);
            close.setTextColor(this.colorSecondary);
            close.setGravity(Gravity.CENTER);
            close.setBackground(borderlessBackground());
            close.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    dismiss();
                }
            });
            header.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));

            return header;
        }

        private View buildSearchBar(boolean english)
        {
            LinearLayout wrapper = new LinearLayout(this.context);
            wrapper.setOrientation(LinearLayout.HORIZONTAL);
            wrapper.setGravity(Gravity.CENTER_VERTICAL);
            wrapper.setPadding(dp(12), dp(10), dp(12), dp(10));

            EditText searchInput = new EditText(this.context);
            if (english == true)
            {
                searchInput.setHint("Search by OA name or UID...");
            }
            else
            {
                searchInput.setHint("Tìm theo tên OA hoặc UID...");
            }
            searchInput.setSingleLine(true);
            searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            searchInput.setTextColor(this.colorPrimary);
            searchInput.setHintTextColor(this.colorSecondary);
            searchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
            searchInput.setBackground(rounded(this.colorCard, dp(14), withAlpha(this.colorSecondary, 0.2f)));
            searchInput.addTextChangedListener(new TextWatcher()
            {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after)
                {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count)
                {
                    if (s == null)
                    {
                        currentQuery = "";
                    }
                    else
                    {
                        currentQuery = s.toString().trim().toLowerCase();
                    }
                    refresh();
                }

                @Override
                public void afterTextChanged(Editable s)
                {
                }
            });

            wrapper.addView(searchInput, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            return wrapper;
        }

        private View buildFooter(boolean english)
        {
            LinearLayout footer = new LinearLayout(this.context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setPadding(dp(20), dp(8), dp(12), dp(12));

            this.footerNote = new TextView(this.context);
            this.footerNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
            this.footerNote.setTextColor(this.colorSecondary);
            this.footerNote.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
            footer.addView(this.footerNote);

            TextView done = new TextView(this.context);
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
            View divider = new View(this.context);
            divider.setBackgroundColor(this.colorDivider);
            divider.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
            return divider;
        }

        private void refresh()
        {
            this.listContainer.removeAllViews();

            Set<String> allSet = new LinkedHashSet<String>();
            allSet.addAll(parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_KNOWN_UIDS, "")));
            allSet.addAll(parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_BLOCKED_UIDS, "")));
            allSet.addAll(parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_WHITELIST_UIDS, "")));

            final Set<String> blocked = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_BLOCKED_UIDS, ""));
            final Set<String> whitelist = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_WHITELIST_UIDS, ""));

            ArrayList<String> allUids = new ArrayList<String>(allSet);
            Collections.sort(allUids, new java.util.Comparator<String>()
            {
                @Override
                public int compare(String a, String b)
                {
                    int pa = getPriority(a, blocked, whitelist);
                    int pb = getPriority(b, blocked, whitelist);
                    if (pa != pb)
                    {
                        return pa - pb;
                    }
                    return getDisplayName(a).compareToIgnoreCase(getDisplayName(b));
                }
            });

            if (this.countBadge != null)
            {
                this.countBadge.setText(String.valueOf(allUids.size()));
            }

            boolean english = ZaloStrings.isEnglish(this.context);
            if (this.footerNote != null)
            {
                int blockedCount = 0;
                int allowCount = 0;
                for (int i = 0; i < allUids.size(); i = i + 1)
                {
                    String id = allUids.get(i);
                    if (blocked.contains(id) == true)
                    {
                        blockedCount = blockedCount + 1;
                    }
                    else if (whitelist.contains(id) == true)
                    {
                        allowCount = allowCount + 1;
                    }
                }
                if (english == true)
                {
                    this.footerNote.setText(blockedCount + " blocked • " + allowCount + " whitelisted");
                }
                else
                {
                    this.footerNote.setText(blockedCount + " đã chặn • " + allowCount + " ngoại lệ");
                }
            }

            if (allUids.isEmpty() == true)
            {
                this.listContainer.addView(createEmptyState(false, english));
                return;
            }

            ArrayList<String> filtered = new ArrayList<String>();
            for (int i = 0; i < allUids.size(); i = i + 1)
            {
                String uid = allUids.get(i);
                if (this.currentQuery.isEmpty() == true)
                {
                    filtered.add(uid);
                }
                else
                {
                    String uidLower = uid.toLowerCase();
                    String knownName = getKnownName(uid);
                    String nameLower = "";
                    if (knownName != null)
                    {
                        nameLower = knownName.toLowerCase();
                    }
                    if (uidLower.contains(this.currentQuery) == true || nameLower.contains(this.currentQuery) == true)
                    {
                        filtered.add(uid);
                    }
                }
            }

            if (filtered.isEmpty() == true)
            {
                this.listContainer.addView(createEmptyState(true, english));
                return;
            }

            for (int i = 0; i < filtered.size(); i = i + 1)
            {
                String uid = filtered.get(i);
                this.listContainer.addView(createRow(uid, blocked, whitelist));
            }
        }

        private View createEmptyState(boolean isSearchEmpty, boolean english)
        {
            LinearLayout empty = new LinearLayout(this.context);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(36), dp(24), dp(36));
            empty.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            ImageView icon = new ImageView(this.context);
            if (isSearchEmpty == true)
            {
                icon.setImageResource(android.R.drawable.ic_menu_search);
            }
            else
            {
                icon.setImageResource(android.R.drawable.ic_menu_agenda);
            }
            icon.setColorFilter(this.colorSecondary);
            icon.setAlpha(0.4f);
            empty.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));

            TextView title = new TextView(this.context);
            if (isSearchEmpty == true)
            {
                if (english == true)
                {
                    title.setText("No matching OA found");
                }
                else
                {
                    title.setText("Không tìm thấy OA phù hợp");
                }
            }
            else
            {
                if (english == true)
                {
                    title.setText("No OAs detected yet");
                }
                else
                {
                    title.setText("Chưa phát hiện OA nào");
                }
            }
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title.setTextColor(this.colorPrimary);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, dp(12), 0, 0);
            empty.addView(title);

            TextView hint = new TextView(this.context);
            if (isSearchEmpty == true)
            {
                if (english == true)
                {
                    hint.setText("Try another name or UID.");
                }
                else
                {
                    hint.setText("Thử từ khóa tên hoặc UID khác.");
                }
            }
            else
            {
                hint.setText(ZaloStrings.tr(this.context, "oaManageEmptyDesc"));
            }
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
            hint.setTextColor(this.colorSecondary);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, dp(4), 0, 0);
            empty.addView(hint);

            return empty;
        }

        private View createRow(final String uid, Set<String> blocked, Set<String> whitelist)
        {
            LinearLayout card = new LinearLayout(this.context);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(14), dp(12), dp(12), dp(12));
            card.setBackground(rounded(this.colorCard, dp(16), 0));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardParams.setMargins(0, 0, 0, dp(8));
            card.setLayoutParams(cardParams);

            LinearLayout info = new LinearLayout(this.context);
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            infoParams.setMarginEnd(dp(10));
            info.setLayoutParams(infoParams);

            String knownName = getKnownName(uid);
            TextView title = new TextView(this.context);
            if (knownName != null && knownName.isEmpty() == false)
            {
                title.setText(knownName);
            }
            else
            {
                title.setText(uid);
            }
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title.setTextColor(this.colorPrimary);
            info.addView(title);

            TextView meta = new TextView(this.context);
            if (knownName != null && knownName.isEmpty() == false)
            {
                meta.setText("UID: " + uid);
            }
            else
            {
                meta.setText("Official Account");
            }
            meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            meta.setTextColor(this.colorSecondary);
            meta.setPadding(0, dp(2), 0, 0);
            info.addView(meta);

            card.addView(info);

            String pillLabel = ZaloStrings.tr(this.context, "oaStateDefault");
            int pillTextColor = this.colorSecondary;
            int pillBgColor = withAlpha(this.colorSecondary, 0.14f);

            if (blocked.contains(uid) == true)
            {
                pillLabel = ZaloStrings.tr(this.context, "oaStateBlock");
                pillTextColor = COLOR_BLOCK_TEXT;
                pillBgColor = withAlpha(COLOR_BLOCK_TEXT, 0.14f);
            }
            else if (whitelist.contains(uid) == true)
            {
                pillLabel = ZaloStrings.tr(this.context, "oaStateAllow");
                pillTextColor = COLOR_ALLOW_TEXT;
                pillBgColor = withAlpha(COLOR_ALLOW_TEXT, 0.14f);
            }

            TextView statusPill = new TextView(this.context);
            statusPill.setText(pillLabel);
            statusPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            statusPill.setTypeface(Typeface.DEFAULT_BOLD);
            statusPill.setTextColor(pillTextColor);
            statusPill.setGravity(Gravity.CENTER);
            statusPill.setPadding(dp(10), dp(5), dp(10), dp(5));
            statusPill.setBackground(rounded(pillBgColor, dp(20), 0));
            card.addView(statusPill);

            card.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    openItemRuleDialog(uid);
                }
            });

            return card;
        }

        private void openItemRuleDialog(final String uid)
        {
            final Set<String> blocked = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_BLOCKED_UIDS, ""));
            final Set<String> whitelist = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_WHITELIST_UIDS, ""));

            int current = 0;
            if (blocked.contains(uid) == true)
            {
                current = 1;
            }
            else if (whitelist.contains(uid) == true)
            {
                current = 2;
            }

            final Dialog ruleDialog = new Dialog(this.context);
            ruleDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout root = new LinearLayout(this.context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(rounded(this.colorBackground, dp(24), withAlpha(this.colorPrimary, 0.08f)));
            root.setClipToOutline(true);

            LinearLayout header = new LinearLayout(this.context);
            header.setOrientation(LinearLayout.VERTICAL);
            header.setPadding(dp(20), dp(18), dp(20), dp(12));

            TextView title = new TextView(this.context);
            String knownName = getKnownName(uid);
            if (knownName != null && knownName.isEmpty() == false)
            {
                title.setText(knownName);
            }
            else
            {
                title.setText(uid);
            }
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.0f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title.setTextColor(this.colorPrimary);
            header.addView(title);

            if (knownName != null && knownName.isEmpty() == false)
            {
                TextView sub = new TextView(this.context);
                sub.setText("UID: " + uid);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
                sub.setTextColor(this.colorSecondary);
                sub.setPadding(0, dp(2), 0, 0);
                header.addView(sub);
            }

            root.addView(header);
            root.addView(buildDivider());

            LinearLayout choicesBox = new LinearLayout(this.context);
            choicesBox.setOrientation(LinearLayout.VERTICAL);
            choicesBox.setPadding(dp(12), dp(12), dp(12), dp(8));

            String[] labels = new String[]
            {
                ZaloStrings.tr(this.context, "oaStateDefault"),
                ZaloStrings.tr(this.context, "oaStateBlock"),
                ZaloStrings.tr(this.context, "oaStateAllow")
            };
            int[] colors = new int[]
            {
                this.colorSecondary,
                COLOR_BLOCK_TEXT,
                COLOR_ALLOW_TEXT
            };

            for (int i = 0; i < labels.length; i = i + 1)
            {
                final int choiceIndex = i;
                boolean selected = false;
                if (current == i)
                {
                    selected = true;
                }

                LinearLayout row = new LinearLayout(this.context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(12), dp(14), dp(12));
                if (selected == true)
                {
                    row.setBackground(rounded(withAlpha(colors[i], 0.14f), dp(14), colors[i]));
                }
                else
                {
                    row.setBackground(rounded(this.colorCard, dp(14), 0));
                }
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rowParams.setMargins(0, 0, 0, dp(8));
                row.setLayoutParams(rowParams);

                View dot = new View(this.context);
                dot.setBackground(rounded(colors[i], dp(10), 0));
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
                dotParams.setMarginEnd(dp(10));
                row.addView(dot, dotParams);

                TextView label = new TextView(this.context);
                label.setText(labels[i]);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
                label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                label.setTextColor(this.colorPrimary);
                label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
                row.addView(label);

                if (selected == true)
                {
                    TextView check = new TextView(this.context);
                    check.setText("✓");
                    check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
                    check.setTypeface(Typeface.DEFAULT_BOLD);
                    check.setTextColor(colors[i]);
                    row.addView(check);
                }

                row.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        blocked.remove(uid);
                        whitelist.remove(uid);
                        if (choiceIndex == 1)
                        {
                            blocked.add(uid);
                        }
                        else if (choiceIndex == 2)
                        {
                            whitelist.add(uid);
                        }
                        ZaloConfig.setString(ZaloConfig.KEY_OA_BLOCKED_UIDS, joinUidSet(blocked));
                        ZaloConfig.setString(ZaloConfig.KEY_OA_WHITELIST_UIDS, joinUidSet(whitelist));
                        ruleDialog.dismiss();
                        Toast.makeText(context, ZaloStrings.tr(context, "oaRuleSavedToast"), Toast.LENGTH_SHORT).show();
                        refresh();
                    }
                });

                choicesBox.addView(row);
            }

            root.addView(choicesBox);
            root.addView(buildDivider());

            LinearLayout footer = new LinearLayout(this.context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.END);
            footer.setPadding(dp(12), dp(6), dp(12), dp(10));

            TextView cancelBtn = new TextView(this.context);
            cancelBtn.setText(ZaloStrings.tr(this.context, "cancel"));
            cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
            cancelBtn.setTextColor(this.colorSecondary);
            cancelBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
            cancelBtn.setBackground(borderlessBackground());
            cancelBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    ruleDialog.dismiss();
                }
            });
            footer.addView(cancelBtn);
            root.addView(footer);

            ruleDialog.setContentView(root);
            ruleDialog.setCanceledOnTouchOutside(true);
            ruleDialog.show();

            Window window = ruleDialog.getWindow();
            if (window != null)
            {
                window.setBackgroundDrawable(new ColorDrawable(0));
                WindowManager.LayoutParams params = window.getAttributes();
                params.dimAmount = 0.55f;
                params.flags = params.flags | WindowManager.LayoutParams.FLAG_DIM_BEHIND;
                window.setAttributes(params);

                int screenWidth = this.context.getResources().getDisplayMetrics().widthPixels;
                int width = (int) (screenWidth * 0.84f);
                window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            }
        }

        private void openAddUidDialog()
        {
            final Dialog addDialog = new Dialog(this.context);
            addDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout root = new LinearLayout(this.context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(rounded(this.colorBackground, dp(24), withAlpha(this.colorPrimary, 0.08f)));
            root.setClipToOutline(true);

            LinearLayout header = new LinearLayout(this.context);
            header.setOrientation(LinearLayout.VERTICAL);
            header.setPadding(dp(20), dp(18), dp(20), dp(12));

            TextView title = new TextView(this.context);
            title.setText(ZaloStrings.tr(this.context, "oaAddUidTitle"));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.0f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title.setTextColor(this.colorPrimary);
            header.addView(title);
            root.addView(header);
            root.addView(buildDivider());

            LinearLayout body = new LinearLayout(this.context);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(16), dp(14), dp(16), dp(14));

            final EditText input = new EditText(this.context);
            input.setHint(ZaloStrings.tr(this.context, "oaAddUidHint"));
            input.setSingleLine(true);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            input.setTextColor(this.colorPrimary);
            input.setHintTextColor(this.colorSecondary);
            input.setPadding(dp(14), dp(12), dp(14), dp(12));
            input.setBackground(rounded(this.colorCard, dp(14), withAlpha(this.colorSecondary, 0.2f)));
            body.addView(input, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            root.addView(body);
            root.addView(buildDivider());

            LinearLayout footer = new LinearLayout(this.context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.END);
            footer.setPadding(dp(12), dp(6), dp(12), dp(10));

            TextView cancelBtn = new TextView(this.context);
            cancelBtn.setText(ZaloStrings.tr(this.context, "cancel"));
            cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
            cancelBtn.setTextColor(this.colorSecondary);
            cancelBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
            cancelBtn.setBackground(borderlessBackground());
            cancelBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    addDialog.dismiss();
                }
            });
            footer.addView(cancelBtn);

            TextView saveBtn = new TextView(this.context);
            saveBtn.setText(ZaloStrings.tr(this.context, "save"));
            saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.0f);
            saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
            saveBtn.setTextColor(this.colorAccent);
            saveBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
            saveBtn.setBackground(borderlessBackground());
            saveBtn.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    String uid = input.getText().toString().trim();
                    if (uid.isEmpty() == true)
                    {
                        return;
                    }
                    Set<String> known = parseUidSet(ZaloConfig.getString(ZaloConfig.KEY_OA_KNOWN_UIDS, ""));
                    known.add(uid);
                    ZaloConfig.setString(ZaloConfig.KEY_OA_KNOWN_UIDS, joinUidSet(known));
                    addDialog.dismiss();
                    refresh();
                    openItemRuleDialog(uid);
                }
            });
            footer.addView(saveBtn);
            root.addView(footer);

            addDialog.setContentView(root);
            addDialog.setCanceledOnTouchOutside(true);
            addDialog.show();

            Window window = addDialog.getWindow();
            if (window != null)
            {
                window.setBackgroundDrawable(new ColorDrawable(0));
                WindowManager.LayoutParams params = window.getAttributes();
                params.dimAmount = 0.55f;
                params.flags = params.flags | WindowManager.LayoutParams.FLAG_DIM_BEHIND;
                window.setAttributes(params);

                int screenWidth = this.context.getResources().getDisplayMetrics().widthPixels;
                int width = (int) (screenWidth * 0.84f);
                window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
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
            if (this.context.getTheme().resolveAttribute(attribute, value, true) == true)
            {
                if (value.resourceId != 0)
                {
                    return this.context.getColor(value.resourceId);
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
                if (this.context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true) == true && value.resourceId != 0)
                {
                    return this.context.getDrawable(value.resourceId);
                }
                return null;
            }
            catch (Throwable ignored)
            {
                return null;
            }
        }

        private int dp(int value)
        {
            float density = this.context.getResources().getDisplayMetrics().density;
            return Math.round(value * density);
        }

        private static int withAlpha(int color, float alpha)
        {
            int a = (int) (alpha * 255.0f);
            int red = Color.red(color);
            int green = Color.green(color);
            int blue = Color.blue(color);
            return Color.argb(a, red, green, blue);
        }
    }
}
