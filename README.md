**English** | [Tiếng Việt](README.vi.md)

# HT Zalo Patches

![Version](https://img.shields.io/badge/version-1.4.5-blue)
![Patches](https://img.shields.io/badge/patches-55-brightgreen)
![Target](https://img.shields.io/badge/Zalo-26.09.01%20--%2026.12.01%20(arm64--v8a)-0068FF)
![License](https://img.shields.io/badge/license-GPLv3-orange)

Pure non-root [Morphe](https://github.com/MorpheApp) patches for **Zalo** (`com.zing.zalo`).

> **Repository:** `https://github.com/huutien113/ht-zalo-patches`

---

## Highlights

- **Privacy & Stealth:** Night Owl scheduled stealth mode, hide typing indicators, hide seen receipts, hide delivery receipts, anonymous story viewing, exact last seen timestamps, external browser link opening, bypass chat protection, and allow avatar/cover screenshots.
- **Chat & Media:** Keep recalled and deleted messages visible with highlighted bubbles, confirmation before recall, native 1-1 call recorder (`.wav`), custom/trimmed incoming call ringtones, media downloader (posts, photos, videos, stories, Zalo Short Video), keep expired Big Files openable, default Original photo quality, custom text reactions, send photos as stickers, and share hidden sticker packs.
- **UI & Customization:** True `#000000` AMOLED dark mode, customizable accent colors (presets, Material You/Monet, custom hex), custom blurred/dimmed main background images, floating translucent Liquid Glass tab bar, inbox filter chips (`All` / `Chats` / `Groups` / `OA` / `Strangers`), bottom tab customization, chat list icon tweaks, and extended group/conversation menus.
- **Unlocks & Limits Removed:** Unlock ZCloud, Unlock ZStyle, restore Zing MP3 profile music, enable E2EE for strangers, conversation labels, group nicknames, unlimited pinned conversations & quick messages, and DevTools menu.
- **Ads, Telemetry & Backup:** Block chat, timeline, personal tab promo, and Zalo Video ads; disable tracking/QoS/DoH; restore Google Drive backup & media sync with microG-RE support.

<details>
<summary><strong>All 55 Patches (v1.4.5)</strong></summary>

| # | Patch | Default | Description |
| :-: | :--- | :-: | :--- |
| 1 | Allow avatar/cover screenshots | `false` | Allows taking screenshots of profile avatars and cover photos. |
| 2 | Anonymous story view | `false` | Adds a Privacy setting toggle to view stories anonymously. |
| 3 | Anti-recall & anti-delete | `false` | Keeps recalled and deleted messages visible with highlighted bubbles. |
| 4 | Block Zalo Video ads | `false` | Blocks native overlay, outstream, deeplink, and Zinstant ads in Zalo Video. |
| 5 | Bypass Drive contacts permission | `false` | Bypass Google Drive backup and restore contacts permission prompts. |
| 6 | Bypass conversation protection | `false` | Bypasses conversation screenshot and recording protection. |
| 7 | Bypass signature check | `true` | Pure Morphe bypass for Zalo signature and package/process checks. |
| 8 | Call recorder | `false` | Automatically records 1-1 voice and video calls using Zalo's native recorder. |
| 9 | Chat list icon tweaks | `false` | Adds UI settings to hide MyCloud/OA/mute icons and strip emojis in chat list. |
| 10 | Clone app | `false` | Change Zalo package name and update the app name to allow multiple installations. |
| 11 | Config import & export | `false` | Adds configuration backup, restore, and reset options in settings. |
| 12 | Confirm before recall | `false` | Shows a confirmation dialog before recalling a message. |
| 13 | Custom background | `false` | Adds customizable background image, opacity, and blur on the main screen. |
| 14 | Custom backup sync interval | `false` | Allows customizing the message sync interval in hours. |
| 15 | Custom call ringtone | `false` | Replaces incoming call ringtone with saved or trimmed custom audio files. |
| 16 | Customize bottom tabs | `false` | Adds UI settings to show or hide bottom navigation tabs. |
| 17 | Default original quality | `false` | Defaults photo uploads (gallery, share, camera, pasted) to Original quality. |
| 18 | Disable DoH | `false` | Prevents Zalo from enabling DNS-over-HTTPS in NativeSocket. |
| 19 | Disable tracking & logging | `false` | Disables Firebase transport logging, Zalo QoS endpoints, and tracking uploads. |
| 20 | Download media | `false` | Adds download options to feed posts, photos, videos, stories, and Zalo Short Video. |
| 21 | Enable E2EE for strangers | `false` | Enables end-to-end encryption options for stranger and group chats. |
| 22 | Enable conversation labels | `false` | Unlocks conversation category labels and tag management. |
| 23 | Enable group nicknames | `false` | Allows setting custom nicknames for members in group chats. |
| 24 | Extend passcode grace period | `false` | Extends the delay before Zalo asks for passcode again. |
| 25 | Extended conversation & group menus | `false` | Adds extended chat grid menu, group right menu, and group settings options. |
| 26 | Fake group role | `false` | Client-side fake Admin or Owner role in groups. |
| 27 | Fix video call speaker volume | `false` | Forces video calls to keep speaker audio output. |
| 28 | Hide chat & timeline ads | `false` | Hides chat list ads, ZCloud banner, and timeline ZInstant ads. |
| 29 | Hide delivery receipts | `false` | Adds a Privacy setting toggle to block delivery receipts. |
| 30 | Hide fullscreen effects | `false` | Blocks fullscreen chat effects such as rain and party animations. |
| 31 | Hide personal tab promotions | `false` | Hides Business Account, ZCloud, and zStyle promos in the Personal tab and chat list. |
| 32 | Hide quick heart | `false` | Adds a setting toggle to hide the quick heart reaction button next to chat messages. |
| 33 | Hide seen status | `false` | Adds a Privacy setting toggle to hide seen receipts. |
| 34 | Hide typing status | `false` | Adds a Privacy setting toggle to hide typing indicators in 1-1 and group chats. |
| 35 | Inbox filter chips | `false` | Adds All / Chats / Groups / OA / Strangers filter chips above the inbox list. |
| 36 | Keep expired media | `false` | Keeps expired big files openable in chat. |
| 37 | Liquid glass tab bar | `false` | Replaces the bottom tab bar with a floating translucent liquid glass bar. |
| 38 | MicroG support | `false` | Adds microG-RE support for Google Drive backup and restore without Google Play Services. |
| 39 | Mute @All in muted groups | `false` | Blocks @All notifications in muted group chats. |
| 40 | Night Owl mode | `false` | Adds Night Owl scheduled stealth mode under Privacy settings. |
| 41 | Notification enhancements | `false` | Adds mark as read actions, filters promo notifications, enables stranger notifications, and hides call hangup toasts. |
| 42 | Open links externally | `false` | Adds a setting toggle to open external web links in your default browser instead of Zalo WebView. |
| 43 | Override disappearing messages TTL | `false` | Overrides disappearing message timer when enabled. |
| 44 | Restore DevTools menu | `false` | Restores and enables hidden developer tools options in About Zalo. |
| 45 | Restore Google Drive backup | `false` | Restores Google Drive message/media backup options and removes Drive media age limits. |
| 46 | Restore profile music | `false` | Restores Zing MP3 profile music selection instead of ZStyle. |
| 47 | Settings menu | `true` | Adds the HT Zalo Patches menu inside Zalo settings for dynamic patches. |
| 48 | Share hidden stickers | `false` | Allows sharing hidden sticker packs from sticker pack options. |
| 49 | Show exact last seen | `false` | Shows exact last seen timestamps instead of relative time. |
| 50 | Text reaction and photo sticker | `false` | Adds custom text reaction input and Send as Sticker option in photo picker and preview. |
| 51 | Theme and accent color | `false` | Adds AMOLED pure black dark mode and customizable accent color (presets, Monet, or custom hex). |
| 52 | Unlimited pinned conversations | `false` | Remove limits on pinned conversations and community creation quota. |
| 53 | Unlimited quick messages | `false` | Removes quick message count limits and intercepts local quick message sync. |
| 54 | Unlock ZCloud | `false` | Unlocks ZCloud subscription features and unlimited validity. |
| 55 | Unlock ZStyle | `false` | Unlocks ZStyle profile themes and customization. |

</details>

---

## Installation (Morphe Manager)

### Requirements

- **Morphe Manager** installed on Android.
- Stock **Zalo APK** (`arm64-v8a`, recommended versions `26.11.02` or `26.12.01`; see full range `26.09.01` – `26.12.01` in [patches-list.json](patches-list.json)).
- **microG-RE** (optional, required only if you enable `MicroG support` for Google Drive backup/restore).

### Steps

1. Download the latest `patches-x.x.x.mpp` from the [Releases](https://github.com/huutien113/ht-zalo-patches/releases) page (or build it from source below).
2. Open **Morphe Manager**, import the `.mpp` patch bundle (or add this repository's patch source).
3. Select the stock Zalo APK, keep `Bypass signature check` and `Settings menu` enabled, and pick any additional patches you want.
4. Patch and install the resulting APK.
5. Open Zalo and go to **Me -> HT Zalo Patches** to configure dynamic settings.

---

## Build from Source

### Prerequisites

- **JDK 17+**
- **Android SDK** (set `sdk.dir` in `local.properties` or `ANDROID_HOME` environment variable)

### Commands

**Windows (PowerShell):**

```powershell
.\gradlew.bat :patches:buildAndroid generatePatchesList --no-daemon --console=plain
```

**Linux / macOS:**

```bash
./gradlew :patches:buildAndroid generatePatchesList --no-daemon --console=plain
```

The compiled bundle is written to `patches/build/libs/patches-1.4.5.mpp` and patch metadata is updated in `patches-list.json`.

---

## Important Notes

- **ZCloud vs. Clone app:** Avoid enabling `Clone app` if you need ZCloud, because ZCloud servers validate the original `com.zing.zalo` package identity and keystore bindings.
- **Restart-required options:** Toggles marked as requiring a restart (such as **AMOLED dark mode**) fully take effect only after closing and relaunching Zalo.
- **Local media storage:** Call recordings, custom ringtones, and custom backgrounds are stored under the app's internal `filesDir/HTZaloPatches/` folder.

---

## Credits

- [Morphe](https://github.com/MorpheApp) — Patcher framework and tooling
- [LSPosed/AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) — Hidden API access on Android 9+

---

## Disclaimer & License

This project is provided strictly for **educational and personal research purposes**. It is not affiliated with, endorsed by, or connected to VNG Corporation or Zalo. You are responsible for how you use these patches.

Licensed under the [GNU General Public License v3.0](LICENSE).
