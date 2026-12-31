# StudyGPT AI — Android starter project

A login-free Android subtitle/study utility. This is a first MVP, not a finished replacement for NoteGPT.

## Included in this MVP
- Paste a YouTube URL and request its transcript from a third-party, no-key endpoint.
- Import subtitle/text files using Android's file picker.
- Parse SRT-style cue blocks and preserve cue timestamps during translation.
- Translate subtitle segments in parallel (up to 3 concurrent requests).
- Export translated subtitles as `.srt`.
- Basic extractive summary, study notes and revision prompts.

## Important limitations
- **This workspace did not have the Android SDK/Gradle installed, so no installable APK was compiled or tested here.** Open this project in Android Studio to build the APK.
- YouTube transcript retrieval uses a third-party community service (`transcribeyoutube.com`), not an official YouTube API. It can be rate-limited, changed, or unavailable. Videos without accessible captions may fail.
- Translation uses MyMemory's free anonymous endpoint. Its published anonymous limit is 5,000 characters/day. It is not unlimited, and translation quality varies by language and subject.
- Parallel requests can reduce waiting time, but do not increase the provider's daily quota; aggressive requests may be throttled.
- Summary/notes/questions in this MVP are extractive text utilities, **not generative AI**.
- The app sends the supplied video URL/subtitle text to third-party services when those features are used. Do not submit private or sensitive material.
- The app does not download video or bypass private/restricted content.

## Build an APK
1. Install Android Studio (current stable) and its Android SDK (API 35).
2. Extract this folder.
3. In Android Studio choose **Open** and select this `StudyGPTAI` folder.
4. Allow Gradle sync and install the required Android SDK/build tools if prompted.
5. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. The debug APK is normally created at `app/build/outputs/apk/debug/app-debug.apk`.

For a release APK, use **Build > Generate Signed Bundle / APK** and create your own signing key. Keep that key private.

## Language codes
Enter standard language codes such as `en`, `ur`, `hi`, `ar`, `fr`, `es`, `de`, `zh`, `ja`, `tr`.

## Project
- Package: `com.studygpt.ai`
- Minimum Android: 7.0 (API 24)
- Target SDK: 35
- UI: Kotlin + Jetpack Compose
