# Arrow Puzzle 2026

Offline Android puzzle game built with Java and a custom Canvas board. Tap an arrow with a clear exit. Blocked arrows collide and return to their original position. Classic includes 500 deterministic levels with showcase and boss puzzles. Daily Challenge, Zen, Time Attack, and Endless are available under Play.

Progress, stars, best times, coins, power-ups, daily rewards, and settings are stored on the device. Existing unlocked levels carry over. The app uses vibration for optional collision feedback.

## Build

Open the project in Android Studio with JDK 17 and Android SDK 36. The app supports API 24 and up and retains the package name `com.paddy.arrowescape`.

```powershell
.\gradlew.bat :app:assembleDebug
```
