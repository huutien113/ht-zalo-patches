package io.github.huutien113.extension.zalo;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class ZaloStrings
{
    private static final Map<String, String[]> TRANS = new HashMap<String, String[]>();

    static
    {
        TRANS.put("moduleName", new String[] { "HT Zalo Patches", "HT Zalo Patches" });
        TRANS.put("moduleSettingsDesc", new String[] { "Customize HT Zalo Patches features", "Tùy chỉnh tính năng HT Zalo Patches" });

        TRANS.put("privacyCategoryTitle", new String[] { "Privacy", "Quyền riêng tư" });
        TRANS.put("privacyCategoryDesc", new String[] { "Control activity status and messages", "Kiểm soát trạng thái hoạt động và tin nhắn" });
        TRANS.put("privacyStatusSubTitle", new String[] { "Activity status", "Trạng thái hoạt động" });
        TRANS.put("silentTypingTitle", new String[] { "Hide typing indicators", "Ẩn trạng thái đang nhập" });
        TRANS.put("silentTypingDesc", new String[] { "Hide typing indicator in 1-1 and group chats", "Ẩn trạng thái đang nhập trong chat 1-1 và nhóm" });
        TRANS.put("blockSendSeenTitle", new String[] { "Hide \"Seen\" status", "Ẩn trạng thái Đã xem" });
        TRANS.put("blockSendSeenDesc", new String[] { "Prevent sending Seen receipts while reading messages", "Không gửi trạng thái Đã xem khi đọc tin nhắn" });
        TRANS.put("hideDeliveryReceiptsTitle", new String[] { "Hide delivery receipts", "Ẩn trạng thái đã nhận" });
        TRANS.put("hideDeliveryReceiptsDesc", new String[] { "Block delivery receipts sent back to senders", "Chặn gửi trạng thái Đã nhận về phía người gửi" });
        TRANS.put("viewOnlinePrivatelyTitle", new String[] { "Lock online status", "Khóa trạng thái trực tuyến" });
        TRANS.put("viewOnlinePrivatelyDesc", new String[] { "Stop updating your online status to the server until turned off or you interact (recommended with Hide seen status)", "Ngưng cập nhật trạng thái trực tuyến lên server cho tới khi tắt chức năng hoặc tương tác với hệ thống (Nên bật Ẩn trạng thái đã xem)" });
        TRANS.put("viewStoriesAnonymouslyTitle", new String[] { "View stories anonymously", "Xem Nhật ký / Story ẩn danh" });
        TRANS.put("viewStoriesAnonymouslyDesc", new String[] { "View friends' stories without leaving a seen record", "Xem story mà không gửi trạng thái đã xem" });

        TRANS.put("nightOwlTitle", new String[] { "Night Owl mode", "Chế độ cú đêm" });
        TRANS.put("nightOwlDesc", new String[] { "Schedule temporary stealth features by time window", "Hẹn giờ tự động ẩn mình theo khung giờ đã chọn" });
        TRANS.put("nightOwlScheduleSubCategoryTitle", new String[] { "Schedule", "Lịch bật tắt" });
        TRANS.put("nightOwlFeaturesSubCategoryTitle", new String[] { "Privacy modes in time window", "Chế độ áp dụng trong khung giờ" });
        TRANS.put("nightOwlEnableTitle", new String[] { "Enable Night Owl mode", "Bật Chế độ cú đêm" });
        TRANS.put("nightOwlEnableDesc", new String[] { "Automatically hide your activity during the selected time window", "Tự động ẩn trạng thái hoạt động trong khung giờ đã chọn" });
        TRANS.put("nightOwlStartTimeTitle", new String[] { "Start time", "Thời gian bắt đầu" });
        TRANS.put("nightOwlEndTimeTitle", new String[] { "End time", "Thời gian kết thúc" });
        TRANS.put("nightOwlHourLabel", new String[] { "Hour", "Giờ" });
        TRANS.put("nightOwlMinuteLabel", new String[] { "Minute", "Phút" });
        TRANS.put("nightOwlStatusDisabled", new String[] { "Status: Off", "Trạng thái: Đang tắt" });
        TRANS.put("nightOwlStatusActive", new String[] { "Status: Active now (%s - %s)", "Trạng thái: Đang ẩn mình (%s - %s)" });
        TRANS.put("nightOwlStatusWaiting", new String[] { "Status: Waiting (%s - %s)", "Trạng thái: Đang chờ tới giờ (%s - %s)" });
        TRANS.put("nightOwlNoteLabel", new String[] { "When the time window ends, the modes below stop taking effect, while the outer Privacy switches still apply if enabled.", "Khi hết khung giờ, các chế độ bên dưới tự ngừng hiệu lực, các công tắc ngoài Quyền riêng tư vẫn chạy nếu đang bật." });
        TRANS.put("nightOwlSearchBarPrompt", new String[] { "Night Owl mode", "Chế độ cú đêm" });

        TRANS.put("msgAndConverCategoryTitle", new String[] { "Messages & Conversations", "Tin nhắn & Trò chuyện" });
        TRANS.put("msgAndConverCategoryDesc", new String[] { "Customize message appearance and behavior", "Tùy chỉnh hiển thị và hành vi tin nhắn" });
        TRANS.put("antiRecallDeleteSubCategoryTitle", new String[] { "Recalled and deleted messages", "Thu hồi và xoá tin nhắn" });
        TRANS.put("antiRecallTitle", new String[] { "Anti-Recall", "Chống thu hồi tin nhắn" });
        TRANS.put("antiRecallDesc", new String[] { "Keep messages recalled by others visible", "Giữ lại tin nhắn người khác đã thu hồi" });
        TRANS.put("antiDeleteTitle", new String[] { "Anti-Delete", "Chống xoá tin nhắn" });
        TRANS.put("antiDeleteDesc", new String[] { "Keep messages deleted from conversation history", "Giữ lại tin nhắn đã xoá khỏi lịch sử trò chuyện" });
        TRANS.put("antiRecallIncludeMeTitle", new String[] { "Include my recalled messages", "Bao gồm tin nhắn tôi đã thu hồi" });
        TRANS.put("antiRecallIncludeMeDesc", new String[] { "Also keep messages recalled from your account", "Giữ lại cả tin nhắn thu hồi từ tài khoản của bạn" });
        TRANS.put("antiDeleteIncludeMyDeletionTitle", new String[] { "Include messages deleted by me", "Bao gồm tin nhắn được tôi xoá" });
        TRANS.put("antiDeleteIncludeMyDeletionDesc", new String[] { "Also mark deletions synced from your own account", "Đánh dấu cả lệnh xoá đồng bộ từ tài khoản của bạn" });
        TRANS.put("nativeRecallConfirmTitle", new String[] { "Confirm before recalling message", "Xác nhận trước khi thu hồi tin nhắn" });
        TRANS.put("nativeRecallConfirmDesc", new String[] { "Show a confirmation dialog before recalling a message", "Hiển thị hộp thoại xác nhận trước khi thu hồi tin nhắn" });
        TRANS.put("recallConfirmDialogTitle", new String[] { "Recall message", "Thu hồi tin nhắn" });
        TRANS.put("recallConfirmDialogMsg", new String[] { "Are you sure you want to recall this message?", "Bạn có chắc muốn thu hồi tin nhắn này?" });
        TRANS.put("recallConfirmPositive", new String[] { "Recall", "Thu hồi" });
        TRANS.put("recallConfirmNegative", new String[] { "Cancel", "Hủy" });
        TRANS.put("effectsAndContentSubCategoryTitle", new String[] { "Effects & content", "Hiệu ứng & nội dung" });
        TRANS.put("quickHeartTitle", new String[] { "Hide quick heart button", "Ẩn nút thả tim nhanh" });
        TRANS.put("quickHeartDesc", new String[] { "Hide the quick heart button next to chat messages", "Ẩn nút thả tim nhanh bên cạnh tin nhắn" });
        TRANS.put("openLinksExternallyTitle", new String[] { "Open links in external browser", "Mở liên kết bằng trình duyệt ngoài" });
        TRANS.put("openLinksExternallyDesc", new String[] { "Open external web links in your default browser instead of Zalo WebView", "Mở liên kết web ngoài bằng trình duyệt mặc định thay vì trình duyệt Zalo" });
        TRANS.put("recalledMessageLabel", new String[] { "Recalled", "Đã thu hồi" });
        TRANS.put("deletedMessageLabel", new String[] { "Deleted", "Đã xoá" });
        TRANS.put("messageRecalledBySender", new String[] { "This message was recalled.", "Tin nhắn đã được thu hồi." });
        TRANS.put("messageRecalledByYou", new String[] { "This message was recalled by you.", "Tin nhắn này đã được bạn thu hồi." });
        TRANS.put("messageDeletedBySender", new String[] { "This message was deleted by sender.", "Tin nhắn này đã bị người gửi xoá." });
        TRANS.put("messageDeletedByYou", new String[] { "This message was deleted by you.", "Tin nhắn này đã được bạn xoá." });

        TRANS.put("uiCategoryTitle", new String[] { "User interface", "Giao diện" });
        TRANS.put("uiCategoryDesc", new String[] { "Customize user interface", "Tùy chỉnh giao diện ứng dụng" });
        TRANS.put("chatListUiSubCategoryTitle", new String[] { "Chat list appearance", "Danh sách trò chuyện" });
        TRANS.put("inboxFilterChipsTitle", new String[] { "Inbox filter chips", "Thanh chip lọc hộp thư" });
        TRANS.put("inboxFilterChipsDesc", new String[] { "Show quick filter chips (All, Chats, Groups, OA, Strangers) above the chat list", "Hiện thanh lọc nhanh (Tất cả, Cá nhân, Nhóm, OA, Người lạ) trên đầu danh sách tin nhắn" });
        TRANS.put("chipAll", new String[] { "All", "Tất cả" });
        TRANS.put("chipChats", new String[] { "Chats", "Cá nhân" });
        TRANS.put("chipGroups", new String[] { "Groups", "Nhóm" });
        TRANS.put("chipOa", new String[] { "OA", "OA" });
        TRANS.put("chipStrangers", new String[] { "Strangers", "Người lạ" });
        TRANS.put("myCloudIconTitle", new String[] { "Hide My Cloud icon", "Ẩn biểu tượng Cloud của tôi" });
        TRANS.put("oaIconTitle", new String[] { "Hide OA icon", "Ẩn biểu tượng OA" });
        TRANS.put("muteIconTitle", new String[] { "Hide muted bell icon", "Ẩn biểu tượng tắt thông báo" });
        TRANS.put("stripEmojiTitle", new String[] { "Strip emoji from chat previews", "Bỏ emoji khỏi dòng xem trước tin nhắn" });
        TRANS.put("bottomRowSubCategoryTitle", new String[] { "Bottom row", "Thanh dưới" });
        TRANS.put("feedTabSubCategoryTitle", new String[] { "Feed Tab", "Tab Nhật ký" });
        TRANS.put("searchPatchesTitle", new String[] { "Search HT Zalo Patches", "Tìm cài đặt HT Zalo Patches" });
        TRANS.put("searchPatchesHint", new String[] { "Type keyword to search...", "Nhập từ khóa để tìm..." });
        TRANS.put("searchPatchesEmpty", new String[] { "No matching settings", "Không tìm thấy cài đặt phù hợp" });
        TRANS.put("customizeBottomRowTitle", new String[] { "Enable bottom row customization", "Kích hoạt tuỳ chỉnh thanh dưới" });
        TRANS.put("customizeBottomRowDesc", new String[] { "Enable the tab visibility toggles below", "Bật để sử dụng các tùy chỉnh ẩn/hiện tab bên dưới" });
        TRANS.put("hideDiscoveryTabTitle", new String[] { "Hide Discovery tab", "Ẩn tab Khám Phá" });
        TRANS.put("hideNewsfeedTabTitle", new String[] { "Hide Newsfeed tab", "Ẩn tab Tường Nhà" });
        TRANS.put("showGroupsTabTitle", new String[] { "Show Groups tab", "Hiện tab Nhóm" });
        TRANS.put("showMoreTabTitle", new String[] { "Show More tab", "Hiện tab Thêm" });
        TRANS.put("hideContactsTabTitle", new String[] { "Hide Contacts tab", "Ẩn tab Danh bạ" });
        TRANS.put("hideTimelineTabTitle", new String[] { "Hide Timeline tab", "Ẩn tab Nhật ký" });

        TRANS.put("showExactLastSeenTitle", new String[] { "Show exact last seen time", "Hiện chính xác thời gian truy cập gần nhất" });
        TRANS.put("showExactLastSeenDesc", new String[] { "Display exact timestamps instead of relative hours or days", "Hiển thị giờ truy cập cụ thể thay cho mốc tương đối" });
        TRANS.put("passcodeGraceTitle", new String[] { "Extend passcode lock grace period", "Kéo dài thời gian chờ khóa PIN" });
        TRANS.put("passcodeGraceDesc", new String[] { "Delay asking for passcode again after unlocking", "Giữ phiên mở khóa lâu hơn trước khi hỏi lại mã PIN" });
        TRANS.put("passcodeGraceMsTitle", new String[] { "Passcode grace time (ms)", "Thời gian chờ khóa PIN (ms)" });
        TRANS.put("passcodeGraceMsDesc", new String[] { "Default 300000 (5 minutes)", "Mặc định 300000 (5 phút)" });

        TRANS.put("markRecalledTitle", new String[] { "Mark recalled messages", "Đánh dấu tin nhắn thu hồi" });
        TRANS.put("markRecalledDesc", new String[] { "Prefix recalled label before message timestamp", "Thêm nhãn Đã thu hồi vào trước thời gian tin nhắn" });
        TRANS.put("mediaQualitySubCategoryTitle", new String[] { "Media quality", "Chất lượng hình ảnh" });
        TRANS.put("defaultOriginalQualityTitle", new String[] { "Default to Original quality in gallery", "Mặc định chọn chất lượng Original từ thư viện" });
        TRANS.put("defaultOriginalQualityDesc", new String[] { "Requires \"Unlock ZCloud\" to work", "Yêu cầu bật patch \"Unlock ZCloud\"" });
        TRANS.put("defaultOriginalQualityPastedTitle", new String[] { "Send pasted images in Original quality", "Gửi ảnh dán ở chất lượng Original" });
        TRANS.put("defaultOriginalQualityShareTitle", new String[] { "Send shared images in Original quality", "Gửi ảnh chia sẻ ở chất lượng Original" });
        TRANS.put("defaultOriginalQualityCameraTitle", new String[] { "Send camera images in Original quality", "Gửi ảnh camera ở chất lượng Original" });

        TRANS.put("disappearingMessagesSubCategoryTitle", new String[] { "Disappearing messages", "Tin nhắn tự xoá" });
        TRANS.put("ttlOverrideTitle", new String[] { "Override disappearing messages config", "Ghi đè cấu hình tin nhắn tự xoá" });
        TRANS.put("ttlOverrideDesc", new String[] { "Only works in chats with disappearing messages enabled", "Chỉ áp dụng cho cuộc trò chuyện đang bật tin nhắn tự xoá" });
        TRANS.put("ttlTimeTitle", new String[] { "Disappearing message time (ms)", "Thời gian tin nhắn tự xoá (ms)" });
        TRANS.put("ttlTimeDesc", new String[] { "Enter value in milliseconds", "Nhập giá trị (mili giây)" });
        TRANS.put("videoCallVolumeTitle", new String[] { "Fix video call speaker volume", "Sửa lỗi nhỏ âm lượng gọi video" });
        TRANS.put("videoCallVolumeDesc", new String[] { "Force speaker route after video call connects", "Giữ âm thanh loa ngoài khi bắt đầu cuộc gọi video" });

        TRANS.put("notificationsCategoryTitle", new String[] { "Notifications & Calls", "Thông báo & Cuộc gọi" });
        TRANS.put("notificationsCategoryDesc", new String[] { "Control notifications and call alerts", "Tùy chỉnh thông báo và cảnh báo cuộc gọi" });
        TRANS.put("notificationsSubCategoryTitle", new String[] { "Notification tweaks", "Tùy chỉnh thông báo" });
        TRANS.put("muteMentionAllTitle", new String[] { "Mute @All in muted groups", "Tắt thông báo @All trong nhóm đã tắt tiếng" });
        TRANS.put("muteMentionAllDesc", new String[] { "Suppress @All alerts when the group is muted", "Chặn thông báo @All đối với nhóm đã tắt thông báo" });
        TRANS.put("promoNotificationFilterTitle", new String[] { "Filter promotional notifications", "Lọc thông báo quảng cáo" });
        TRANS.put("promoNotificationFilterDesc", new String[] { "Block Zalo Video and Social Story promo notifications", "Chặn thông báo quảng cáo Zalo Video và Story" });
        TRANS.put("strangerNotificationsTitle", new String[] { "Stranger notifications", "Thông báo từ người lạ" });
        TRANS.put("strangerNotificationsDesc", new String[] { "Show notifications for messages from strangers", "Hiển thị thông báo ngoài app cho tin nhắn người lạ" });
        TRANS.put("hideCallHangupToastTitle", new String[] { "Hide call-ended toast", "Ẩn thông báo người kia kết thúc cuộc gọi" });
        TRANS.put("hideCallHangupToastDesc", new String[] { "Suppress the toast shown when the other side hangs up", "Không hiện toast báo người bên kia đã cúp máy" });
        TRANS.put("notificationCooldownTitle", new String[] { "Notification cooldown", "Chống dội thông báo (Cooldown)" });
        TRANS.put("notificationCooldownDesc", new String[] { "Limit sound/vibration when a chat sends rapid messages", "Giới hạn chuông và rung khi cùng 1 hội thoại gửi nhiều tin liên tiếp" });
        TRANS.put("notificationCooldownOff", new String[] { "Off", "Tắt" });
        TRANS.put("hideFeedZaloVideoTitle", new String[] { "Hide Zalo Video tray in Newsfeed", "Ẩn khay Zalo Video trong Nhật ký" });
        TRANS.put("hideFeedZaloVideoDesc", new String[] { "Remove the Zalo Video tray shown between feed posts", "Loại bỏ khay video ngắn xuất hiện giữa các bài đăng" });
        TRANS.put("cameraSubCategoryTitle", new String[] { "In-app camera", "Camera trong Zalo" });
        TRANS.put("cameraRealPhotoTitle", new String[] { "Real full-resolution capture", "Chụp ảnh thật độ phân giải đầy đủ" });
        TRANS.put("cameraRealPhotoDesc", new String[] { "Disable GL preview snapshot fallback for sharper photos", "Tắt chụp khung preview OpenGL để ảnh nét hơn" });
        TRANS.put("cameraMaxQualityTitle", new String[] { "Maximize CameraX quality", "Ưu tiên chất lượng CameraX tối đa" });
        TRANS.put("cameraMaxQualityDesc", new String[] { "Prefer capture quality over shutter speed", "Ưu tiên chất lượng ảnh hơn tốc độ chụp" });
        TRANS.put("oaSubCategoryTitle", new String[] { "Official Accounts (OA)", "Tài khoản Official Account (OA)" });
        TRANS.put("oaHideAllTitle", new String[] { "Hide all OA accounts", "Ẩn toàn bộ tài khoản OA" });
        TRANS.put("oaHideAllDesc", new String[] { "Hide all OAs except whitelisted ones", "Ẩn mọi OA ngoại trừ các OA trong danh sách ngoại lệ" });
        TRANS.put("oaMuteNotiTitle", new String[] { "Mute blocked/hidden OA notifications", "Chặn thông báo OA bị ẩn/chặn" });
        TRANS.put("oaMuteNotiDesc", new String[] { "Block push notifications including forced OA alerts", "Chặn thông báo đẩy kể cả thông báo bắt buộc từ OA" });
        TRANS.put("oaManageListTitle", new String[] { "Manage OA block & whitelist", "Quản lý chặn & ngoại lệ OA" });
        TRANS.put("oaManageListDesc", new String[] { "Block individual OAs or keep banks/utilities visible", "Chặn lẻ từng OA hoặc giữ lại ngân hàng, điện lực, dịch vụ công" });
        TRANS.put("oaManageEmptyDesc", new String[] { "No OAs detected yet. Open your Messages tab or add an OA UID manually.", "Chưa phát hiện OA nào. Hãy mở tab Tin nhắn hoặc thêm UID thủ công." });
        TRANS.put("oaStateDefault", new String[] { "Default", "Mặc định" });
        TRANS.put("oaStateBlock", new String[] { "Blocked", "Chặn" });
        TRANS.put("oaStateAllow", new String[] { "Whitelist", "Ngoại lệ" });
        TRANS.put("oaAddUidTitle", new String[] { "Add OA UID", "Thêm UID OA" });
        TRANS.put("oaAddUidHint", new String[] { "Enter OA UID", "Nhập UID tài khoản OA" });
        TRANS.put("oaRuleSavedToast", new String[] { "Saved OA rule (refresh chat list to apply)", "Đã lưu quy tắc OA (làm mới danh sách chat để áp dụng)" });
        TRANS.put("multiSelectSubCategoryTitle", new String[] { "Multi-select limits", "Giới hạn chọn nhiều" });
        TRANS.put("multiSelectEnableTitle", new String[] { "Raise multi-select limits", "Tăng giới hạn chọn nhiều" });
        TRANS.put("multiSelectEnableDesc", new String[] { "Override max photos and messages selectable at once", "Ghi đè số lượng ảnh và tin nhắn tối đa chọn cùng lúc" });
        TRANS.put("multiSelectMaxPhotosTitle", new String[] { "Max photos per send", "Số ảnh tối đa mỗi lần gửi" });
        TRANS.put("multiSelectMaxPhotosDesc", new String[] { "Default Zalo limit is 50 (1–1000)", "Mặc định Zalo là 50 (1–1000)" });
        TRANS.put("multiSelectMaxMessagesTitle", new String[] { "Max selected messages", "Số tin nhắn tối đa chọn cùng lúc" });
        TRANS.put("multiSelectMaxMessagesDesc", new String[] { "Default Zalo limit is 50 (1–1000)", "Mặc định Zalo là 50 (1–1000)" });
        TRANS.put("stripExifTitle", new String[] { "Strip EXIF metadata (lossless)", "Xóa siêu dữ liệu EXIF (không nén lại)" });
        TRANS.put("stripExifDesc", new String[] { "Remove GPS, device info, date, XMP and MotionPhoto before upload", "Xóa GPS, tên máy, ngày chụp, XMP và MotionPhoto trước khi gửi ảnh" });
        TRANS.put("maxVideoQualityTitle", new String[] { "Force max video quality (1080p 60fps)", "Ép chất lượng video tối đa (1080p 60fps)" });
        TRANS.put("maxVideoQualityDesc", new String[] { "Raise transcode ceiling to 1080p, 60fps, and 8 Mbps", "Nâng trần nén video lên 1080p, 60fps và 8 Mbps" });
        TRANS.put("richTextFormattingTitle", new String[] { "Rich text formatting toolbar", "Thanh công cụ định dạng chữ (Rich text)" });
        TRANS.put("richTextFormattingDesc", new String[] { "Bold, italic, underline, size, color and lists in chat composer", "In đậm, nghiêng, gạch chân, cỡ chữ, màu chữ và danh sách khi soạn tin" });

        TRANS.put("groupCategoryTitle", new String[] { "Groups", "Nhóm" });
        TRANS.put("groupCategoryDesc", new String[] { "Customize group features", "Tùy chỉnh tính năng nhóm" });
        TRANS.put("groupRoleSubCategoryTitle", new String[] { "Group roles", "Vai trò trong nhóm" });
        TRANS.put("fakeGroupRoleTitle", new String[] { "Fake my role in groups", "Giả mạo vai trò trong nhóm" });
        TRANS.put("fakeGroupRoleDesc", new String[] { "Visual client-side role override for groups", "Giả mạo quyền hiển thị trên máy (chỉ phía giao diện)" });
        TRANS.put("fakeRoleTitle", new String[] { "Fake role", "Vai trò giả mạo" });
        TRANS.put("roleAdmin", new String[] { "Admin", "Phó nhóm" });
        TRANS.put("roleOwner", new String[] { "Owner", "Trưởng nhóm" });

        TRANS.put("converMenuSubCategoryTitle", new String[] { "Conversation menu", "Menu trò chuyện" });
        TRANS.put("extendedGridMenuTitle", new String[] { "Enable extended grid menu", "Kích hoạt chat menu mở rộng" });
        TRANS.put("extendedGroupRightMenuTitle", new String[] { "Enable extended group right menu", "Kích hoạt menu nhóm mở rộng" });
        TRANS.put("extendedGroupSettingMenuTitle", new String[] { "Enable extended group settings menu", "Kích hoạt menu cài đặt nhóm mở rộng" });

        TRANS.put("backupCategoryTitle", new String[] { "Backup & Sync", "Sao lưu & Đồng bộ" });
        TRANS.put("backupCategoryDesc", new String[] { "Customize message backup and sync timing", "Tùy chỉnh sao lưu và chu kỳ đồng bộ tin nhắn" });
        TRANS.put("backupSyncSubCategoryTitle", new String[] { "Sync schedule", "Lịch đồng bộ" });
        TRANS.put("enableBackupIntervalTitle", new String[] { "Custom message sync interval", "Tùy chỉnh chu kỳ đồng bộ tin nhắn" });
        TRANS.put("enableBackupIntervalDesc", new String[] { "Override the interval between automatic sync runs", "Thay đổi khoảng thời gian giữa các lần đồng bộ" });
        TRANS.put("backupIntervalHoursTitle", new String[] { "Sync interval (hours)", "Chu kỳ đồng bộ (giờ)" });
        TRANS.put("backupIntervalHoursDesc", new String[] { "Default 24 hours (minimum 1)", "Mặc định 24 giờ (tối thiểu 1)" });

        TRANS.put("mediaSavingSubCategoryTitle", new String[] { "Media saving", "Lưu ảnh & video" });
        TRANS.put("enableDownloadMediaTitle", new String[] { "Download photos, videos & stories", "Tải ảnh, video & story bài viết" });
        TRANS.put("enableDownloadMediaDesc", new String[] { "Add download option to feed and story menus", "Thêm nút tải về trong menu bài viết và story" });
        TRANS.put("enableHlsDownloadTitle", new String[] { "Download HLS streams", "Tải luồng HLS" });
        TRANS.put("enableHlsDownloadDesc", new String[] { "Remux .m3u8 streams to MP4", "Tải và ghép luồng .m3u8 thành MP4" });
        TRANS.put("enableExtendedMediaSaveTitle", new String[] { "Save Zalo Video (Short Video)", "Lưu Zalo Video (Video ngắn)" });
        TRANS.put("enableExtendedMediaSaveDesc", new String[] { "Add download option to Short Video action sheet", "Thêm nút tải video trong Zalo Video" });

        TRANS.put("notificationMarkReadTitle", new String[] { "Mark as read from notifications", "Đánh dấu đã đọc từ thông báo" });
        TRANS.put("notificationMarkReadDesc", new String[] { "Add Mark as read / Mark all actions to message notifications", "Thêm nút Đánh dấu đã đọc ngay trên thông báo" });

        TRANS.put("textReactionsTitle", new String[] { "Text reactions", "Thả cảm xúc bằng chữ" });
        TRANS.put("textReactionsDesc", new String[] { "Add custom text reaction input in the reaction sheet", "Thêm ô nhập chữ trực tiếp trong bảng chọn cảm xúc" });
        TRANS.put("sendPhotoStickerTitle", new String[] { "Send photo as Sticker", "Gửi ảnh thành Sticker" });
        TRANS.put("sendPhotoStickerDesc", new String[] { "Add Sticker button in photo picker and preview screens", "Thêm nút gửi ảnh thành Sticker trong chọn và xem ảnh" });

        TRANS.put("accentColorSubCategoryTitle", new String[] { "Theme & Accent", "Giao diện & Màu nhấn" });
        TRANS.put("amoledThemeTitle", new String[] { "AMOLED Dark theme", "Chủ đề tối AMOLED" });
        TRANS.put("amoledThemeDesc", new String[] { "Pure black dark mode (requires Dark mode & restart)", "Nền đen thuần cho chế độ tối (cần chế độ Tối & khởi động lại)" });
        TRANS.put("accentColorTitle", new String[] { "Accent color", "Màu nhấn" });
        TRANS.put("accentColorDesc", new String[] { "Pick preset, Monet or custom hex color (restart to apply)", "Chọn màu có sẵn, Monet hoặc mã hex (khởi động lại để áp dụng)" });

        TRANS.put("liquidGlassSubCategoryTitle", new String[] { "Liquid Glass", "Thanh tab Liquid Glass" });
        TRANS.put("liquidGlassTabBarTitle", new String[] { "Liquid Glass bottom tab bar", "Thanh tab nổi Liquid Glass" });
        TRANS.put("liquidGlassBubbleTitle", new String[] { "Show floating tab bubble", "Hiển thị bong bóng dưới tab" });
        TRANS.put("liquidGlassThemeTitle", new String[] { "Liquid Glass accent theme", "Màu chủ đề Liquid Glass" });
        TRANS.put("liquidThemeDefault", new String[] { "System Blue", "Xanh mặc định" });
        TRANS.put("liquidThemePink", new String[] { "Pink", "Hồng" });
        TRANS.put("liquidThemeCyan", new String[] { "Cyan", "Xanh ngọc" });

        TRANS.put("backgroundCategoryTitle", new String[] { "Background", "Hình nền" });
        TRANS.put("backgroundCategoryDesc", new String[] { "Customize background images", "Tùy chỉnh ảnh nền" });
        TRANS.put("backgroundImagesSubCategoryTitle", new String[] { "Background images", "Ảnh nền" });
        TRANS.put("customBackgroundTitle", new String[] { "Custom background", "Hình nền tùy chỉnh" });
        TRANS.put("addBackgroundImagesTitle", new String[] { "Add background images", "Thêm ảnh nền" });
        TRANS.put("addBackgroundImagesDesc", new String[] { "Pick one or more images to randomize", "Chọn một hoặc nhiều ảnh để dùng ngẫu nhiên" });
        TRANS.put("manageBackgroundImagesTitle", new String[] { "Manage background images", "Quản lý ảnh nền" });
        TRANS.put("manageBackgroundImagesDesc", new String[] { "Preview, select fixed wallpaper or delete images", "Xem trước, chọn ảnh cố định hoặc xóa từng ảnh" });
        TRANS.put("clearBackgroundImagesTitle", new String[] { "Clear custom background images", "Xóa ảnh nền tùy chỉnh" });
        TRANS.put("clearBackgroundImagesDesc", new String[] { "Remove all added images", "Xóa tất cả ảnh đã thêm" });
        TRANS.put("bgOpacityTitle", new String[] { "Background opacity (%)", "Độ mờ ảnh nền (%)" });
        TRANS.put("bgOpacityDesc", new String[] { "0 = hidden, 100 = full (default 15)", "0 = ẩn, 100 = rõ (mặc định 15)" });
        TRANS.put("bgBlurTitle", new String[] { "Background blur radius", "Độ làm mờ ảnh nền" });
        TRANS.put("bgBlurDesc", new String[] { "0 = sharp, 25 = maximum blur", "0 = sắc nét, 25 = mờ tối đa" });
        TRANS.put("bgImagesAdded", new String[] { "Added %d image(s), skipped %d duplicate(s).", "Đã thêm %d ảnh, bỏ qua %d ảnh trùng." });
        TRANS.put("bgImagesCleared", new String[] { "Cleared %d image(s)", "Đã xóa %d ảnh" });
        TRANS.put("bgImagesFailed", new String[] { "No valid image selected", "Không có ảnh hợp lệ nào được chọn" });
        TRANS.put("bgManagerEmpty", new String[] { "No saved background images yet.", "Chưa có ảnh nền nào được lưu." });
        TRANS.put("bgManagerModeRandom", new String[] { "Mode: Random", "Chế độ: Ngẫu nhiên" });
        TRANS.put("bgManagerModeFixed", new String[] { "Mode: Fixed image", "Chế độ: Ảnh cố định" });
        TRANS.put("bgManagerBadgeActive", new String[] { "Active", "Đang dùng" });
        TRANS.put("bgManagerActionSetFixed", new String[] { "Set as fixed background", "Đặt làm ảnh nền cố định" });
        TRANS.put("bgManagerActionPreview", new String[] { "View full image", "Xem phóng to" });
        TRANS.put("bgManagerActionDelete", new String[] { "Delete this image", "Xóa ảnh này" });
        TRANS.put("bgManagerBtnAdd", new String[] { "Add", "Thêm ảnh" });
        TRANS.put("bgManagerBtnRandom", new String[] { "Random", "Ngẫu nhiên" });
        TRANS.put("bgManagerBtnClearAll", new String[] { "Clear all", "Xóa tất cả" });
        TRANS.put("bgManagerBtnClose", new String[] { "Close", "Đóng" });
        TRANS.put("bgManagerClearConfirm", new String[] { "Delete all saved background images?", "Xóa toàn bộ ảnh nền đã lưu?" });
        TRANS.put("bgManagerSelectedToast", new String[] { "Selected fixed background", "Đã đặt làm ảnh nền cố định" });
        TRANS.put("bgManagerRandomToast", new String[] { "Switched to random background", "Đã chuyển sang chế độ ngẫu nhiên" });
        TRANS.put("bgManagerDeletedToast", new String[] { "Deleted background image", "Đã xóa ảnh nền" });

        TRANS.put("callRingtoneCategoryTitle", new String[] { "Call ringtone", "Nhạc chuông cuộc gọi" });
        TRANS.put("callRingtoneCategoryDesc", new String[] { "Customize incoming call ringtone", "Tùy chỉnh nhạc chuông cuộc gọi đến" });
        TRANS.put("callRingtoneSubCategoryTitle", new String[] { "Incoming-call sounds", "Âm thanh cuộc gọi đến" });
        TRANS.put("customRingtoneTitle", new String[] { "Custom call ringtone", "Nhạc chuông cuộc gọi tùy chỉnh" });
        TRANS.put("customRingtoneDesc", new String[] { "Play a saved audio file on each incoming call", "Phát tệp âm thanh đã lưu cho mỗi cuộc gọi đến" });
        TRANS.put("addRingtoneFilesTitle", new String[] { "Add ringtone files", "Thêm tệp nhạc chuông" });
        TRANS.put("addRingtoneFilesDesc", new String[] { "Pick one or more audio files", "Chọn một hoặc nhiều tệp âm thanh" });
        TRANS.put("manageRingtoneFilesTitle", new String[] { "Manage ringtone files", "Quản lý nhạc chuông" });
        TRANS.put("manageRingtoneFilesDesc", new String[] { "Listen, trim and set fixed or random ringtone", "Nghe thử, cắt đoạn và đặt nhạc chuông cố định/ngẫu nhiên" });
        TRANS.put("clearRingtoneFilesTitle", new String[] { "Clear custom ringtone files", "Xóa tệp nhạc chuông tùy chỉnh" });
        TRANS.put("clearRingtoneFilesDesc", new String[] { "Remove all added audio files", "Xóa tất cả tệp âm thanh đã thêm" });
        TRANS.put("ringtoneFilesAdded", new String[] { "Added %d ringtone file(s), skipped %d duplicate(s).", "Đã thêm %d tệp nhạc chuông, bỏ qua %d tệp trùng." });
        TRANS.put("ringtoneFilesCleared", new String[] { "Cleared %d ringtone file(s)", "Đã xóa %d tệp nhạc chuông" });
        TRANS.put("ringtoneFilesFailed", new String[] { "No valid audio file selected", "Không có tệp âm thanh hợp lệ nào được chọn" });
        TRANS.put("ringtoneManagerEmpty", new String[] { "No saved ringtone files yet.", "Chưa có tệp nhạc chuông nào được lưu." });
        TRANS.put("ringtoneManagerBtnAdd", new String[] { "Add file", "Thêm tệp" });
        TRANS.put("ringtoneManagerModeFixed", new String[] { "Mode: Fixed ringtone", "Chế độ: Nhạc chuông cố định" });
        TRANS.put("ringtoneManagerActionSetFixed", new String[] { "Set as fixed ringtone", "Đặt làm nhạc chuông cố định" });
        TRANS.put("ringtoneManagerActionTrim", new String[] { "Trim & preview audio", "Cắt đoạn & nghe trước" });
        TRANS.put("ringtoneManagerActionRename", new String[] { "Rename file", "Đổi tên tệp" });
        TRANS.put("ringtoneManagerActionDelete", new String[] { "Delete this file", "Xóa tệp này" });
        TRANS.put("ringtoneRenameTitle", new String[] { "Rename ringtone", "Đổi tên nhạc chuông" });
        TRANS.put("ringtoneRenameSuccess", new String[] { "Renamed ringtone file", "Đã đổi tên tệp nhạc chuông" });
        TRANS.put("ringtoneRenameFailed", new String[] { "Invalid or duplicate file name", "Tên tệp không hợp lệ hoặc đã tồn tại" });
        TRANS.put("ringtoneManagerSelectedToast", new String[] { "Selected fixed ringtone", "Đã đặt làm nhạc chuông cố định" });
        TRANS.put("ringtoneManagerRandomToast", new String[] { "Switched to random ringtone", "Đã chuyển sang chế độ ngẫu nhiên" });
        TRANS.put("ringtoneManagerDeletedToast", new String[] { "Deleted ringtone file", "Đã xóa tệp nhạc chuông" });
        TRANS.put("ringtoneManagerClearConfirm", new String[] { "Delete all saved ringtone files?", "Xóa toàn bộ tệp nhạc chuông đã lưu?" });
        TRANS.put("ringtonePlayError", new String[] { "Cannot play this audio file", "Không thể phát tệp âm thanh này" });
        TRANS.put("ringtoneTrimTitle", new String[] { "Trim ringtone", "Cắt đoạn nhạc chuông" });
        TRANS.put("ringtoneTrimTooShort", new String[] { "Audio is too short to trim", "Đoạn âm thanh quá ngắn để cắt" });
        TRANS.put("ringtoneTrimRange", new String[] { "Selected: %s -> %s", "Đoạn chọn: %s -> %s" });
        TRANS.put("ringtoneTrimStart", new String[] { "Start: %s", "Bắt đầu: %s" });
        TRANS.put("ringtoneTrimEnd", new String[] { "End: %s", "Kết thúc: %s" });
        TRANS.put("ringtoneTrimPreview", new String[] { "Preview selection", "Nghe thử đoạn chọn" });
        TRANS.put("ringtoneTrimStopPreview", new String[] { "Stop preview", "Dừng nghe thử" });
        TRANS.put("ringtoneTrimSaveAndSet", new String[] { "Trim & set ringtone", "Cắt & đặt nhạc chuông" });
        TRANS.put("ringtoneTrimWorking", new String[] { "Trimming audio...", "Đang cắt âm thanh..." });
        TRANS.put("ringtoneTrimSuccess", new String[] { "Trimmed and set as fixed ringtone", "Đã cắt và đặt làm nhạc chuông cố định" });
        TRANS.put("ringtoneTrimFailed", new String[] { "Failed to trim this audio file", "Cắt đoạn âm thanh thất bại" });

        TRANS.put("callRecordingCategoryTitle", new String[] { "Call Recording", "Ghi âm cuộc gọi" });
        TRANS.put("callRecordingCategoryDesc", new String[] { "Call Recording Settings", "Cài đặt ghi âm cuộc gọi" });
        TRANS.put("callRecordingSubCategoryTitle", new String[] { "Call recording", "Ghi âm cuộc gọi" });
        TRANS.put("enableCallRecordingTitle", new String[] { "Auto-record calls", "Tự động ghi âm cuộc gọi" });
        TRANS.put("enableCallRecordingDesc", new String[] { "Record 1-1 voice and video calls using native recorder", "Ghi âm cuộc gọi thoại và video 1-1 bằng bộ ghi âm gốc" });
        TRANS.put("enableGroupCallRecordingTitle", new String[] { "Auto-record group calls", "Tự động ghi âm cuộc gọi nhóm" });
        TRANS.put("enableGroupCallRecordingDesc", new String[] { "Mix and record group call audio as .wav in HTZaloPatches", "Trộn và ghi âm cuộc gọi nhóm thành tệp .wav trong HTZaloPatches" });
        TRANS.put("scheduledMessagesTitle", new String[] { "Scheduled messages", "Hẹn giờ gửi tin nhắn" });
        TRANS.put("scheduledMessagesDesc", new String[] { "Schedule, view or cancel pending text messages", "Thêm, xem hoặc hủy tin nhắn đang hẹn giờ gửi" });
        TRANS.put("scheduledAutoDeleteCloudTitle", new String[] { "Auto-delete temp media in My Documents", "Tự xóa ảnh/video tạm trong Cloud của tôi" });
        TRANS.put("scheduledAutoDeleteCloudDesc", new String[] { "Delete pre-uploaded images/videos from My Documents after scheduled send finishes", "Sau khi gửi tin hẹn giờ xong, tự động xóa ảnh/video đã tải tạm trong Cloud của tôi (My Documents)" });
        TRANS.put("personalPromosSubCategoryTitle", new String[] { "Personal tab promotions", "Quảng cáo Tab Cá nhân" });
        TRANS.put("hidePromoZCloudTitle", new String[] { "Hide ZCloud", "Ẩn ZCloud" });
        TRANS.put("hidePromoZCloudDesc", new String[] { "Hide ZCloud promotion in Personal tab", "Ẩn mục quảng cáo ZCloud ở Tab Cá nhân" });
        TRANS.put("hidePromoZStyleTitle", new String[] { "Hide ZStyle", "Ẩn ZStyle" });
        TRANS.put("hidePromoZStyleDesc", new String[] { "Hide ZStyle promos in Personal tab and chat list", "Ẩn ZStyle ở Tab Cá nhân và danh sách chat" });
        TRANS.put("hidePromoBATitle", new String[] { "Hide Business Account promo", "Ẩn Tài khoản Doanh nghiệp" });
        TRANS.put("hidePromoBADesc", new String[] { "Hide Business Account banner in Personal tab", "Ẩn banner Tài khoản Doanh nghiệp ở Tab Cá nhân" });
        TRANS.put("hideOnlinePrivatelyTitle", new String[] { "Lock online status", "Khóa trạng thái trực tuyến" });
        TRANS.put("hideOnlinePrivatelyDesc", new String[] { "Stop updating your online status to the server until turned off or you interact (recommended with Hide seen status)", "Ngưng cập nhật trạng thái trực tuyến lên server cho tới khi tắt chức năng hoặc tương tác với hệ thống (Nên bật Ẩn trạng thái đã xem)" });
        TRANS.put("openCallRecordingsTitle", new String[] { "Saved call recordings", "Danh sách bản ghi âm" });
        TRANS.put("openCallRecordingsDesc", new String[] { "Listen, delete or export saved recordings", "Nghe lại, xóa hoặc xuất các bản ghi âm đã lưu" });

        TRANS.put("configBackupRestoreSubCategoryTitle", new String[] { "Configuration backup & restore", "Sao lưu & Khôi phục cấu hình" });
        TRANS.put("exportConfigFileTitle", new String[] { "Export configuration file", "Xuất tệp cấu hình" });
        TRANS.put("exportConfigFileDesc", new String[] { "Save to Downloads/HTZaloPatches", "Lưu vào thư mục Downloads/HTZaloPatches" });
        TRANS.put("importConfigFileTitle", new String[] { "Import configuration from file", "Nhập cấu hình từ tệp" });
        TRANS.put("importConfigFileDesc", new String[] { "Choose a JSON file", "Chọn tệp JSON từ bộ nhớ" });
        TRANS.put("resetConfigTitle", new String[] { "Reset configuration", "Đặt lại cấu hình" });
        TRANS.put("resetConfigDesc", new String[] { "Clear all saved settings back to defaults", "Xóa toàn bộ cài đặt về mặc định" });
        TRANS.put("exportSuccessFormat", new String[] { "Exported config file to: %s", "Đã xuất tệp cấu hình ra: %s" });
        TRANS.put("exportFailed", new String[] { "Export failed (permission denied)!", "Xuất cấu hình thất bại (không có quyền bộ nhớ)!" });
        TRANS.put("openFilePickerFailed", new String[] { "Cannot find activity to open file picker!", "Không tìm thấy Activity để mở trình chọn file!" });
        TRANS.put("importSuccess", new String[] { "Configuration imported successfully, restart app to apply.", "Đã nhập cấu hình, khởi động lại app để áp dụng." });
        TRANS.put("importFailed", new String[] { "Failed to read or parse configuration file!", "Không thể đọc tệp hoặc định dạng JSON không hợp lệ!" });
        TRANS.put("resetSuccess", new String[] { "Configuration reset. Restart app to apply.", "Đã đặt lại cấu hình. Khởi động lại app để áp dụng." });

        TRANS.put("save", new String[] { "Save", "Lưu" });
        TRANS.put("cancel", new String[] { "Cancel", "Hủy" });
        TRANS.put("noDynamicSettingsText", new String[] { "No configurable patches selected.", "Chưa chọn patch nào có tùy chỉnh trong ứng dụng." });
        TRANS.put("restartAppBtnTitle", new String[] { "Restart app", "Khởi động lại ứng dụng" });
        TRANS.put("restartRequiredBanner", new String[] { "Restart Zalo to apply recent changes.", "Cần khởi động lại Zalo để áp dụng các thay đổi vừa bật/tắt." });
        TRANS.put("restartNowShort", new String[] { "Restart", "Khởi động lại" });
        TRANS.put("versionFooter", new String[] { "HT Zalo Patches v1.4.5", "HT Zalo Patches v1.4.5" });

        TRANS.put("optionsCategoryTitle", new String[] { "Options", "Tùy chọn" });
        TRANS.put("optionsCategoryDesc", new String[] { "Pause patches or support the author", "Tạm dừng bản vá hoặc ủng hộ tác giả" });
        TRANS.put("optionsSubCategoryTitle", new String[] { "Patch control", "Điều khiển bản vá" });
        TRANS.put("pausePatchesTitle", new String[] { "Pause HT Zalo Patches", "Tạm dừng HT Zalo Patches" });
        TRANS.put("pausePatchesDesc", new String[] { "Temporarily disable all patch features while keeping your saved settings", "Tạm ngưng mọi tính năng bản vá nhưng vẫn giữ nguyên cấu hình đã lưu" });
        TRANS.put("pausedBannerMsg", new String[] { "HT Zalo Patches is paused. All features are temporarily disabled (settings are kept).", "Bạn đang tạm dừng HT Zalo Patches. Mọi tính năng đang tắt tạm thời (cấu hình vẫn được giữ nguyên)." });
        TRANS.put("resumePatchesBtn", new String[] { "Re-enable HT Zalo Patches", "Bật lại HT Zalo Patches" });
        TRANS.put("donateTitle", new String[] { "Buy the author a coffee", "Ủng hộ tác giả ly cafe" });
        TRANS.put("donateAccountLabel", new String[] { "Techcombank • 16249999999999\nHUYNH HUU TIEN", "Techcombank • 16249999999999\nHUYNH HUU TIEN" });
        TRANS.put("saveQrBtn", new String[] { "Save account QR", "Lưu tài khoản" });
        TRANS.put("copyAccountBtn", new String[] { "Copy account number", "Sao chép STK" });
        TRANS.put("qrSavedToast", new String[] { "Saved QR image to Pictures/HTZaloPatches", "Đã lưu mã QR vào Pictures/HTZaloPatches" });
        TRANS.put("qrSaveFailedToast", new String[] { "Failed to save QR image", "Lưu mã QR thất bại" });
        TRANS.put("accountCopiedToast", new String[] { "Copied account number: 16249999999999", "Đã sao chép STK: 16249999999999" });
    }

    private ZaloStrings()
    {
    }

    public static boolean isEnglish(Context context)
    {
        try
        {
            Context target = context;
            if (target == null)
            {
                target = ZaloSignatureBypass.getAppContext();
            }
            Locale locale = null;
            if (target != null && target.getResources() != null)
            {
                Configuration cfg = target.getResources().getConfiguration();
                if (cfg != null)
                {
                    if (Build.VERSION.SDK_INT >= 24)
                    {
                        LocaleList locales = cfg.getLocales();
                        if (locales != null && locales.isEmpty() == false)
                        {
                            locale = locales.get(0);
                        }
                    }
                    else
                    {
                        locale = cfg.locale;
                    }
                }
            }
            if (locale == null)
            {
                locale = Locale.getDefault();
            }
            if (locale != null && "en".equalsIgnoreCase(locale.getLanguage()) == true)
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
        }
        return false;
    }

    public static String tr(String key)
    {
        return tr(null, key);
    }

    public static String tr(Context context, String key)
    {
        if (key == null)
        {
            return "";
        }
        String[] pair = TRANS.get(key);
        if (pair == null || pair.length == 0)
        {
            return key;
        }
        if (isEnglish(context) == true)
        {
            return pair[0];
        }
        if (pair.length > 1)
        {
            return pair[1];
        }
        return pair[0];
    }

    public static String trFormat(Context context, String key, Object... args)
    {
        String pattern = tr(context, key);
        if (args == null || args.length == 0)
        {
            return pattern;
        }
        try
        {
            return String.format(pattern, args);
        }
        catch (Throwable ignored)
        {
        }
        return pattern;
    }
}
