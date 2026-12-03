# AMZ Weather

A native Android weather app built with Kotlin and Jetpack Compose.

## Features
- Current conditions, feels-like temperature, humidity, wind and UV index
- 24-hour forecast and 7-day outlook
- City search and optional device location
- Animated weather presentation
- Open-Meteo forecast and geocoding APIs (no API key required for this app's non-commercial use)

## Build
Open this folder as a project in Android Studio, or run:

```bash
gradle assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Data and privacy
Weather data is fetched from Open-Meteo. Location permission is optional; the app starts with Berlin and can be used through city search without granting location access.

PostHog analytics are not active until a project token is configured. No analytics secret or OpenAI API key is embedded in the repository.
