# Dodge

An Android reflex game controlled by the phone's motion sensors.

## Controls
- Tilt the phone left or right to move into the safe opening.
- Tilt the top edge forward to duck.
- Tap the screen to start or recalibrate.

## Build
Open this project in Android Studio, or run:

```bash
gradle assembleDebug
```

The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## Game
The 28-wall gauntlet has four speed phases, moving walls, lives, score, streak multipliers, and a locally saved high score. Motion data is processed on-device. No camera or network permission is used.
