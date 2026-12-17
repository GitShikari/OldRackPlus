# Old Rack Plus

Old Rack Plus is a comic and ebook reader for Android 8.0 and newer. It uses a Gingerbread-style interface and keeps your library on the device.

## Build from the command line

Install JDK 21 and Android SDK Platform 36 with Build Tools 36.0.0. Set `ANDROID_HOME` to the SDK directory or set `sdk.dir` in a local `local.properties` file. The first build downloads Gradle and dependencies.

On Windows, run the following in PowerShell from the repository root.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

On Linux or macOS, run the following command.

```sh
./gradlew testDebugUnitTest assembleDebug
```

Find the debug APK under `build/outputs/apk/debug/`. GitHub Actions also runs the tests and uploads the debug APK as a workflow artifact on pushes and pull requests.

Android requires the same signing certificate for in-place updates. A fresh debug build may have a different certificate from an installed copy. Export any books you need before uninstalling an older build. Uninstalling deletes local books and reading progress.

## Use the app

- **Read Comics** imports files or turns a folder of images into one CBZ. You can also share a file into Plus from the original Old Rack app.
- **Download Comics** shows the Grand Comics Database publisher catalog in release order. Selecting a title opens a search on Library Genesis. The Domain button changes the search provider. Only download files you are authorized to obtain.
- **Downloads** shows the queue and saved files. Tap an active transfer for progress or cancellation. Tap a saved file to read, share or delete it. Deleting a book removes it from the library too.

Swipe to turn pages. Double-tap to zoom at a particular spot, pinch to adjust and drag to pan. Tap once to toggle controls. Comics remember the last page and EPUB books remember the chapter.

## Formats

| Format | Support |
| --- | --- |
| PDF, CBZ/ZIP, CB7/7Z, CBT/TAR | Built-in page reader |
| CBR/RAR | Junrar for compatible unencrypted legacy RAR archives. RAR5 requires an external reader |
| JPEG, PNG, WebP, BMP, GIF, HEIC, AVIF | Device image decoders. Animated files display a still |
| EPUB | Chapter navigation in reading order |
| TXT, HTML, FB2 | Offline text and basic formatting |
| MOBI, AZW3 | Basic unencrypted PalmDOC text |
| DjVu | External reader required |

The app checks file contents when importing. The file limit is 1 GiB. Opening 7Z and TAR books requires temporary storage for conversion. Each entry is limited to 64 MiB and the total expanded content to 1 GiB.

## Downloads and privacy

Catalog browsing and title searches contact third-party websites. Use trusted search hosts. Changes to website layouts, browser challenges and expiring links can interrupt downloads. Local import works independently of these sites.

Allow notifications to follow foreground transfers while using other apps. Downloads retry after connection failures and resume when the server provides the required range and version information. Force-stopping the app or rebooting can discard active jobs.

## Tests

The JUnit suite in `src/test` runs the checks in `tests/` for page ordering, format detection, Kindle text, sharing rules and interrupted transfers. Device testing is still needed for WebView navigation, gestures, notification behavior and external readers.
