# KatVid

An Android app built with Kotlin and Jetpack Compose (Material 3).

> The project is currently the Android Studio Compose starter template; features are still to come.

## Requirements

- Android Studio (recent version supporting AGP 9.5)
- Android SDK Platform 37 and Build-Tools 36
- JDK: the Gradle daemon runs on JDK 25, which Gradle downloads automatically if it isn't installed

| Setting      | Value               |
|--------------|---------------------|
| `minSdk`     | 24 (Android 7.0)    |
| `targetSdk`  | 37                  |
| Package      | `com.example.katvid` |

## Getting started

1. Clone the repo:
   ```sh
   git clone https://github.com/samnang95/KatVid.git
   cd KatVid
   ```
2. Open the folder in Android Studio. It creates `local.properties` with your SDK path.
   If you build from the command line only, create it yourself:
   ```properties
   sdk.dir=/path/to/Android/sdk
   ```
3. Run the app on a device or emulator from Android Studio, or use the commands below.

## Common commands

```sh
./gradlew assembleDebug          # build the debug APK (app/build/outputs/apk/debug/)
./gradlew installDebug           # build and install on a connected device
./gradlew testDebugUnitTest      # run unit tests
./gradlew connectedDebugAndroidTest  # run instrumented tests on a device/emulator
```

## Project structure

```
app/src/main/java/com/example/katvid/
├── MainActivity.kt      # entry point, hosts the Compose UI
└── ui/theme/            # Material 3 colors, typography, theme
```

Dependency versions are managed in `gradle/libs.versions.toml`.
