# AI Video Gen (Android)

A small Android app, built with Kotlin + Jetpack Compose, that:

1. Lets you pick an image from your gallery
2. Lets you type a text prompt describing how the video should move/look
3. Sends both to an AI image-to-video API
4. Polls until the video is ready, downloads it, plays it in-app
5. Lets you save the result to your Movies folder

## How it generates videos

There's no on-device AI model doing this — image-to-video generation
needs a large cloud model. The app is wired up to call **Runway ML's**
`image_to_video` API (`api.dev.runwayml.com`). You'll need your own API
key from https://dev.runwayml.com (paid, usage-based).

**The API field names/endpoints for these services change fairly often.**
Before relying on this, check Runway's current docs and compare against
`app/src/main/java/com/example/aivideogen/network/ApiModels.kt` and
`VideoGenRepository.kt`. If something has changed, you mainly need to
update:

- `BASE_URL` and `API_VERSION` in `VideoGenRepository.kt`
- the field names in `ImageToVideoRequest` / `TaskStatusResponse`

### Using a different provider

Want to use Luma, Kling, Pika, Google Veo (via Vertex AI), or your own
backend instead? The networking is isolated in the `network` package —
swap out `BASE_URL`, the request/response data classes, and the headers
in `VideoGenRepository.kt`. Everything else (UI, image picking, polling
loop, saving to gallery) stays the same.

## Easiest way to get an installable APK (no install needed)

This project includes a GitHub Actions workflow
(`.github/workflows/build.yml`) that automatically compiles a debug APK
for you in the cloud:

1. Create a new repository on https://github.com (any name, can be
   private)
2. Upload/push the contents of this folder to that repo
3. Go to the repo's **Actions** tab — a "Build APK" run will start
   automatically
4. When it finishes (a few minutes), open the run and download the
   **app-debug-apk** artifact — it's a zip containing `app-debug.apk`
5. Transfer `app-debug.apk` to your Android phone (e.g. via Google
   Drive, email, or USB) and tap it to install
   - You may need to enable "Install unknown apps" for the app you used
     to open the file (Settings → Apps → Special access)

This APK is unsigned/debug, which is fine for installing on your own
device, but can't be published to the Play Store as-is.

## Building it yourself with Android Studio

1. Install **Android Studio** (free): https://developer.android.com/studio
2. Open this folder (`AIVideoGen/`) as a project — Android Studio will
   detect it as a Gradle project and download the Gradle wrapper + SDKs
   automatically the first time you open it.
3. Let Gradle sync finish (bottom status bar).
4. To run on a device/emulator: click the green ▶ Run button.
5. To build a release APK:
   - `Build` → `Generate Signed Bundle / APK` → `APK`
   - Create or select a signing key, choose `release`
   - The APK will appear under `app/release/`

   Or for a quick unsigned debug APK from the terminal (after opening
   once in Android Studio so the Gradle wrapper exists):

   ```
   ./gradlew assembleDebug
   ```

   The APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

## Using the app

1. Launch the app
2. Paste your API key (e.g. Runway ML key) into the "API Key" field
3. Tap "Pick an Image" and choose a photo
4. Type a prompt describing the motion/style you want
5. Tap "Generate Video" and wait — generation typically takes 30–120
   seconds
6. Preview the result, then "Save to Gallery" if you like it

## Notes / things you may want to add

- The API key is currently kept only in memory (cleared when the app is
  closed). For convenience you could persist it with
  `EncryptedSharedPreferences`.
- There's no input validation on image size — very large photos will be
  base64-encoded and sent as-is. You may want to downscale images first
  for faster uploads.
- Error handling is basic — network errors and API errors are shown in a
  dialog with the raw message.
- minSdk is 26 (Android 8.0+).
