# Edge Control

A fresh Android edge-control app built with Kotlin and Jetpack Compose.

## Features
- Independent left and right invisible edge triggers
- Configurable hold delay, trigger width and trigger height
- Separate radial wheels for each edge
- Volume, brightness, mute, media, notification and quick settings actions
- Glass-inspired settings UI and selectable themes
- Accessibility service for Android notification and quick-settings global actions

## Build
Open with Android Studio or run:
`gradle assembleDebug`

The APK is uploaded by the GitHub Actions workflow as the `Edge-Control-APK` artifact.

## Permissions
Overlay permission is required for edge triggers. Accessibility permission is required for notification shade, quick settings, recents and power dialog actions. Write Settings permission is required for changing system brightness.
