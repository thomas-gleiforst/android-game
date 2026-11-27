# android-game

A 2D Android game written in Kotlin with Jetpack Compose. Rendering happens on a Compose `Canvas` driven by a frame-synced game loop, so there's no engine dependency.

The current placeholder game is a simple dodger: drag to move the yellow ball and avoid the falling red blocks. The longer you survive, the faster they fall. Tap after a game over to restart.

## Project layout

- `app/src/main/java/.../game/GameState.kt`: pure game logic (no Android imports, unit tested)
- `app/src/main/java/.../game/GameScreen.kt`: game loop, input and drawing
- `app/src/main/java/.../MainActivity.kt`: entry point

## Building

Open the folder in Android Studio and press Run, or from the command line:

```sh
./gradlew testDebugUnitTest   # unit tests
./gradlew installDebug        # build and install on a connected device/emulator
```

Requires JDK 17+ and the Android SDK (compileSdk 35, minSdk 26).

Every push and pull request is built by GitHub Actions, and the debug APK is attached to the workflow run as an artifact.
