[English](README.md) | **Tiếng Việt**

# HT Zalo Patches

![Phiên bản](https://img.shields.io/badge/version-1.4.5-blue)
![Số bản vá](https://img.shields.io/badge/patches-55-brightgreen)
![Zalo hỗ trợ](https://img.shields.io/badge/Zalo-26.09.01%20--%2026.12.01%20(arm64--v8a)-0068FF)
![Giấy phép](https://img.shields.io/badge/license-GPLv3-orange)

Bộ bản vá [Morphe](https://github.com/MorpheApp) thuần non-root cho **Zalo** (`com.zing.zalo`).

> **Kho mã nguồn:** `https://github.com/huutien113/ht-zalo-patches`

---

## Tính năng nổi bật

- **Quyền riêng tư & Ẩn danh:** Chế độ cú đêm hẹn giờ ẩn mình, ẩn trạng thái đang nhập, ẩn Đã xem, ẩn Đã nhận, xem Story ẩn danh, hiện chính xác thời gian truy cập cuối, mở link ngoài bằng trình duyệt mặc định, vượt bảo vệ đoạn chat và cho phép chụp ảnh đại diện/ảnh bìa.
- **Tin nhắn & Đa phương tiện:** Chống thu hồi và chống xóa tin nhắn với bong bóng nổi bật, xác nhận trước khi thu hồi, ghi âm cuộc gọi 1-1 tự động (`.wav`), nhạc chuông cuộc gọi tùy chỉnh kèm trình cắt âm thanh, lưu ảnh/video/bài đăng/Khoảnh khắc/Zalo Video, giữ Big File hết hạn vẫn mở được, gửi ảnh chất lượng gốc mặc định, phản ứng chữ tùy ý, gửi ảnh thành sticker và chia sẻ bộ sticker ẩn.
- **Giao diện & Cá nhân hóa:** Giao diện tối AMOLED đen thuần `#000000`, đổi màu nhấn (bảng màu sẵn, Monet từ hình nền hoặc mã Hex), hình nền màn hình chính kèm chỉnh mờ/độ đục, thanh tab nổi Liquid Glass, thanh chip lọc hộp thư (`Tất cả` / `Cá nhân` / `Nhóm` / `OA` / `Người lạ`), ẩn/hiện tab dưới, tinh chỉnh icon danh sách chat và mở rộng menu nhóm/hộp thoại.
- **Mở khóa & Gỡ giới hạn:** Mở khóa ZCloud, mở khóa ZStyle, khôi phục nhạc đại diện Zing MP3, bật mã hóa E2EE cho người lạ, nhãn phân loại hội thoại, biệt danh nhóm, ghim không giới hạn & tin nhắn nhanh không giới hạn, khôi phục menu DevTools.
- **Quảng cáo, Theo dõi & Sao lưu:** Chặn quảng cáo danh sách chat, Nhật ký, Tab Cá nhân và Zalo Video; tắt log/telemetry/DoH; khôi phục sao lưu tin nhắn & media lên Google Drive qua microG-RE.

<details>
<summary><strong>Danh sách đầy đủ 55 bản vá (v1.4.5)</strong></summary>

| # | Tên patch trong Morphe | Mặc định | Mô tả |
| :-: | :--- | :-: | :--- |
| 1 | Allow avatar/cover screenshots | `false` | Cho phép chụp màn hình ảnh đại diện và ảnh bìa. |
| 2 | Anonymous story view | `false` | Thêm công tắc xem Nhật ký / Story ẩn danh trong Quyền riêng tư. |
| 3 | Anti-recall & anti-delete | `false` | Giữ lại tin nhắn đã thu hồi và đã xóa kèm khung màu đánh dấu. |
| 4 | Block Zalo Video ads | `false` | Chặn quảng cáo overlay, outstream, deeplink và Zinstant trong Zalo Video. |
| 5 | Bypass Drive contacts permission | `false` | Bỏ qua hộp thoại xin quyền danh bạ khi sao lưu/khôi phục Google Drive. |
| 6 | Bypass conversation protection | `false` | Vượt chặn chụp ảnh màn hình và quay màn hình trong đoạn chat bảo vệ. |
| 7 | Bypass signature check | `true` | Vượt kiểm tra chữ ký, tên gói và tiến trình Zalo bằng Morphe thuần. |
| 8 | Call recorder | `false` | Tự động ghi âm cuộc gọi thoại và video 1-1 bằng bộ ghi âm gốc của Zalo. |
| 9 | Chat list icon tweaks | `false` | Ẩn icon MyCloud/OA/tắt thông báo và lọc emoji trong danh sách chat. |
| 10 | Clone app | `false` | Đổi tên gói và tên ứng dụng để cài song song nhiều bản Zalo. |
| 11 | Config import & export | `false` | Sao lưu, khôi phục và đặt lại cấu hình các bản vá. |
| 12 | Confirm before recall | `false` | Hiện hộp thoại xác nhận trước khi thu hồi tin nhắn. |
| 13 | Custom background | `false` | Đặt ảnh nền tùy chỉnh kèm độ mờ đục và làm mờ cho màn hình chính. |
| 14 | Custom backup sync interval | `false` | Tùy chỉnh chu kỳ đồng bộ sao lưu tin nhắn theo giờ. |
| 15 | Custom call ringtone | `false` | Thay nhạc chuông cuộc gọi đến bằng file âm thanh lưu sẵn hoặc tự cắt. |
| 16 | Customize bottom tabs | `false` | Bật/tắt hiển thị các tab điều hướng phía dưới. |
| 17 | Default original quality | `false` | Mặc định chọn chất lượng Gốc khi gửi ảnh (thư viện, chia sẻ, camera, dán). |
| 18 | Disable DoH | `false` | Chặn Zalo tự bật DNS-over-HTTPS trong NativeSocket. |
| 19 | Disable tracking & logging | `false` | Tắt log Firebase, endpoint QoS của Zalo và các gói theo dõi hành vi. |
| 20 | Download media | `false` | Thêm tùy chọn lưu về máy cho bài viết, ảnh, video, Story và Zalo Video. |
| 21 | Enable E2EE for strangers | `false` | Mở tùy chọn mã hóa đầu cuối cho tin nhắn người lạ và nhóm. |
| 22 | Enable conversation labels | `false` | Mở khóa nhãn phân loại hội thoại và quản lý thẻ. |
| 23 | Enable group nicknames | `false` | Cho phép đặt biệt danh cho thành viên trong nhóm chat. |
| 24 | Extend passcode grace period | `false` | Kéo dài thời gian chờ trước khi Zalo yêu cầu nhập lại mật khẩu. |
| 25 | Extended conversation & group menus | `false` | Mở rộng menu lưới trong chat, menu phải và cài đặt nhóm. |
| 26 | Fake group role | `false` | Giả lập quyền Quản trị viên hoặc Trưởng nhóm phía client. |
| 27 | Fix video call speaker volume | `false` | Ép cuộc gọi video luôn giữ âm lượng loa ngoài. |
| 28 | Hide chat & timeline ads | `false` | Ẩn quảng cáo danh sách chat, banner ZCloud và quảng cáo ZInstant ở Nhật ký. |
| 29 | Hide delivery receipts | `false` | Thêm công tắc chặn gửi trạng thái "Đã nhận" trong Quyền riêng tư. |
| 30 | Hide fullscreen effects | `false` | Chặn hiệu ứng toàn màn hình (mưa icon, tiệc tùng...) trong khung chat. |
| 31 | Hide personal tab promotions | `false` | Ẩn quảng cáo Tài khoản Doanh nghiệp, ZCloud và zStyle ở Tab Cá nhân & danh sách chat. |
| 32 | Hide quick heart | `false` | Thêm công tắc ẩn nút thả tim nhanh bên cạnh tin nhắn. |
| 33 | Hide seen status | `false` | Thêm công tắc ẩn trạng thái "Đã xem" trong Quyền riêng tư. |
| 34 | Hide typing status | `false` | Thêm công tắc ẩn trạng thái "Đang nhập..." ở chat 1-1 và nhóm. |
| 35 | Inbox filter chips | `false` | Thêm thanh chip lọc `Tất cả` / `Cá nhân` / `Nhóm` / `OA` / `Người lạ` trên hộp thư. |
| 36 | Keep expired media | `false` | Giữ các Big File đã hết hạn vẫn mở xem được trong chat. |
| 37 | Liquid glass tab bar | `false` | Thay thanh tab dưới bằng thanh nổi trong suốt bo góc kiểu Liquid Glass. |
| 38 | MicroG support | `false` | Hỗ trợ microG-RE để sao lưu/khôi phục Google Drive không cần Google Play Services. |
| 39 | Mute @All in muted groups | `false` | Chặn thông báo `@All` trong các nhóm đã tắt thông báo. |
| 40 | Night Owl mode | `false` | Thêm Chế độ cú đêm hẹn giờ ẩn danh tự động trong Quyền riêng tư. |
| 41 | Notification enhancements | `false` | Thêm nút Đánh dấu đã đọc trên thông báo, lọc thông báo quảng cáo, bật thông báo người lạ và ẩn toast kết thúc cuộc gọi. |
| 42 | Open links externally | `false` | Thêm công tắc mở liên kết ngoài bằng trình duyệt hệ thống thay cho WebView Zalo. |
| 43 | Override disappearing messages TTL | `false` | Ghi đè thời gian tự xóa của tin nhắn tự hủy khi bật. |
| 44 | Restore DevTools menu | `false` | Khôi phục và bật các mục DevTools ẩn trong phần Giới thiệu Zalo. |
| 45 | Restore Google Drive backup | `false` | Khôi phục sao lưu/khôi phục Google Drive và gỡ giới hạn ngày sao lưu media. |
| 46 | Restore profile music | `false` | Khôi phục chọn nhạc đại diện trang cá nhân qua Zing MP3 thay cho ZStyle. |
| 47 | Settings menu | `true` | Thêm mục cài đặt HT Zalo Patches trong Tab Cá nhân cho các patch bật/tắt động. |
| 48 | Share hidden stickers | `false` | Cho phép chia sẻ các bộ sticker ẩn từ menu bộ sticker. |
| 49 | Show exact last seen | `false` | Hiển thị thời gian truy cập gần nhất chính xác thay vì dạng tương đối. |
| 50 | Text reaction and photo sticker | `false` | Thêm nhập cảm xúc chữ tùy chỉnh và nút gửi ảnh dạng Sticker trong trình chọn/xem ảnh. |
| 51 | Theme and accent color | `false` | Thêm chế độ tối AMOLED đen thuần và tùy biến màu nhấn (Preset, Monet, Hex). |
| 52 | Unlimited pinned conversations | `false` | Gỡ giới hạn số cuộc trò chuyện ghim và hạn mức tạo cộng đồng. |
| 53 | Unlimited quick messages | `false` | Gỡ giới hạn số lượng tin nhắn nhanh và chặn đồng bộ ghi đè cục bộ. |
| 54 | Unlock ZCloud | `false` | Mở khóa tính năng gói ZCloud và thời hạn sử dụng không giới hạn. |
| 55 | Unlock ZStyle | `false` | Mở khóa giao diện và tùy chỉnh trang cá nhân ZStyle. |

</details>

---

## Hướng dẫn cài đặt (Morphe Manager)

### Yêu cầu

- Đã cài **Morphe Manager** trên Android.
- File **APK Zalo gốc** (`arm64-v8a`, khuyên dùng bản `26.11.02` hoặc `26.12.01`; xem đầy đủ phiên bản hỗ trợ `26.09.01` – `26.12.01` tại [patches-list.json](patches-list.json)).
- **microG-RE** (tùy chọn, chỉ cần nếu bật `MicroG support` để sao lưu/khôi phục Google Drive).

### Các bước thực hiện

1. Tải file `patches-x.x.x.mpp` mới nhất tại mục [Releases](https://github.com/huutien113/ht-zalo-patches/releases) (hoặc tự build theo hướng dẫn bên dưới).
2. Mở **Morphe Manager**, nạp gói `.mpp` vừa tải (hoặc thêm nguồn patch của repo này).
3. Chọn APK Zalo gốc, giữ bật `Bypass signature check` và `Settings menu`, sau đó tích chọn các patch bạn cần.
4. Tiến hành vá (Patch) và cài đặt APK đầu ra.
5. Mở Zalo và vào **Cá nhân -> HT Zalo Patches** để bật/tắt chi tiết từng tính năng.

---

## Tự build từ mã nguồn

### Chuẩn bị

- **JDK 17+**
- **Android SDK** (khai báo `sdk.dir` trong `local.properties` hoặc biến môi trường `ANDROID_HOME`)

### Lệnh build

**Windows (PowerShell):**

```powershell
.\gradlew.bat :patches:buildAndroid generatePatchesList --no-daemon --console=plain
```

**Linux / macOS:**

```bash
./gradlew :patches:buildAndroid generatePatchesList --no-daemon --console=plain
```

File gói vá sau khi build nằm tại `patches/build/libs/patches-1.4.5.mpp` và danh sách metadata được cập nhật vào `patches-list.json`.

---

## Lưu ý quan trọng

- **ZCloud và `Clone app`:** Không nên bật `Clone app` nếu bạn dùng ZCloud vì máy chủ ZCloud kiểm tra đúng `com.zing.zalo` và ràng buộc Android KeyStore.
- **Tính năng cần khởi động lại:** Các công tắc yêu cầu khởi động lại (như **Chế độ tối AMOLED**) sẽ chỉ áp dụng đồng bộ hoàn toàn sau khi bạn đóng hẳn và mở lại Zalo.
- **Thư mục lưu dữ liệu:** File ghi âm cuộc gọi, nhạc chuông và hình nền tùy chỉnh được lưu trong `filesDir/HTZaloPatches/` của ứng dụng.

---

## Ghi công

- [Morphe](https://github.com/MorpheApp) — Nền tảng và công cụ vá
- [LSPosed/AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) — Hỗ trợ truy cập Hidden API trên Android 9+

---

## Miễn trừ trách nhiệm & Giấy phép

Dự án được phát hành cho mục đích **học tập và nghiên cứu cá nhân**. Không liên kết, không được tài trợ hay đại diện cho VNG Corporation hoặc Zalo. Người dùng tự chịu trách nhiệm khi sử dụng các bản vá này.

Phát hành theo giấy phép [GNU General Public License v3.0](LICENSE).
