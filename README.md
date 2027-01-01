<p align="center"><img src="docs/assets/banner.webp" alt="ZUNO: See it. Save it. Free for Android." width="100%"></p>

<p align="center">
  <a href="https://github.com/osamabinjannat/zuno/releases/latest"><b>⬇ Download the APK</b></a> ·
  <a href="https://osamabinjannat.github.io/zuno/">Website</a> ·
  <a href="#build">Build it yourself</a>
</p>

ZUNO is a small, fast Android app for saving videos, photos and audio from **Instagram, TikTok, X, Facebook, Pinterest, Bluesky and WhatsApp Status**. YouTube, Reddit and Snapchat need a media server you run yourself (Settings › Advanced). You paste a link or share it to ZUNO, and the file lands in your gallery. It needs no account and has no ads or tracking.

<p align="center"><img src="docs/assets/demo.gif" width="760" alt="ZUNO spots a copied Instagram link, fetches the video, saves it, and shows it in the Library."></p>
<p align="center"><sub>The real app, with placeholder pictures.</sub></p>

<p align="center">
  <img src="docs/assets/screen-audio.webp" width="24%" alt="A video found by ZUNO, with Audio only selected">
  <img src="docs/assets/screen-status.webp" width="24%" alt="WhatsApp statuses, each with a save button">
  <img src="docs/assets/screen-library.webp" width="24%" alt="The Library, a grid of saved videos and photos">
</p>

## Features

| | |
|---|---|
| 🔗 **Paste or share** | Platform is detected as you paste. ZUNO offers to fetch a link you've just copied, and **Share → ZUNO** works from any app. |
| 🎚️ **Preview and quality** | Watch before saving, pick Best/1080p/720p/480p/360p (or the exact sizes X offers), and choose items from carousels. |
| 📋 **Several links at once** | Paste a list of links and ZUNO queues them all, up to three downloads at a time. |
| 🎵 **Audio only** | Keep only a video's sound, saved as an `.m4a` in `Music/ZUNO`. Uses Android's built-in tools, so it adds nothing to the app size. |
| 📥 **Background downloads** | Downloads keep going when you leave the app, and carry on from the same place after the connection drops (on sites that allow it), with a progress notification, a **Cancel all** action and a "saved" summary. |
| 💬 **WhatsApp Status** | Save statuses you've already viewed. WhatsApp and WhatsApp Business are separate and connected separately, read-only. |
| 🔔 **Update check** | ZUNO checks GitHub Releases twice a day (you can turn it off), shows what's new, and downloads and installs the update. |
| ⚡ **Save link button** | Add it to Android's pull-down menu from Settings. Copy a link anywhere, tap the button, and ZUNO fetches the post. |
| 🛟 **Report a problem** | When a save fails for a reason an update could fix, ZUNO fills in a GitHub issue for you to read and post. It sends nothing by itself. |
| 🖼️ **Library** | Gallery grid and history list, with search and filters for videos, photos and audio. Press and hold to select several files, then share or delete them together. |
| ✨ **Zuno the mascot** | A little 3D character who looks around, blinks, reacts to what you do, talks in speech bubbles, cheers when a save finishes, and spins right round if you tap it five times. |

Files are saved to `Movies/ZUNO`, `Pictures/ZUNO` and `Music/ZUNO`. The app is about 2 MB and runs on Android 8.0 (API 26) and newer.


## iPhone

There's a simpler iPhone version: a free Apple Shortcut, **Save with ZUNO**, that saves photos and videos from X, Bluesky, Pinterest and direct links from the Share menu to Photos. See [ZUNO for iPhone](https://osamabinjannat.github.io/zuno/iphone.html) for the one-tap install (once available) and the step-by-step build guide.

## How links are resolved

1. **Direct media links** (`.mp4`, `.jpg`, …) download straight away.
2. **Built-in readers** (no server needed):
   - **Instagram:** public posts, reels and carousels from the public embed page, with Instagram's web API as a fallback. Stories, highlights and private accounts need a login, so ZUNO can't save them.
   - **X:** original-size photos, videos and GIFs from public posts, from X's own embedded-post page, with every MP4 quality X offers. X answers only that page, so ZUNO opens it briefly in a browser window inside the app. X links in a list open one after another.
   - **Facebook:** public videos and reels in HD or SD, from the video files Facebook's own page lists for its player. `fb.watch` and share links work. Videos that need a login can't be saved.
   - **Pinterest:** the full-size image, or the MP4 for video pins, from the schema.org data on the public pin page. `pin.it` short links work.
   - **Bluesky:** full-size photos and the original uploaded video, through Bluesky's open AT Protocol APIs.
   - **TikTok:** public videos in the sizes TikTok lists, and photo slideshows. TikTok only answers real browsers, so ZUNO opens the post in a browser window inside the app and reads it once the page loads. If TikTok asks for a check, you complete it yourself. The window's cookies and site data are cleared when it closes. TikTok links in a list open one after another.
3. **Media server** (advanced, hidden under Settings › Advanced; most people never need it): a [cobalt](https://github.com/imputnet/cobalt)-compatible API you host yourself or are allowed to use. It adds **YouTube**, **Reddit**, **Snapchat** and the other sites cobalt supports, and is a fallback when a platform blocks direct requests.
   - ZUNO doesn't download YouTube by itself, since that means defeating YouTube's protection of its video streams. Reddit blocks apps from reading posts directly, and Snapchat only serves its pages to full web browsers.
4. **Public page data:** if a page exposes `og:video` or `og:image`, ZUNO can save that.

The built-in readers depend on each site's current page format, so they can break when a site changes. Using them may go against the platforms' terms.

## Privacy

- ZUNO has no servers of its own, no analytics and no ads.
- ZUNO never asks you to log in to any platform.
- History and settings stay on the phone and are excluded from Android backups and device transfers.
- The update check calls only `api.github.com`, and update downloads are accepted only from GitHub.

## Install

1. Download `ZUNO-x.y.z.apk` from [the latest release](https://github.com/osamabinjannat/zuno/releases/latest).
2. Open it on your phone and allow **Install unknown apps** when asked.
3. Later versions install over the top and keep your history, as long as they're signed with the same key.

## Build

Requirements: JDK 17 and the Android SDK (platform 35, build-tools 35).

```bash
# local.properties
sdk.dir=C:/path/to/Android/sdk

./gradlew assembleGithubRelease     # app/build/outputs/apk/github/release/app-github-release.apk
./gradlew assembleGithubDebug       # app/build/outputs/apk/github/debug/app-github-debug.apk
./gradlew testGithubReleaseUnitTest # unit tests
```

There are two versions. `github` is the one on GitHub Releases. `fdroid` is for [F-Droid](https://f-droid.org): it has no built-in updater and uses its own app ID, `io.github.osamabinjannat.zuno`. Its store text is in `fastlane/`, and its build recipe is in `docs/fdroid/`.

Release signing reads `keystore.properties` from the project root (git ignores it):

```
storeFile=zuno-release.jks
storePassword=…
keyAlias=zuno
keyPassword=…
```

Without that file, release builds come out unsigned.

## Website

The landing page lives in [`docs/`](docs/index.html). To publish it, open **Settings → Pages** on GitHub and choose **Deploy from a branch → `main` → `/docs`**. GitHub Pages and the in-app update check both need the repository to be public; while it's private, the update check reports that it couldn't reach GitHub.

## Project layout

```
app/src/main/java/com/zuno/app/
  ZunoApp.kt            App container (HTTP client, stores, downloader, updater)
  MainActivity.kt       Share-intent handling
  DownloadService.kt    Foreground service and notifications for downloads
  data/                 Platform detection, Extractor and per-platform readers, Downloader,
                        AudioExtractor, MediaSaver, History, Settings, Updater
  ui/                   ZunoRoot (bottom bar), theme/, components/ (Brand, Media, shared UI),
                        screens/ (Home, Status, Library, Settings, PostBrowser, update dialog)
docs/                   Website, brand art and the scripts that draw it
```

## Credits and legal

Instagram, TikTok, X, Facebook, YouTube, Pinterest, Bluesky, Reddit, Snapchat and WhatsApp icons are from [Simple Icons](https://simpleicons.org) (CC0) and only show which platform a link belongs to. The trademarks belong to their owners; ZUNO isn't affiliated with any of these platforms. The WhatsApp Business mark is drawn from the WhatsApp outline.

ZUNO doesn't get around private accounts or DRM. Only save content you own or have permission to use.

## License

ZUNO's code is released under the [MIT License](LICENSE): you can use, change and share it, including commercially, as long as you keep the copyright and license notice. The license doesn't cover the platform names and logos, which belong to their owners.
