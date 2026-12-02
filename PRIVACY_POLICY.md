# Privacy Policy for Stencil Artist

Effective Date: December 2, 2026

Stencil Artist ("the App") turns images into stencil layers. It has an Android app and a web app. The
developer runs no server for the App and receives no data from it. The App does, however, contact a few
third-party services, described below. This policy is written from the App's source code; where something
could not be verified, it says so.

## 1. Your images and stencils stay on your device
- Background removal, colour separation, depth lighting, 3D preview and every export run on your device
  (on the web, in your browser). The App never uploads your photos or stencils.
- Your current work is saved locally so it survives a restart: in app-private storage on Android, and in
  your browser's IndexedDB on the web. Settings and the barcodes you teach the App are kept in Android
  SharedPreferences or the browser's localStorage.
- There is no account, no analytics or advertising SDK, and no tracking in the App.

## 2. Network connections the App makes
1. **Depth model download (Hugging Face).** The first time you use depth lighting, the App downloads a
   depth model (about 27 MB, Depth Anything V2 Small, a pinned revision) from `huggingface.co`; the
   download may be redirected to a Hugging Face content-delivery host. Hugging Face and its network
   providers can see your IP address and that request, under their own privacy policy. The App checks the
   file's SHA-256 before using it. No image data is sent. The model is then kept on the device (Android) or
   in the browser cache (web).
2. **Update check (Android builds installed outside Google Play).** On launch, the App uses the
   `aznavrail-updates` library, which, by inspection of the compiled library, requests GitHub's public
   release API (`api.github.com/repos/HereLiesAz/stencil-artist/releases/latest`) to see whether a newer
   version exists. GitHub can see your IP address and that request. We could not verify from its code
   what other headers it sends. Builds installed from Google Play do not run this check; the library
   also contains a Google Play update source, whose behaviour we could not verify.
3. **Fallback font (web app).** When a page needs a symbol the bundled font lacks, the Compose web runtime
   fetches a fallback font file from Google Fonts (`fonts.gstatic.com`), which can see your IP address
   and that request, under Google's policy. No image data is sent.
4. **The web app's host.** The web app is loaded from its host (for example GitHub Pages), which sees
   ordinary web-server request data such as your IP address, under that host's policy. A service worker
   caches the app and models in your browser for offline use.

## 3. Camera (barcode scanning)
- The camera is used only after you tap to scan a spray-can barcode, and only while scanning. The
  Android app asks for camera permission at that point; a browser asks the same way. Frames are decoded
  on your device and are not saved or sent by the App. You can type a barcode instead.
- **Android:** decoding uses Google ML Kit's bundled barcode model (not the Google Play services
  version), so it works offline and processes frames on the device. ML Kit's common library contains an
  event-transport component (Firebase data-transport classes), and Google's ML Kit documentation says
  the SDK may send usage and performance data to Google. We have not verified at run time whether or
  what this build sends; treat that as possible and see Google's ML Kit terms and privacy
  documentation.
- **Web:** the browser's own `BarcodeDetector` is used where available; otherwise a bundled copy of
  zxing-wasm decodes frames locally. Neither is sent anywhere by the App.

## 4. Files and permissions
- You choose photos with the system picker, and export through the system share or save dialogs. The App
  does not request broad storage access.
- Android permissions: Internet (for the downloads above) and Camera (optional, for scanning).

## 5. Android backup
Android may back up app data to your Google account or transfer it to a new device. The App excludes the
downloaded depth model and your saved workspace (photos and stencils) from backup and device transfer.
The small SharedPreferences file (settings and taught barcodes) may be backed up under Google's backup
terms.

## 6. Third-party software
The App contains no advertisements and no analytics SDK. Third-party components and their licences are
listed in the repository's `NOTICE` file and in the App's Licences screen. The App is source available,
all rights reserved (see `LICENSE`).

## 7. Children
The App does not knowingly collect any personal information from anyone, including children.

## 8. Changes
We will update this policy and its date if the App's behaviour changes.

## 9. Contact
- Email: hereliesaz@gmail.com
- Repository: https://github.com/HereLiesAz/stencil-artist
