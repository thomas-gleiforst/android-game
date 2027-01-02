# Game Lab (android-game)

A handful of small, fully offline Android game prototypes in Kotlin and Jetpack Compose. Each one draws on a Compose `Canvas` driven by a frame-synced game loop, so there's no engine dependency. There are no ads, nothing goes online unless you turn on cloud save or leaderboards, and the layout adapts to phones and tablets in either orientation.

**[Download Game Lab for Android](https://github.com/thomas-gleiforst/android-game/releases/latest/download/game-lab.apk)**. First time installing? Follow the [step-by-step guide](#install-on-a-phone-or-tablet) below.

| Game | What it is | Best score |
| --- | --- | --- |
| Hill Rider | A soft-body car on endless hills. Hold right for gas and left for brake, and use them mid-air to tilt. Pick up fuel cans and don't land on your roof. Coins from each run buy upgrades (engine, fuel tank, grip, air control), new bodies (Bubble, Pickup, Coupe, Monster) and tyres (Bouncy, Off-road, Slicks) in the garage. | metres |
| Drop & Merge | Drop numbered tiles into columns. A tile absorbs matching neighbours, doubling once for each one, and merges can chain after tiles fall. | points |
| Tiny Towers | Pick from six towers (Dart, Cannon, Frost, Zap, Beam, Mint), upgrade them twice, then choose one of two specialisations. Merge two maxed towers of the same type into a starred one (up to 5★) to free space and multiply damage. Seven enemy types arrive over the first ten waves (armoured tanks, splitters, healers, bosses), with a preview of each next wave. Mints drop coins to tap; sending a wave early pays bonus gold; 1-3× speed. | waves |
| Cascade | Falling blocks in four colours. A full row clears, and so does any group of 6+ touching blocks of one colour. After a clear, loose blocks fall one by one and can set off chain reactions. Tap to rotate, drag to move, swipe down to drop. | points |
| Overflow | Colour sorting with a twist: a pipe keeps dripping colour into the tubes, showing where the next drip lands. Tap a tube, then another, to pour its top colour onto any tube with room, whatever colour is on top. A tube filled with one colour clears for points (quick clears combo). A drip into a full tube spills and costs one of 3 lives. Pouring takes time (longer for more liquid) and locks both tubes until it ends. Drips speed up as you level, and new colours join. Every 10th level the pace eases off but a new row of tubes arrives with its own pipe; you can pour between rows. Tap the pipe to drip early for bonus points. **Overflow Zen** is its own game on the menu, with no lives and no speed-up. | points |
| Lumen | A laser shines into a grid of mirrors. Tap a mirror to turn it between / and \\ and steer the beam so it lights every crystal without touching a mine. Later boards add walls, half-mirror splitters (the beam goes straight on and bounces), bolted mirrors that don't turn, and bigger grids. Every board is built from a solution, and its par is the fewest turns that solve it: solve in par for double points. Solving adds time to the clock; the run ends when it hits zero. The clock starts on your first tap, and skipping a board costs 10 seconds. **Lumen Zen** is its own game on the menu: no clock, free skips and no end, and it counts every board you've ever solved in it. | points |
| Ricochet | Aim, then launch a stream of balls that bounce through numbered bricks. Each hit takes one off a brick and it breaks at zero. After each volley the bricks move down a row, and one that reaches the balls ends the run. Every row has an extra ball to pick up. Later rows add half bricks that bounce balls off at an angle, bombs that take out their neighbours, lasers that hit a whole row or column, and splitters. Each brick broken in one volley is worth more than the last (up to 10x), and clearing the field pays a bonus. Long volleys speed up, and you can call the balls back. | points |
| Lucky 21 | A solo card game. Each card goes into one of four lanes; a lane that adds up to exactly 21 clears for points (aces 1 or 11, faces 10), and five cards without going over clear too. Going over 21 busts the lane and costs one of 3 hearts. Jokers finish any lane, one-suit lanes score double, and every clear since your last bust raises the multiplier. Keep one card in the hold slot and see the next card coming. Getting through a deck pays a bonus and gives a heart back; from the second deck each card has a shrinking time limit, and a card left too long burns. | points |
| Word Vault | Crack a run of secret words, six guesses each. Colours show which letters are right, in the word but elsewhere, or not in it. Words start at 5 letters and grow by one every ten vaults, up to 10. Word Vault starts with 3 minutes on the clock and no keys: cracking a vault wins time, a little less each vault. **Word Vault Zen** is its own game on the menu, with no clock: a failed vault costs one of 3 keys, and cracking one in 3 guesses or fewer wins a key back. Hints show a letter but halve the points and cost 15 seconds, or a key in Zen. Tap a typed letter to change just that one. | points |
| Snug | Block fitting on an 8×8 board. Drag the three pieces you're dealt anywhere they fit; full rows and columns clear, several at once for much more, and each clear in a row raises the multiplier (up to ×10) until you place 3 pieces without one. Every deal can be placed in full in some order. Some pieces carry a gem: clear it to earn a spin (hold up to 3), and spend one to place a piece turned (tap it in the tray). Big pieces get more common as a run goes on, and it ends when nothing you have left fits. | points |
| Underline | Plan a metro by night, then watch it run by day. Before each day you see exactly who will travel: every little shape under a station is a person who wants to reach any station of that kind (homes, offices, shops, parks). Lay, move or lift track for free as long as it fits your kilometres; crossing the river costs extra. By day the trains run by themselves and people change lines where it helps. Hold a line to boost it while the battery lasts. Anyone still travelling at closing time is angry, and 30 angry people end the run. After each day pick one of three upgrades: track, a train, a line, seats, battery, a tunnel drill or free ice cream. | points |
| Dodge | Drag to dodge falling blocks, which keep getting faster. | seconds |

Best scores are stored on the device and shown on the menu and in each game.

**Main menu:** games are grouped into Arcade (real-time action), Puzzle, Word, and Board & cards. **In progress** (games with a saved run) and **New** (added in the last 14 days) fill themselves and are hidden while empty. Shortcuts at the top open the game you played last and the one you've spent the most time in on this device. Zen versions are games of their own, each with its own save, best score and tutorial.

**How to play:** every game has a short tutorial with an animated picture for each step. It opens by itself the first time you play a game, and any time from **Menu → How to play** in a game or **How to play** on the main menu.

**Sharing scores:** in any game, tap **Menu → Share best score** to send that game's best. On the main menu, **Menu → Share my best scores** sends every game's best at once (with Hill Rider's best per map). Both open the share sheet with a picture card drawn on the device plus the same scores as text, so they work in any messaging app. Nothing is uploaded.

**Cloud save and leaderboards:** optional, off by default, and only in the Google Play version. Turn on either under **Menu → Cloud save & leaderboards** on the main menu; both use Google Play Games. Cloud save keeps bests, unfinished games and the Hill Rider garage in your Google account and combines progress from several devices. Leaderboards post your best in each game. Setup and sync rules are in [play-games.md](docs/play-store/play-games.md).

**Pop-ups on the home page:** at most one each time the app is started. *What's new* shows once after a major update, with the notes of any updates you skipped combined. To announce one, add a `Release` to [`ReleaseNotes.kt`](app/src/main/java/com/thomasgleiforst/androidgame/home/ReleaseNotes.kt). In the Google Play version, a second pop-up suggests cloud save and leaderboards if both are off, from the third start on. **Remind me later** waits a week and **Never show this again** stops it. It never shows within a day of *What's new*.

**Starting over:** in any game, tap **Menu → Restart**. If a run is in progress it asks first. The score so far still counts towards your best (Hill Rider also pays out the run's coins), except in Boomtown, where only finished games count.

Leaving a game (Menu button, back gesture, or switching apps) pauses it and saves it to the device, so it survives the app being closed. The menu marks those games with **Resume**, and you tap to continue. Finished games aren't saved.

The screen stays awake while a game is open, and goes back to the phone's normal sleep timer after 5 minutes with nothing touching it, or when you leave the game.

**Moving saves:** the GitHub and Google Play versions are separate apps to Android, so neither sees the other's saves. On the main menu of the one with your progress, tap **Menu → Move or back up saves → Export saves** and pick a folder such as Downloads. Then do the same in the other app with **Import saves** and pick that file. Best scores, coins and unlocks keep the better of the two; cars and unfinished games that both have come from the file, and you see what would be replaced before importing.

**Bug reports:** tap **Menu → Report a bug** in any game or on the main menu. The app copies a text report to the clipboard, saves a screenshot to **Pictures/Game Lab** (Android 10 and newer) and opens the [bug report form](https://github.com/thomas-gleiforst/android-game/issues/new?template=bug_report.yml) in your browser with the game already filled in. Paste the report and attach the screenshot there; you need a GitHub account, and issues are public. The report holds the game's save (enough to restore that exact moment), best scores, the Hill Rider garage, app version, device, recent app events, the last crash if there was one, and the app's own system log. Only the game's name goes into the link, and nothing else is sent unless you submit it. Without a browser, the share sheet opens instead.

## Install on a phone or tablet

You need an Android phone or tablet running Android 8.0 or newer. The game is free, has no ads, and works offline once it's installed. It takes about two minutes.

### First-time install

1. **Download the game.** On the phone or tablet, open this link in your web browser (Chrome is fine):

   **[Download Game Lab](https://github.com/thomas-gleiforst/android-game/releases/latest/download/game-lab.apk)**

   https://github.com/thomas-gleiforst/android-game/releases/latest/download/game-lab.apk

   If the browser warns that "this type of file can harm your device", tap **Download anyway**. That warning appears for every app that doesn't come from the Play Store.

2. **Open the downloaded file.** When the download finishes, tap **Open** in the message at the bottom of the screen. If you missed it, pull down the notification bar and tap **game-lab.apk**, or open the **Files** (or **Downloads**) app and tap it there.

3. **Allow your browser to install apps (only the first time).** Android will say something like *"For your security, your phone is not allowed to install unknown apps from this source."*
   - Tap **Settings**.
   - Turn on **Allow from this source**.
   - Tap the back arrow to return to the installer.

   On some phones (Samsung, Xiaomi and others) the wording is slightly different, such as **Install unknown apps**, but it is the same switch. You only allow the browser you used, and you can turn it off again afterwards in **Settings → Apps → (your browser) → Install unknown apps**.

4. **Install.** Tap **Install**. If Google Play Protect shows a box saying it doesn't recognise the app, tap **More details → Install anyway**. (It says this because the game isn't from the Play Store, not because anything is wrong with it.)

5. **Play.** Tap **Open**, or find **Game Lab** in your app list and drag it to your home screen.

### Updating to a new version

Open the same [download link](https://github.com/thomas-gleiforst/android-game/releases/latest/download/game-lab.apk) again, open the file, and tap **Update**. You won't need to change any settings this time. Your best scores, saved games and Hill Rider garage are kept.

Don't uninstall the old version first: uninstalling deletes your scores and saves.

### If something goes wrong

- **"App not installed" or "conflicts with an existing package":** this only happens if a copy of Game Lab was installed some other way (for example straight from Android Studio). Uninstall that copy, then install again from the link. This removes that copy's scores.
- **Nothing happens when you tap the file:** open the **Files** app, go to **Downloads**, and tap **game-lab.apk** from there.
- **"There was a problem parsing the package":** the download didn't finish, or the phone runs an Android version older than 8.0. Delete the file and download it again.

### For developers: test builds

Every merge to `main` publishes a fresh `game-lab.apk` to the [latest release](../../releases/latest). Each open pull request also gets a test build at `releases/download/pr-<number>/game-lab.apk`, which is removed when the PR closes.

CI builds are always signed with the same key (`app/debug.keystore`, a debug-only key with no secrets), so newer builds install over older ones and your best scores are kept.

## Project layout

- `Game.kt`, `Category.kt`, `MenuScreen.kt`: the list of games, their categories and the main menu
- `common/`: game loop, menu frame and high scores
- `tutorial/`: the tutorial screen and each game's steps
- `<game>/…State.kt` or `MergeBoard.kt`: pure game logic with no Android imports, unit tested
- `<game>/…Screen.kt`: input and drawing

## Building

Open the folder in Android Studio and press Run, or from the command line:

```sh
./gradlew testDebugUnitTest   # unit tests
./gradlew installDebug        # build and install on a connected device/emulator
```

You need JDK 17+ and the Android SDK (compileSdk 36, minSdk 26).

## Google Play release

On Google Play the app is **Game Labs**, package `com.gleiforst.gamelab`. Test builds (the APK links above) keep their old package `com.thomasgleiforst.androidgame` and the name "Game Lab", so they install next to the Play version instead of replacing it.

Every CI build also makes `game-labs.aab` (the bundle to upload to Play) and `game-labs-release.apk` (the same shrunk release build, to check on a phone), attached to the latest release and to each PR's test build. The version code is the CI run number, so each upload is higher than the last.

They're signed with the Play **upload key**, which is never committed. CI reads it from two repository secrets (**Settings → Secrets and variables → Actions → New repository secret**):

| Secret | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | the upload keystore (`.jks`, key alias `upload`) as one line of base64: `base64 -w0 upload.jks` |
| `RELEASE_KEYSTORE_PASSWORD` | its password (the store and key share it) |

Without them, the release build still runs but stays unsigned and isn't published. Keep a backup of the keystore and password somewhere safe (a password manager). If it's ever lost, Play App Signing lets you request a new upload key in Play Console.

The **Upload to Google Play** workflow sends that bundle to a Play track when it's started by hand; see [`docs/play-store/uploading.md`](docs/play-store/uploading.md).

Store listing text, the 512×512 icon, the feature graphic, the Data safety and content rating answers are in [`docs/play-store/`](docs/play-store/listing.md), and the privacy policy in [`docs/privacy-policy.html`](docs/privacy-policy.html). The **Play screenshots** workflow (Actions tab → Run workflow) plays a few games on phone and tablet emulators and publishes the screenshots to the `play-screenshots-phone` and `play-screenshots-tablet` releases.
