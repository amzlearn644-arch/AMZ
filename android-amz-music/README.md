# AMZ Music

A native Android music player made with Kotlin, Jetpack Compose and AndroidX Media3.

## Included features

- Local music library scanning with Android's MediaStore audio index.
- Songs, albums, artists, folders, favorites and recently played views.
- Search across track, artist, album and folder names.
- Sort by title, artist, recently added and duration.
- Full playback queue with next/previous, add-to-queue and play-next actions.
- Play, pause, seek, shuffle, repeat-all and repeat-one.
- Background playback through Media3 MediaSessionService.
- System media notification, lock-screen metadata and headset/Bluetooth media controls.
- Audio focus handling and pause-on-headphone-disconnect behavior.
- Playback speed presets.
- Android audio effects equalizer presets and bass boost when supported by the device.
- Sleep timer.
- Local playlists, favorites and recent-play history.
- Album artwork where embedded MediaStore artwork is available.
- Optional synced .LRC lyrics import, associated with the current song.
- Play a single audio file through Android's document picker.
- English and Persian language toggle with RTL layout.
- Dark and light themes.
- Offline-first design. No account, analytics, tracking or external music API.
- App credit: **Made by Amin**.

## Playback architecture

Playback runs in a Media3 `MediaSessionService`, separate from the activity, so audio can continue while the screen is off or another app is open. ExoPlayer handles audio focus, audio becoming noisy, queue playback and media session commands.

## Android permissions

- Android 13 and newer: `READ_MEDIA_AUDIO`.
- Android 12 and older: `READ_EXTERNAL_STORAGE`.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` for persistent media playback.
- `WAKE_LOCK` for reliable ongoing playback.

AMZ Music only scans local audio after the user grants the audio-library permission. Single-file playback uses Android's Storage Access Framework picker.

## Build

Open `android-amz-music` in Android Studio or run:

```bash
gradle assembleDebug --no-daemon
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

The `Build AMZ Music APK` GitHub Actions workflow also builds a debug APK for this branch and uploads it as an artifact.
