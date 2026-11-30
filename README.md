# Game Lab (android-game)

A handful of small, fully offline Android game prototypes in Kotlin and Jetpack Compose. Each one draws on a Compose `Canvas` driven by a frame-synced game loop, so there's no engine dependency. The app has no internet permission and no ads, and the layout adapts to phones and tablets in either orientation.

| Game | What it is | Best score |
| --- | --- | --- |
| Hill Rider | A soft-body car on endless hills. Hold right for gas and left for brake, and use them mid-air to tilt. Pick up fuel cans and don't land on your roof. Coins from each run buy upgrades (engine, fuel tank, grip, air control), new bodies (Bubble, Pickup, Coupe, Monster) and tyres (Bouncy, Off-road, Slicks) in the garage. | metres |
| Drop & Merge | Drop numbered tiles into columns. A tile absorbs matching neighbours, doubling once for each one, and merges can chain after tiles fall. | points |
| Tiny Towers | Pick from six towers (Dart, Cannon, Frost, Zap, Beam, Mint), upgrade them twice, then choose one of two specialisations. Merge two maxed towers of the same type into a starred one (up to 5★) to free space and multiply damage. Seven enemy types arrive over the first ten waves (armoured tanks, splitters, healers, bosses), with a preview of each next wave. Mints drop coins to tap; sending a wave early pays bonus gold; 1-3× speed. | waves |
| Cascade | Falling blocks in four colours. A full row clears, and so does any group of 6+ touching blocks of one colour. After a clear, loose blocks fall one by one and can set off chain reactions. Tap to rotate, drag to move, swipe down to drop. | points |
| Dodge | Drag to dodge falling blocks, which keep getting faster. | seconds |

Best scores are stored on the device and shown on the menu and in each game.

Leaving a game (Menu button, back gesture, or switching apps) pauses it and saves it to the device, so it survives the app being closed. The menu marks those games with **Resume**, and you tap to continue. Finished games aren't saved.

The screen stays awake while a game is open, and goes back to the phone's normal sleep timer after 5 minutes with nothing touching it, or when you leave the game.

**Bug reports:** in any game, tap **Menu → Report a bug**. It takes a screenshot, pauses the game, copies a text report to the clipboard and opens the share sheet with the screenshot and a `.txt` file attached. The report holds the game's save (enough to restore that exact moment), best scores, the Hill Rider garage, app version, device, recent app events, the last crash if there was one, and the app's own system log. Nothing is sent anywhere unless you pick an app to share it with.

## Install on a phone or tablet

Every merge to `main` publishes a fresh `game-lab.apk` to the [latest release](../../releases/latest) (direct link: `releases/latest/download/game-lab.apk`). Each open pull request also gets a test build at `releases/download/pr-<number>/game-lab.apk`, which is removed when the PR closes. Open that page on the device while signed in to GitHub, download the APK, and open it. Android will ask you once to allow installs from your browser.

CI builds are always signed with the same key (`app/debug.keystore`, a debug-only key with no secrets), so newer builds install over older ones and your best scores are kept.

## Project layout

- `common/`: game loop, menu frame and high scores
- `<game>/…State.kt` or `MergeBoard.kt`: pure game logic with no Android imports, unit tested
- `<game>/…Screen.kt`: input and drawing

## Building

Open the folder in Android Studio and press Run, or from the command line:

```sh
./gradlew testDebugUnitTest   # unit tests
./gradlew installDebug        # build and install on a connected device/emulator
```

You need JDK 17+ and the Android SDK (compileSdk 35, minSdk 26).
