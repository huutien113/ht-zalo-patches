package io.github.huutien113.extension.zalo.settings;

import android.content.Context;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.chat.ScheduledMessageHelper;
import io.github.huutien113.extension.zalo.media.CustomRingtoneHelper;
import io.github.huutien113.extension.zalo.messages.OfficialAccountsHelper;
import io.github.huutien113.extension.zalo.privacy.PrivacyHookHelper;
import io.github.huutien113.extension.zalo.ui.AccentColorDialog;
import io.github.huutien113.extension.zalo.ui.CallRecordingsDialog;
import io.github.huutien113.extension.zalo.ui.CustomBackgroundHelper;

public final class SettingsRegistry
{
    public static final int TYPE_SWITCH = 1;
    public static final int TYPE_OPTION = 2;
    public static final int TYPE_BUTTON = 3;
    public static final int TYPE_TEXT = 4;

    public interface StringProvider
    {
        String get();
    }

    public interface BooleanProvider
    {
        boolean get();
    }

    public interface OnBooleanChanged
    {
        void onChanged(boolean value);
    }

    public static final class FeatureItem
    {
        public final int type;
        public final String key;
        public final String title;
        public final String description;
        public final boolean defaultBool;
        public final boolean requiresRestart;
        public final Runnable onClick;
        public final StringProvider titleProvider;
        public final StringProvider descriptionProvider;
        public final BooleanProvider enabledProvider;
        public final OnBooleanChanged onSwitchChanged;

        public FeatureItem(
            int type,
            String key,
            String title,
            String description,
            boolean defaultBool,
            boolean requiresRestart,
            Runnable onClick
        )
        {
            this(type, key, title, description, defaultBool, requiresRestart, onClick, null, null, null, null);
        }

        public FeatureItem(
            int type,
            String key,
            String title,
            String description,
            boolean defaultBool,
            boolean requiresRestart,
            Runnable onClick,
            StringProvider titleProvider,
            StringProvider descriptionProvider,
            BooleanProvider enabledProvider,
            OnBooleanChanged onSwitchChanged
        )
        {
            this.type = type;
            this.key = key;
            this.title = title;
            this.description = description;
            this.defaultBool = defaultBool;
            this.requiresRestart = requiresRestart;
            this.onClick = onClick;
            this.titleProvider = titleProvider;
            this.descriptionProvider = descriptionProvider;
            this.enabledProvider = enabledProvider;
            this.onSwitchChanged = onSwitchChanged;
        }
    }

    public static final class SubCategory
    {
        public final String title;
        public final List<FeatureItem> items;

        public SubCategory(String title, List<FeatureItem> items)
        {
            this.title = title;
            this.items = items;
        }
    }

    public static final class Category
    {
        public final String id;
        public final String title;
        public final String description;
        public final List<SubCategory> subCategories;

        public Category(String id, String title, String description, List<SubCategory> subCategories)
        {
            this.id = id;
            this.title = title;
            this.description = description;
            this.subCategories = subCategories;
        }
    }

    private static final LinkedHashSet<String> ENABLED_PATCHES = new LinkedHashSet<String>();
    private static volatile boolean sRegistered = false;
    private static volatile String sAnchorKey = "";
    private static volatile String sAnchorVal = "";

    private SettingsRegistry()
    {
    }

    public static synchronized void ensureRegistered()
    {
        if (sRegistered == true)
        {
            return;
        }
        sRegistered = true;
        registerBuiltInConfig();
        if (ENABLED_PATCHES.contains("night_owl") == true)
        {
            PrivacyHookHelper.ensureInitialized();
        }
    }

    public static void registerBuiltInConfig()
    {
        String patchKey = sAnchorKey;
        String metaValue = sAnchorVal;
        if (patchKey != null && patchKey.length() > 0 && metaValue != null)
        {
            enablePatch(patchKey);
            SettingsBridge.setMeta(patchKey, metaValue);
        }
    }

    public static void enablePatch(String patchKey)
    {
        if (patchKey == null || patchKey.length() == 0)
        {
            return;
        }
        ENABLED_PATCHES.add(patchKey);
    }

    public static boolean isPatchEnabled(String patchKey)
    {
        ensureRegistered();
        return ENABLED_PATCHES.contains(patchKey);
    }

    private static String getNightOwlStatusText(Context context)
    {
        if (ZaloConfig.getBoolean(ZaloConfig.KEY_NIGHT_OWL_ENABLED, false) == false)
        {
            return ZaloStrings.tr(context, "nightOwlStatusDisabled");
        }
        String start = ZaloConfig.formatMinutesHHmm(ZaloConfig.getNightOwlStartMinutes());
        String end = ZaloConfig.formatMinutesHHmm(ZaloConfig.getNightOwlEndMinutes());
        if (ZaloConfig.isNightOwlActiveNow() == true)
        {
            return ZaloStrings.trFormat(context, "nightOwlStatusActive", start, end);
        }
        return ZaloStrings.trFormat(context, "nightOwlStatusWaiting", start, end);
    }

    public static Category buildNightOwlCategory(final Context context)
    {
        BooleanProvider nightOwlEnabledProvider = new BooleanProvider()
        {
            @Override
            public boolean get()
            {
                return ZaloConfig.getBoolean(ZaloConfig.KEY_NIGHT_OWL_ENABLED, false);
            }
        };

        OnBooleanChanged refreshViewsOnChange = new OnBooleanChanged()
        {
            @Override
            public void onChanged(boolean value)
            {
                PrivacyHookHelper.ensureInitialized();
                SettingsBridge.refreshFeatureViews();
            }
        };

        ArrayList<FeatureItem> scheduleItems = new ArrayList<FeatureItem>();
        scheduleItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_NIGHT_OWL_ENABLED,
                ZaloStrings.tr(context, "nightOwlEnableTitle"),
                ZaloStrings.tr(context, "nightOwlEnableDesc"),
                false,
                false,
                null,
                null,
                null,
                null,
                refreshViewsOnChange
            )
        );
        scheduleItems.add(
            new FeatureItem(
                TYPE_OPTION,
                "",
                ZaloStrings.tr(context, "nightOwlStartTimeTitle"),
                ZaloConfig.formatMinutesHHmm(ZaloConfig.getNightOwlStartMinutes()),
                false,
                false,
                new Runnable()
                {
                    @Override
                    public void run()
                    {
                        SettingsBridge.showNightOwlTimePicker(
                            context,
                            ZaloStrings.tr(context, "nightOwlStartTimeTitle"),
                            ZaloConfig.getNightOwlStartMinutes(),
                            new SettingsBridge.IntCallback()
                            {
                                @Override
                                public void onSelected(int totalMinutes)
                                {
                                    ZaloConfig.setNightOwlStartMinutes(totalMinutes);
                                    SettingsBridge.refreshFeatureViews();
                                }
                            }
                        );
                    }
                },
                null,
                new StringProvider()
                {
                    @Override
                    public String get()
                    {
                        return ZaloConfig.formatMinutesHHmm(ZaloConfig.getNightOwlStartMinutes());
                    }
                },
                nightOwlEnabledProvider,
                null
            )
        );
        scheduleItems.add(
            new FeatureItem(
                TYPE_OPTION,
                "",
                ZaloStrings.tr(context, "nightOwlEndTimeTitle"),
                ZaloConfig.formatMinutesHHmm(ZaloConfig.getNightOwlEndMinutes()),
                false,
                false,
                new Runnable()
                {
                    @Override
                    public void run()
                    {
                        SettingsBridge.showNightOwlTimePicker(
                            context,
                            ZaloStrings.tr(context, "nightOwlEndTimeTitle"),
                            ZaloConfig.getNightOwlEndMinutes(),
                            new SettingsBridge.IntCallback()
                            {
                                @Override
                                public void onSelected(int totalMinutes)
                                {
                                    ZaloConfig.setNightOwlEndMinutes(totalMinutes);
                                    SettingsBridge.refreshFeatureViews();
                                }
                            }
                        );
                    }
                },
                null,
                new StringProvider()
                {
                    @Override
                    public String get()
                    {
                        return ZaloConfig.formatMinutesHHmm(ZaloConfig.getNightOwlEndMinutes());
                    }
                },
                nightOwlEnabledProvider,
                null
            )
        );
        scheduleItems.add(
            new FeatureItem(
                TYPE_TEXT,
                "",
                getNightOwlStatusText(context),
                "",
                false,
                false,
                null,
                new StringProvider()
                {
                    @Override
                    public String get()
                    {
                        return getNightOwlStatusText(context);
                    }
                },
                null,
                null,
                null
            )
        );

        ArrayList<FeatureItem> featureItems = new ArrayList<FeatureItem>();
        featureItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_NIGHT_OWL_SILENT_TYPING,
                ZaloStrings.tr(context, "silentTypingTitle"),
                "",
                true,
                false,
                null,
                null,
                null,
                nightOwlEnabledProvider,
                null
            )
        );
        featureItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_NIGHT_OWL_BLOCK_SEEN,
                ZaloStrings.tr(context, "blockSendSeenTitle"),
                "",
                true,
                false,
                null,
                null,
                null,
                nightOwlEnabledProvider,
                null
            )
        );
        featureItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_NIGHT_OWL_HIDE_DELIVERY,
                ZaloStrings.tr(context, "hideDeliveryReceiptsTitle"),
                "",
                true,
                false,
                null,
                null,
                null,
                nightOwlEnabledProvider,
                null
            )
        );
        featureItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_NIGHT_OWL_HIDE_ONLINE,
                ZaloStrings.tr(context, "viewOnlinePrivatelyTitle"),
                "",
                true,
                false,
                null,
                null,
                null,
                nightOwlEnabledProvider,
                null
            )
        );
        featureItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_NIGHT_OWL_ANON_STORY,
                ZaloStrings.tr(context, "viewStoriesAnonymouslyTitle"),
                "",
                true,
                false,
                null,
                null,
                null,
                nightOwlEnabledProvider,
                null
            )
        );
        featureItems.add(
            new FeatureItem(
                TYPE_TEXT,
                "",
                ZaloStrings.tr(context, "nightOwlNoteLabel"),
                "",
                false,
                false,
                null
            )
        );

        ArrayList<SubCategory> subCategories = new ArrayList<SubCategory>();
        subCategories.add(new SubCategory(ZaloStrings.tr(context, "nightOwlScheduleSubCategoryTitle"), scheduleItems));
        subCategories.add(new SubCategory(ZaloStrings.tr(context, "nightOwlFeaturesSubCategoryTitle"), featureItems));

        return new Category(
            "night_owl",
            ZaloStrings.tr(context, "nightOwlTitle"),
            ZaloStrings.tr(context, "nightOwlDesc"),
            subCategories
        );
    }

    public static List<Category> buildCategories(final Context context)
    {
        ensureRegistered();
        ArrayList<Category> categories = new ArrayList<Category>();

        ArrayList<SubCategory> privacySubCategories = new ArrayList<SubCategory>();
        if (isPatchEnabled("night_owl") == true)
        {
            final Category nightOwlCategory = buildNightOwlCategory(context);
            ArrayList<FeatureItem> nightOwlItems = new ArrayList<FeatureItem>();
            nightOwlItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "nightOwlTitle"),
                    ZaloStrings.tr(context, "nightOwlDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.openCustomSubCategory(nightOwlCategory);
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            if (ZaloConfig.getBoolean(ZaloConfig.KEY_NIGHT_OWL_ENABLED, false) == true)
                            {
                                return getNightOwlStatusText(context);
                            }
                            return ZaloStrings.tr(context, "nightOwlDesc");
                        }
                    },
                    null,
                    null
                )
            );
            privacySubCategories.add(new SubCategory("", nightOwlItems));
        }

        ArrayList<FeatureItem> statusItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("hide_typing") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_SILENT_TYPING,
                    ZaloStrings.tr(context, "silentTypingTitle"),
                    ZaloStrings.tr(context, "silentTypingDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("hide_seen") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_BLOCK_SEND_SEEN,
                    ZaloStrings.tr(context, "blockSendSeenTitle"),
                    ZaloStrings.tr(context, "blockSendSeenDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("hide_delivery") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_DELIVERY_RECEIPTS,
                    ZaloStrings.tr(context, "hideDeliveryReceiptsTitle"),
                    ZaloStrings.tr(context, "hideDeliveryReceiptsDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("anonymous_story") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_VIEW_STORIES_ANONYMOUSLY,
                    ZaloStrings.tr(context, "viewStoriesAnonymouslyTitle"),
                    ZaloStrings.tr(context, "viewStoriesAnonymouslyDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("view_online_privately") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_ONLINE_PRIVATELY,
                    ZaloStrings.tr(context, "hideOnlinePrivatelyTitle"),
                    ZaloStrings.tr(context, "hideOnlinePrivatelyDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("open_links_externally") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_OPEN_LINKS_EXTERNALLY,
                    ZaloStrings.tr(context, "openLinksExternallyTitle"),
                    ZaloStrings.tr(context, "openLinksExternallyDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("exact_last_seen") == true)
        {
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_SHOW_EXACT_LAST_SEEN,
                    ZaloStrings.tr(context, "showExactLastSeenTitle"),
                    ZaloStrings.tr(context, "showExactLastSeenDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("passcode_grace") == true)
        {
            BooleanProvider passcodeGraceProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_PASSCODE_GRACE, false);
                }
            };
            OnBooleanChanged refreshPasscodeViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            statusItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_PASSCODE_GRACE,
                    ZaloStrings.tr(context, "passcodeGraceTitle"),
                    ZaloStrings.tr(context, "passcodeGraceDesc"),
                    false,
                    false,
                    null,
                    null,
                    null,
                    null,
                    refreshPasscodeViews
                )
            );
            statusItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "passcodeGraceMsTitle"),
                    ZaloStrings.tr(context, "passcodeGraceMsDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "passcodeGraceMsTitle"),
                                ZaloStrings.tr(context, "passcodeGraceMsDesc"),
                                (long) ZaloConfig.getPasscodeGraceMs(),
                                0L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setPasscodeGraceMs((int) value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getPasscodeGraceMs()) + " ms";
                        }
                    },
                    passcodeGraceProvider,
                    null
                )
            );
        }
        if (statusItems.isEmpty() == false)
        {
            privacySubCategories.add(
                new SubCategory(
                    ZaloStrings.tr(context, "privacyStatusSubTitle"),
                    statusItems
                )
            );
        }
        if (privacySubCategories.isEmpty() == false)
        {
            categories.add(
                new Category(
                    "privacy",
                    ZaloStrings.tr(context, "privacyCategoryTitle"),
                    ZaloStrings.tr(context, "privacyCategoryDesc"),
                    privacySubCategories
                )
            );
        }


        if (isPatchEnabled("call_recorder") == true || isPatchEnabled("group_call_recording") == true)
        {
            ArrayList<FeatureItem> recorderItems = new ArrayList<FeatureItem>();
            if (isPatchEnabled("call_recorder") == true)
            {
                recorderItems.add(
                    new FeatureItem(
                        TYPE_SWITCH,
                        ZaloConfig.KEY_ENABLE_CALL_RECORDING,
                        ZaloStrings.tr(context, "enableCallRecordingTitle"),
                        ZaloStrings.tr(context, "enableCallRecordingDesc"),
                        false,
                        false,
                        null
                    )
                );
            }
            if (isPatchEnabled("group_call_recording") == true)
            {
                recorderItems.add(
                    new FeatureItem(
                        TYPE_SWITCH,
                        ZaloConfig.KEY_ENABLE_GROUP_CALL_RECORDING,
                        ZaloStrings.tr(context, "enableGroupCallRecordingTitle"),
                        ZaloStrings.tr(context, "enableGroupCallRecordingDesc"),
                        false,
                        false,
                        null
                    )
                );
            }
            recorderItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "openCallRecordingsTitle"),
                    ZaloStrings.tr(context, "openCallRecordingsDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CallRecordingsDialog.show(context);
                        }
                    }
                )
            );
            ArrayList<SubCategory> recorderSubs = new ArrayList<SubCategory>();
            recorderSubs.add(new SubCategory(ZaloStrings.tr(context, "callRecordingSubCategoryTitle"), recorderItems));
            categories.add(
                new Category(
                    "call_recording",
                    ZaloStrings.tr(context, "callRecordingCategoryTitle"),
                    ZaloStrings.tr(context, "callRecordingCategoryDesc"),
                    recorderSubs
                )
            );
        }


        ArrayList<SubCategory> chatSubs = new ArrayList<SubCategory>();
        if (isPatchEnabled("scheduled_messages") == true)
        {
            ArrayList<FeatureItem> schedItems = new ArrayList<FeatureItem>();
            schedItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "scheduledMessagesTitle"),
                    ZaloStrings.tr(context, "scheduledMessagesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            ScheduledMessageHelper.openManageDialog(context);
                        }
                    }
                )
            );
            schedItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    "scheduled_auto_delete_my_docs",
                    ZaloStrings.tr(context, "scheduledAutoDeleteCloudTitle"),
                    ZaloStrings.tr(context, "scheduledAutoDeleteCloudDesc"),
                    false,
                    false,
                    null
                )
            );
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "scheduledMessagesTitle"), schedItems));
        }
        ArrayList<FeatureItem> antiRecallItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("anti_recall_delete") == true)
        {
            antiRecallItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_ANTI_RECALL,
                    ZaloStrings.tr(context, "antiRecallTitle"),
                    ZaloStrings.tr(context, "antiRecallDesc"),
                    false,
                    false,
                    null
                )
            );
            antiRecallItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_ANTI_DELETE,
                    ZaloStrings.tr(context, "antiDeleteTitle"),
                    ZaloStrings.tr(context, "antiDeleteDesc"),
                    false,
                    false,
                    null
                )
            );
            antiRecallItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ANTI_RECALL_INCLUDE_ME,
                    ZaloStrings.tr(context, "antiRecallIncludeMeTitle"),
                    ZaloStrings.tr(context, "antiRecallIncludeMeDesc"),
                    false,
                    false,
                    null
                )
            );
            antiRecallItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ANTI_DELETE_INCLUDE_MY_DELETION,
                    ZaloStrings.tr(context, "antiDeleteIncludeMyDeletionTitle"),
                    ZaloStrings.tr(context, "antiDeleteIncludeMyDeletionDesc"),
                    false,
                    false,
                    null
                )
            );
            antiRecallItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_MARK_RECALLED,
                    ZaloStrings.tr(context, "markRecalledTitle"),
                    ZaloStrings.tr(context, "markRecalledDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("native_recall_confirm") == true)
        {
            antiRecallItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_NATIVE_RECALL_CONFIRM,
                    ZaloStrings.tr(context, "nativeRecallConfirmTitle"),
                    ZaloStrings.tr(context, "nativeRecallConfirmDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (antiRecallItems.isEmpty() == false)
        {
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "antiRecallDeleteSubCategoryTitle"), antiRecallItems));
        }

        ArrayList<FeatureItem> effectsItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("hide_quick_heart") == true)
        {
            effectsItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_QUICK_HEART,
                    ZaloStrings.tr(context, "quickHeartTitle"),
                    ZaloStrings.tr(context, "quickHeartDesc"),
                    false,
                    true,
                    null
                )
            );
        }
        if (isPatchEnabled("text_reaction_sticker") == true)
        {
            effectsItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_TEXT_REACTIONS,
                    ZaloStrings.tr(context, "textReactionsTitle"),
                    ZaloStrings.tr(context, "textReactionsDesc"),
                    false,
                    false,
                    null
                )
            );
            effectsItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_SEND_PHOTO_AS_STICKER,
                    ZaloStrings.tr(context, "sendPhotoStickerTitle"),
                    ZaloStrings.tr(context, "sendPhotoStickerDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("rich_text_formatting") == true)
        {
            effectsItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_RICH_TEXT_FORMATTING,
                    ZaloStrings.tr(context, "richTextFormattingTitle"),
                    ZaloStrings.tr(context, "richTextFormattingDesc"),
                    true,
                    false,
                    null
                )
            );
        }
        if (effectsItems.isEmpty() == false)
        {
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "effectsAndContentSubCategoryTitle"), effectsItems));
        }
        ArrayList<FeatureItem> mediaQualityItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("default_original_quality") == true)
        {
            mediaQualityItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY,
                    ZaloStrings.tr(context, "defaultOriginalQualityTitle"),
                    ZaloStrings.tr(context, "defaultOriginalQualityDesc"),
                    false,
                    false,
                    null
                )
            );
            mediaQualityItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_PASTED,
                    ZaloStrings.tr(context, "defaultOriginalQualityPastedTitle"),
                    ZaloStrings.tr(context, "defaultOriginalQualityDesc"),
                    false,
                    false,
                    null
                )
            );
            mediaQualityItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_SHARE,
                    ZaloStrings.tr(context, "defaultOriginalQualityShareTitle"),
                    ZaloStrings.tr(context, "defaultOriginalQualityDesc"),
                    false,
                    false,
                    null
                )
            );
            mediaQualityItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_DEFAULT_ORIGINAL_QUALITY_CAMERA,
                    ZaloStrings.tr(context, "defaultOriginalQualityCameraTitle"),
                    ZaloStrings.tr(context, "defaultOriginalQualityDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("strip_exif_lossless") == true)
        {
            mediaQualityItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_STRIP_EXIF_LOSSLESS,
                    ZaloStrings.tr(context, "stripExifTitle"),
                    ZaloStrings.tr(context, "stripExifDesc"),
                    true,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("max_video_quality") == true)
        {
            mediaQualityItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_MAX_VIDEO_QUALITY,
                    ZaloStrings.tr(context, "maxVideoQualityTitle"),
                    ZaloStrings.tr(context, "maxVideoQualityDesc"),
                    true,
                    false,
                    null
                )
            );
        }
        if (mediaQualityItems.isEmpty() == false)
        {
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "mediaQualitySubCategoryTitle"), mediaQualityItems));
        }
        if (isPatchEnabled("improve_camera_capture") == true)
        {
            ArrayList<FeatureItem> cameraItems = new ArrayList<FeatureItem>();
            cameraItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_CAMERA_REAL_PHOTO,
                    ZaloStrings.tr(context, "cameraRealPhotoTitle"),
                    ZaloStrings.tr(context, "cameraRealPhotoDesc"),
                    true,
                    false,
                    null
                )
            );
            cameraItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_CAMERA_MAX_QUALITY,
                    ZaloStrings.tr(context, "cameraMaxQualityTitle"),
                    ZaloStrings.tr(context, "cameraMaxQualityDesc"),
                    true,
                    false,
                    null
                )
            );
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "cameraSubCategoryTitle"), cameraItems));
        }
        if (isPatchEnabled("ttl_override") == true)
        {
            BooleanProvider ttlEnabledProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_TTL_OVERRIDE, false);
                }
            };
            OnBooleanChanged refreshTtlViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            ArrayList<FeatureItem> ttlItems = new ArrayList<FeatureItem>();
            ttlItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_TTL_OVERRIDE,
                    ZaloStrings.tr(context, "ttlOverrideTitle"),
                    ZaloStrings.tr(context, "ttlOverrideDesc"),
                    false,
                    false,
                    null,
                    null,
                    null,
                    null,
                    refreshTtlViews
                )
            );
            ttlItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "ttlTimeTitle"),
                    ZaloStrings.tr(context, "ttlTimeDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "ttlTimeTitle"),
                                ZaloStrings.tr(context, "ttlTimeDesc"),
                                ZaloConfig.getMsgTtlMs(),
                                0L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setMsgTtlMs(value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getMsgTtlMs()) + " ms";
                        }
                    },
                    ttlEnabledProvider,
                    null
                )
            );
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "disappearingMessagesSubCategoryTitle"), ttlItems));
        }
        if (isPatchEnabled("multi_select_limit") == true)
        {
            BooleanProvider multiSelectEnabledProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_MULTI_SELECT_LIMIT, false);
                }
            };
            OnBooleanChanged refreshMultiSelectViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            ArrayList<FeatureItem> limitItems = new ArrayList<FeatureItem>();
            limitItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_MULTI_SELECT_LIMIT,
                    ZaloStrings.tr(context, "multiSelectEnableTitle"),
                    ZaloStrings.tr(context, "multiSelectEnableDesc"),
                    false,
                    true,
                    null,
                    null,
                    null,
                    null,
                    refreshMultiSelectViews
                )
            );
            limitItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "multiSelectMaxPhotosTitle"),
                    ZaloStrings.tr(context, "multiSelectMaxPhotosDesc"),
                    false,
                    true,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "multiSelectMaxPhotosTitle"),
                                ZaloStrings.tr(context, "multiSelectMaxPhotosDesc"),
                                (long) ZaloConfig.getMaxPhotoSelectLimit(),
                                1L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setMaxPhotoSelectLimit((int) value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getMaxPhotoSelectLimit());
                        }
                    },
                    multiSelectEnabledProvider,
                    null
                )
            );
            limitItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "multiSelectMaxMessagesTitle"),
                    ZaloStrings.tr(context, "multiSelectMaxMessagesDesc"),
                    false,
                    true,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "multiSelectMaxMessagesTitle"),
                                ZaloStrings.tr(context, "multiSelectMaxMessagesDesc"),
                                (long) ZaloConfig.getMaxMessageSelectLimit(),
                                1L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setMaxMessageSelectLimit((int) value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getMaxMessageSelectLimit());
                        }
                    },
                    multiSelectEnabledProvider,
                    null
                )
            );
            chatSubs.add(new SubCategory(ZaloStrings.tr(context, "multiSelectSubCategoryTitle"), limitItems));
        }


        if (chatSubs.isEmpty() == false)
        {
            categories.add(
                new Category(
                    "chat",
                    ZaloStrings.tr(context, "msgAndConverCategoryTitle"),
                    ZaloStrings.tr(context, "msgAndConverCategoryDesc"),
                    chatSubs
                )
            );
        }


        ArrayList<SubCategory> uiSubs = new ArrayList<SubCategory>();
        ArrayList<FeatureItem> chatListItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("inbox_filter_chips") == true)
        {
            chatListItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_INBOX_FILTER_CHIPS,
                    ZaloStrings.tr(context, "inboxFilterChipsTitle"),
                    ZaloStrings.tr(context, "inboxFilterChipsDesc"),
                    false,
                    true,
                    null
                )
            );
        }
        if (isPatchEnabled("chat_list_icons") == true)
        {
            chatListItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_MYCLOUD_ICON,
                    ZaloStrings.tr(context, "myCloudIconTitle"),
                    "",
                    false,
                    true,
                    null
                )
            );
            chatListItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_OA_ICON,
                    ZaloStrings.tr(context, "oaIconTitle"),
                    "",
                    false,
                    true,
                    null
                )
            );
            chatListItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_MUTE_ICON,
                    ZaloStrings.tr(context, "muteIconTitle"),
                    "",
                    false,
                    true,
                    null
                )
            );
            chatListItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_STRIP_EMOJI,
                    ZaloStrings.tr(context, "stripEmojiTitle"),
                    "",
                    false,
                    true,
                    null
                )
            );
        }
        if (chatListItems.isEmpty() == false)
        {
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "chatListUiSubCategoryTitle"), chatListItems));
        }

        ArrayList<FeatureItem> bottomRowItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("customize_bottom_tabs") == true)
        {
            BooleanProvider bottomRowEnabledProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW, false);
                }
            };
            OnBooleanChanged refreshBottomRow = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_CUSTOMIZE_BOTTOM_ROW,
                    ZaloStrings.tr(context, "customizeBottomRowTitle"),
                    ZaloStrings.tr(context, "customizeBottomRowDesc"),
                    false,
                    true,
                    null,
                    null,
                    null,
                    null,
                    refreshBottomRow
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_DISCOVERY_TAB,
                    ZaloStrings.tr(context, "hideDiscoveryTabTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    bottomRowEnabledProvider,
                    null
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_NEWS_FEED_TAB,
                    ZaloStrings.tr(context, "hideNewsfeedTabTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    bottomRowEnabledProvider,
                    null
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_SHOW_GROUPS_TAB,
                    ZaloStrings.tr(context, "showGroupsTabTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    bottomRowEnabledProvider,
                    null
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_SHOW_MORE_TAB,
                    ZaloStrings.tr(context, "showMoreTabTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    bottomRowEnabledProvider,
                    null
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_CONTACTS_TAB,
                    ZaloStrings.tr(context, "hideContactsTabTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    bottomRowEnabledProvider,
                    null
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_TIMELINE_TAB,
                    ZaloStrings.tr(context, "hideTimelineTabTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    bottomRowEnabledProvider,
                    null
                )
            );
        }
        if (isPatchEnabled("liquid_glass_tabbar") == true)
        {
            BooleanProvider liquidGlassEnabledProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_LIQUID_GLASS_TABBAR, false);
                }
            };
            OnBooleanChanged refreshLiquidGlass = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_LIQUID_GLASS_TABBAR,
                    ZaloStrings.tr(context, "liquidGlassTabBarTitle"),
                    "",
                    false,
                    true,
                    null,
                    null,
                    null,
                    null,
                    refreshLiquidGlass
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_LIQUID_GLASS_BUBBLE,
                    ZaloStrings.tr(context, "liquidGlassBubbleTitle"),
                    "",
                    true,
                    false,
                    null,
                    null,
                    null,
                    liquidGlassEnabledProvider,
                    null
                )
            );
            bottomRowItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "liquidGlassThemeTitle"),
                    "",
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            String[] labels = new String[]
                            {
                                ZaloStrings.tr(context, "liquidThemeDefault"),
                                ZaloStrings.tr(context, "liquidThemePink"),
                                ZaloStrings.tr(context, "liquidThemeCyan")
                            };
                            SettingsBridge.showSingleChoiceDialog(
                                context,
                                ZaloStrings.tr(context, "liquidGlassThemeTitle"),
                                labels,
                                ZaloConfig.getLiquidGlassTheme(),
                                new SettingsBridge.IntCallback()
                                {
                                    @Override
                                    public void onSelected(int value)
                                    {
                                        ZaloConfig.setLiquidGlassTheme(value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            int theme = ZaloConfig.getLiquidGlassTheme();
                            if (theme == 1)
                            {
                                return ZaloStrings.tr(context, "liquidThemePink");
                            }
                            if (theme == 2)
                            {
                                return ZaloStrings.tr(context, "liquidThemeCyan");
                            }
                            return ZaloStrings.tr(context, "liquidThemeDefault");
                        }
                    },
                    liquidGlassEnabledProvider,
                    null
                )
            );
        }
        if (bottomRowItems.isEmpty() == false)
        {
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "bottomRowSubCategoryTitle"), bottomRowItems));
        }

        if (isPatchEnabled("extended_menus") == true)
        {
            ArrayList<FeatureItem> menuItems = new ArrayList<FeatureItem>();
            menuItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_EXTENDED_GRID_MENU,
                    ZaloStrings.tr(context, "extendedGridMenuTitle"),
                    "",
                    false,
                    false,
                    null
                )
            );
            menuItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_EXTENDED_GROUP_RIGHT_MENU,
                    ZaloStrings.tr(context, "extendedGroupRightMenuTitle"),
                    "",
                    false,
                    false,
                    null
                )
            );
            menuItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_EXTENDED_GROUP_SETTING_MENU,
                    ZaloStrings.tr(context, "extendedGroupSettingMenuTitle"),
                    "",
                    false,
                    false,
                    null
                )
            );
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "converMenuSubCategoryTitle"), menuItems));
        }

        if (isPatchEnabled("theme_and_accent") == true)
        {
            ArrayList<FeatureItem> themeItems = new ArrayList<FeatureItem>();
            themeItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_AMOLED_THEME,
                    ZaloStrings.tr(context, "amoledThemeTitle"),
                    ZaloStrings.tr(context, "amoledThemeDesc"),
                    false,
                    true,
                    null
                )
            );
            themeItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "accentColorTitle"),
                    ZaloStrings.tr(context, "accentColorDesc"),
                    false,
                    true,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            AccentColorDialog.show(context);
                        }
                    }
                )
            );
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "accentColorSubCategoryTitle"), themeItems));
        }

        ArrayList<FeatureItem> feedTabItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("hide_feed_zalo_video") == true)
        {
            feedTabItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_FEED_ZALO_VIDEO,
                    ZaloStrings.tr(context, "hideFeedZaloVideoTitle"),
                    ZaloStrings.tr(context, "hideFeedZaloVideoDesc"),
                    true,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("download_media") == true)
        {
            feedTabItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_DOWNLOAD,
                    ZaloStrings.tr(context, "enableDownloadMediaTitle"),
                    ZaloStrings.tr(context, "enableDownloadMediaDesc"),
                    false,
                    false,
                    null
                )
            );
            feedTabItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_HLS_DOWNLOAD,
                    ZaloStrings.tr(context, "enableHlsDownloadTitle"),
                    ZaloStrings.tr(context, "enableHlsDownloadDesc"),
                    false,
                    false,
                    null
                )
            );
            feedTabItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_EXTENDED_MEDIA_SAVE,
                    ZaloStrings.tr(context, "enableExtendedMediaSaveTitle"),
                    ZaloStrings.tr(context, "enableExtendedMediaSaveDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("notification_enhancements") == true)
        {
            feedTabItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_PROMO_NOTIFICATION_FILTER,
                    ZaloStrings.tr(context, "promoNotificationFilterTitle"),
                    ZaloStrings.tr(context, "promoNotificationFilterDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (feedTabItems.isEmpty() == false)
        {
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "feedTabSubCategoryTitle"), feedTabItems));
        }


        if (isPatchEnabled("hide_official_accounts") == true)
        {
            ArrayList<FeatureItem> oaItems = new ArrayList<FeatureItem>();
            oaItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_ALL_OA,
                    ZaloStrings.tr(context, "oaHideAllTitle"),
                    ZaloStrings.tr(context, "oaHideAllDesc"),
                    false,
                    false,
                    null
                )
            );
            oaItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_MUTE_OA_NOTIFICATIONS,
                    ZaloStrings.tr(context, "oaMuteNotiTitle"),
                    ZaloStrings.tr(context, "oaMuteNotiDesc"),
                    true,
                    false,
                    null
                )
            );
            oaItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "oaManageListTitle"),
                    ZaloStrings.tr(context, "oaManageListDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            OfficialAccountsHelper.openManageDialog(context);
                        }
                    }
                )
            );
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "oaSubCategoryTitle"), oaItems));
        }

        if (isPatchEnabled("hide_personal_promotions") == true)
        {
            ArrayList<FeatureItem> promoItems = new ArrayList<FeatureItem>();
            promoItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_PROMO_ZCLOUD,
                    ZaloStrings.tr(context, "hidePromoZCloudTitle"),
                    ZaloStrings.tr(context, "hidePromoZCloudDesc"),
                    true,
                    true,
                    null
                )
            );
            promoItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_PROMO_ZSTYLE,
                    ZaloStrings.tr(context, "hidePromoZStyleTitle"),
                    ZaloStrings.tr(context, "hidePromoZStyleDesc"),
                    true,
                    true,
                    null
                )
            );
            promoItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_PROMO_BA,
                    ZaloStrings.tr(context, "hidePromoBATitle"),
                    ZaloStrings.tr(context, "hidePromoBADesc"),
                    true,
                    true,
                    null
                )
            );
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "personalPromosSubCategoryTitle"), promoItems));
        }

        if (isPatchEnabled("custom_background") == true)
        {
            BooleanProvider bgEnabledProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_BACKGROUND, false);
                }
            };
            OnBooleanChanged refreshBgViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                    CustomBackgroundHelper.refreshBackground();
                }
            };
            ArrayList<FeatureItem> bgItems = new ArrayList<FeatureItem>();
            bgItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_BACKGROUND,
                    ZaloStrings.tr(context, "customBackgroundTitle"),
                    "",
                    false,
                    false,
                    null,
                    null,
                    null,
                    null,
                    refreshBgViews
                )
            );
            bgItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "addBackgroundImagesTitle"),
                    ZaloStrings.tr(context, "addBackgroundImagesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CustomBackgroundHelper.openImagePicker(context);
                        }
                    },
                    null,
                    null,
                    bgEnabledProvider,
                    null
                )
            );
            bgItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "manageBackgroundImagesTitle"),
                    ZaloStrings.tr(context, "manageBackgroundImagesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CustomBackgroundHelper.openManagerDialog(context);
                        }
                    },
                    null,
                    null,
                    bgEnabledProvider,
                    null
                )
            );
            bgItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "clearBackgroundImagesTitle"),
                    ZaloStrings.tr(context, "clearBackgroundImagesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CustomBackgroundHelper.clearAllImages(context);
                        }
                    },
                    null,
                    null,
                    bgEnabledProvider,
                    null
                )
            );
            bgItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "bgOpacityTitle"),
                    ZaloStrings.tr(context, "bgOpacityDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "bgOpacityTitle"),
                                ZaloStrings.tr(context, "bgOpacityDesc"),
                                ZaloConfig.getBackgroundOpacity(),
                                0L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setBackgroundOpacity((int) value);
                                        SettingsBridge.refreshFeatureViews();
                                        CustomBackgroundHelper.refreshBackground();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getBackgroundOpacity()) + "%";
                        }
                    },
                    bgEnabledProvider,
                    null
                )
            );
            bgItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "bgBlurTitle"),
                    ZaloStrings.tr(context, "bgBlurDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "bgBlurTitle"),
                                ZaloStrings.tr(context, "bgBlurDesc"),
                                ZaloConfig.getBackgroundBlur(),
                                0L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setBackgroundBlur((int) value);
                                        SettingsBridge.refreshFeatureViews();
                                        CustomBackgroundHelper.refreshBackground();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getBackgroundBlur());
                        }
                    },
                    bgEnabledProvider,
                    null
                )
            );
            uiSubs.add(new SubCategory(ZaloStrings.tr(context, "backgroundImagesSubCategoryTitle"), bgItems));

        }



        if (uiSubs.isEmpty() == false)
        {
            categories.add(
                new Category(
                    "ui",
                    ZaloStrings.tr(context, "uiCategoryTitle"),
                    ZaloStrings.tr(context, "uiCategoryDesc"),
                    uiSubs
                )
            );
        }


        ArrayList<FeatureItem> notiItems = new ArrayList<FeatureItem>();
        if (isPatchEnabled("mute_mention_all") == true)
        {
            notiItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_MUTE_MENTION_ALL,
                    ZaloStrings.tr(context, "muteMentionAllTitle"),
                    ZaloStrings.tr(context, "muteMentionAllDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("video_call_volume") == true)
        {
            notiItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_VIDEO_CALL_VOLUME,
                    ZaloStrings.tr(context, "videoCallVolumeTitle"),
                    ZaloStrings.tr(context, "videoCallVolumeDesc"),
                    false,
                    false,
                    null
                )
            );
        }
        if (isPatchEnabled("notification_enhancements") == true)
        {
            notiItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_STRANGER_NOTIFICATIONS,
                    ZaloStrings.tr(context, "strangerNotificationsTitle"),
                    ZaloStrings.tr(context, "strangerNotificationsDesc"),
                    false,
                    false,
                    null
                )
            );
            notiItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_HIDE_CALL_HANGUP_TOAST,
                    ZaloStrings.tr(context, "hideCallHangupToastTitle"),
                    ZaloStrings.tr(context, "hideCallHangupToastDesc"),
                    false,
                    false,
                    null
                )
            );
            notiItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_NOTIFICATION_MARK_READ,
                    ZaloStrings.tr(context, "notificationMarkReadTitle"),
                    ZaloStrings.tr(context, "notificationMarkReadDesc"),
                    false,
                    false,
                    null
                )
            );
            notiItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "notificationCooldownTitle"),
                    ZaloStrings.tr(context, "notificationCooldownDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            final int[] values = new int[] { 0, 5, 10, 30, 60 };
                            String[] labels = new String[]
                            {
                                ZaloStrings.tr(context, "notificationCooldownOff"),
                                "5s",
                                "10s",
                                "30s",
                                "60s"
                            };
                            int current = ZaloConfig.getNotificationCooldownSeconds();
                            int selectedIndex = 0;
                            for (int i = 0; i < values.length; i = i + 1)
                            {
                                if (values[i] == current)
                                {
                                    selectedIndex = i;
                                    break;
                                }
                            }
                            SettingsBridge.showSingleChoiceDialog(
                                context,
                                ZaloStrings.tr(context, "notificationCooldownTitle"),
                                labels,
                                selectedIndex,
                                new SettingsBridge.IntCallback()
                                {
                                    @Override
                                    public void onSelected(int index)
                                    {
                                        if (index >= 0 && index < values.length)
                                        {
                                            ZaloConfig.setNotificationCooldownSeconds(values[index]);
                                            SettingsBridge.refreshFeatureViews();
                                        }
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            int sec = ZaloConfig.getNotificationCooldownSeconds();
                            if (sec <= 0)
                            {
                                return ZaloStrings.tr(context, "notificationCooldownOff");
                            }
                            return String.valueOf(sec) + "s";
                        }
                    },
                    null,
                    null
                )
            );
        }
        if (notiItems.isEmpty() == false)
        {
            ArrayList<SubCategory> notiSubs = new ArrayList<SubCategory>();
            notiSubs.add(new SubCategory(ZaloStrings.tr(context, "notificationsSubCategoryTitle"), notiItems));
            categories.add(
                new Category(
                    "notifications",
                    ZaloStrings.tr(context, "notificationsCategoryTitle"),
                    ZaloStrings.tr(context, "notificationsCategoryDesc"),
                    notiSubs
                )
            );
        }


        if (isPatchEnabled("fake_group_role") == true)
        {
            BooleanProvider fakeRoleProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_FAKE_GROUP_ROLE, false);
                }
            };
            OnBooleanChanged refreshRoleViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            ArrayList<FeatureItem> groupRoleItems = new ArrayList<FeatureItem>();
            groupRoleItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_FAKE_GROUP_ROLE,
                    ZaloStrings.tr(context, "fakeGroupRoleTitle"),
                    ZaloStrings.tr(context, "fakeGroupRoleDesc"),
                    false,
                    false,
                    null,
                    null,
                    null,
                    null,
                    refreshRoleViews
                )
            );
            groupRoleItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "fakeRoleTitle"),
                    ZaloStrings.tr(context, "roleAdmin"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            String[] labels = new String[]
                            {
                                ZaloStrings.tr(context, "roleAdmin"),
                                ZaloStrings.tr(context, "roleOwner")
                            };
                            SettingsBridge.showSingleChoiceDialog(
                                context,
                                ZaloStrings.tr(context, "fakeRoleTitle"),
                                labels,
                                ZaloConfig.getFakeGroupRoleLevel(),
                                new SettingsBridge.IntCallback()
                                {
                                    @Override
                                    public void onSelected(int value)
                                    {
                                        ZaloConfig.setFakeGroupRoleLevel(value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            if (ZaloConfig.getFakeGroupRoleLevel() == 1)
                            {
                                return ZaloStrings.tr(context, "roleOwner");
                            }
                            return ZaloStrings.tr(context, "roleAdmin");
                        }
                    },
                    fakeRoleProvider,
                    null
                )
            );
            ArrayList<SubCategory> groupSubs = new ArrayList<SubCategory>();
            groupSubs.add(new SubCategory(ZaloStrings.tr(context, "groupRoleSubCategoryTitle"), groupRoleItems));
            categories.add(
                new Category(
                    "group",
                    ZaloStrings.tr(context, "groupCategoryTitle"),
                    ZaloStrings.tr(context, "groupCategoryDesc"),
                    groupSubs
                )
            );
        }


        if (isPatchEnabled("custom_call_ringtone") == true)
        {
            BooleanProvider ringtoneEnabledProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_CUSTOM_RINGTONE, false);
                }
            };
            OnBooleanChanged refreshRingtoneViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            ArrayList<FeatureItem> ringtoneItems = new ArrayList<FeatureItem>();
            ringtoneItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_CUSTOM_RINGTONE,
                    ZaloStrings.tr(context, "customRingtoneTitle"),
                    ZaloStrings.tr(context, "customRingtoneDesc"),
                    false,
                    false,
                    null,
                    null,
                    null,
                    null,
                    refreshRingtoneViews
                )
            );
            ringtoneItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "addRingtoneFilesTitle"),
                    ZaloStrings.tr(context, "addRingtoneFilesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CustomRingtoneHelper.openRingtonePicker(context);
                        }
                    },
                    null,
                    null,
                    ringtoneEnabledProvider,
                    null
                )
            );
            ringtoneItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "manageRingtoneFilesTitle"),
                    ZaloStrings.tr(context, "manageRingtoneFilesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CustomRingtoneHelper.openManagerDialog(context);
                        }
                    },
                    null,
                    null,
                    ringtoneEnabledProvider,
                    null
                )
            );
            ringtoneItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "clearRingtoneFilesTitle"),
                    ZaloStrings.tr(context, "clearRingtoneFilesDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            CustomRingtoneHelper.clearAllRingtones(context);
                        }
                    },
                    null,
                    null,
                    ringtoneEnabledProvider,
                    null
                )
            );
            ArrayList<SubCategory> ringtoneSubs = new ArrayList<SubCategory>();
            ringtoneSubs.add(new SubCategory(ZaloStrings.tr(context, "callRingtoneSubCategoryTitle"), ringtoneItems));
            categories.add(
                new Category(
                    "call_ringtone",
                    ZaloStrings.tr(context, "callRingtoneCategoryTitle"),
                    ZaloStrings.tr(context, "callRingtoneCategoryDesc"),
                    ringtoneSubs
                )
            );
        }


        ArrayList<SubCategory> backupSubs = new ArrayList<SubCategory>();
        if (isPatchEnabled("backup_interval") == true)
        {
            BooleanProvider backupIntervalProvider = new BooleanProvider()
            {
                @Override
                public boolean get()
                {
                    return ZaloConfig.getBoolean(ZaloConfig.KEY_ENABLE_BACKUP_INTERVAL, false);
                }
            };
            OnBooleanChanged refreshBackupViews = new OnBooleanChanged()
            {
                @Override
                public void onChanged(boolean value)
                {
                    SettingsBridge.refreshFeatureViews();
                }
            };
            ArrayList<FeatureItem> backupItems = new ArrayList<FeatureItem>();
            backupItems.add(
                new FeatureItem(
                    TYPE_SWITCH,
                    ZaloConfig.KEY_ENABLE_BACKUP_INTERVAL,
                    ZaloStrings.tr(context, "enableBackupIntervalTitle"),
                    ZaloStrings.tr(context, "enableBackupIntervalDesc"),
                    false,
                    false,
                    null,
                    null,
                    null,
                    null,
                    refreshBackupViews
                )
            );
            backupItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "backupIntervalHoursTitle"),
                    ZaloStrings.tr(context, "backupIntervalHoursDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            SettingsBridge.showNumberInputDialog(
                                context,
                                ZaloStrings.tr(context, "backupIntervalHoursTitle"),
                                ZaloStrings.tr(context, "backupIntervalHoursDesc"),
                                ZaloConfig.getBackupIntervalHours(),
                                1L,
                                new SettingsBridge.LongCallback()
                                {
                                    @Override
                                    public void onSelected(long value)
                                    {
                                        ZaloConfig.setBackupIntervalHours((int) value);
                                        SettingsBridge.refreshFeatureViews();
                                    }
                                }
                            );
                        }
                    },
                    null,
                    new StringProvider()
                    {
                        @Override
                        public String get()
                        {
                            return String.valueOf(ZaloConfig.getBackupIntervalHours()) + " h";
                        }
                    },
                    backupIntervalProvider,
                    null
                )
            );
            backupSubs.add(new SubCategory(ZaloStrings.tr(context, "backupSyncSubCategoryTitle"), backupItems));
        }
        if (isPatchEnabled("config_import_export") == true)
        {
            ArrayList<FeatureItem> configBackupItems = new ArrayList<FeatureItem>();
            configBackupItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "exportConfigFileTitle"),
                    ZaloStrings.tr(context, "exportConfigFileDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            ConfigImportExportHelper.startExport(context);
                        }
                    }
                )
            );
            configBackupItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "importConfigFileTitle"),
                    ZaloStrings.tr(context, "importConfigFileDesc"),
                    false,
                    false,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            ConfigImportExportHelper.startImport(context);
                        }
                    }
                )
            );
            configBackupItems.add(
                new FeatureItem(
                    TYPE_OPTION,
                    "",
                    ZaloStrings.tr(context, "resetConfigTitle"),
                    ZaloStrings.tr(context, "resetConfigDesc"),
                    false,
                    true,
                    new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            ConfigImportExportHelper.resetConfig(context);
                        }
                    }
                )
            );
            backupSubs.add(new SubCategory(ZaloStrings.tr(context, "configBackupRestoreSubCategoryTitle"), configBackupItems));
        }
        if (backupSubs.isEmpty() == false)
        {
            categories.add(
                new Category(
                    "backup",
                    ZaloStrings.tr(context, "backupCategoryTitle"),
                    ZaloStrings.tr(context, "backupCategoryDesc"),
                    backupSubs
                )
            );
        }

        ArrayList<FeatureItem> optionItems = new ArrayList<FeatureItem>();
        optionItems.add(
            new FeatureItem(
                TYPE_SWITCH,
                ZaloConfig.KEY_PAUSE_ALL_PATCHES,
                ZaloStrings.tr(context, "pausePatchesTitle"),
                ZaloStrings.tr(context, "pausePatchesDesc"),
                false,
                true,
                null,
                null,
                null,
                null,
                new OnBooleanChanged()
                {
                    @Override
                    public void onChanged(boolean value)
                    {
                        SettingsBridge.refreshRestartUi();
                        SettingsBridge.refreshFeatureViews();
                    }
                }
            )
        );
        ArrayList<SubCategory> optionSubs = new ArrayList<SubCategory>();
        optionSubs.add(new SubCategory(ZaloStrings.tr(context, "optionsSubCategoryTitle"), optionItems));
        categories.add(
            new Category(
                "options",
                ZaloStrings.tr(context, "optionsCategoryTitle"),
                ZaloStrings.tr(context, "optionsCategoryDesc"),
                optionSubs
            )
        );

        return categories;
    }
}
