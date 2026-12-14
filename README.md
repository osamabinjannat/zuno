# ZUNO

**Your media. Your way.**

ZUNO is a lightweight native Android app (Kotlin and Jetpack Compose) for saving media from Instagram, TikTok, X and WhatsApp Status. You don't need an account or login.

## Features
- **Paste or share a link.** ZUNO detects the platform automatically. You can also tap **Share → ZUNO** in any app.
- **Preview** the video or photos inline, pick a **quality** (Best/1080p/720p/480p/360p), and choose which items to save from carousels.
- **One-tap download** with live progress and cancel. Files go into the shared gallery:
  - Videos → `Movies/ZUNO`
  - Photos → `Pictures/ZUNO`
  - Audio → `Music/ZUNO`
- **WhatsApp Status saver.** You grant read-only access to the `.Statuses` folder once, then save photo and video statuses you've already viewed. WhatsApp and WhatsApp Business each have their own section and are connected separately.
- **Library** with a gallery grid and a history list. From there you can view, share, open with another app, copy the source link, or delete.
- Dark theme, smooth animations, about 1.5 MB release APK, Android 8.0+ (API 26).

- **Zuno, the mascot.** An animated character that reacts to what the app is doing (fetching, errors, finished downloads) and hops when tapped.

## How links are resolved
1. **Direct media URLs** (`.mp4`, `.jpg`, …) download straight away.
2. **Built-in readers, no server needed:**
   - *Instagram:* public posts, reels and carousels, read from the post's public embed page, with Instagram's public web GraphQL query as a fallback.
   - *TikTok:* public videos and photo slideshows, read from the post page's data. TikTok sometimes shows a browser check (bot protection) instead of the page. ZUNO doesn't try to get around it. It says so and suggests a media server.
   - *X (Twitter):* photos (original size), videos and GIFs from public posts, read from X's public embed data (the endpoint behind embedded tweets). Videos offer every MP4 quality X provides. Protected accounts and posts marked sensitive aren't available this way.
3. **Media server** (optional, Settings): a [cobalt](https://github.com/imputnet/cobalt)-compatible API that **you host or are authorised to use**. It's a fallback for when a platform blocks direct requests.
4. **Public page metadata.** If a page exposes `og:video`/`og:image` publicly, ZUNO can save that.

The built-in readers rely on each site's current page format and may break when it changes. They also go against the platforms' terms of use.

ZUNO doesn't get around private accounts, logins or DRM. Only download content you own or have the right to save.

## Credits
Platform icons for Instagram, TikTok, X and WhatsApp come from [Simple Icons](https://simpleicons.org) (CC0). They are used only to show which platform a link belongs to; the trademarks belong to their owners. The WhatsApp Business mark is drawn from the WhatsApp outline.

## Build
Requirements: JDK 17 and the Android SDK (platform 35, build-tools 35).

```bash
# local.properties
sdk.dir=C:/path/to/Android/sdk

./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

Release signing reads `keystore.properties` from the project root. Git ignores this file:

```
storeFile=zuno-release.jks
storePassword=…
keyAlias=zuno
keyPassword=…
```

If that file is missing, release builds fall back to the debug key.

## Project layout
```
app/src/main/java/com/zuno/app/
  ZunoApp.kt, MainActivity.kt
  data/   Platform detection, Extractor (link → media), Downloader, MediaSaver (MediaStore), History, Settings
  ui/     ZunoRoot (bottom nav), theme/, components/, screens/ (Home, Status, Library, Settings)
```
