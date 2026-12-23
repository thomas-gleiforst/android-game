# Uploading to Google Play

The **Upload to Google Play** workflow sends the newest `game-labs.aab` to Play. It never runs by itself: someone starts it, and an upload has to name the version code that was agreed.

## One-time setup

1. **First bundle, by hand.** Google's API only works for an app that already has a bundle. In Play Console, create a release under **Test and release → Testing** and upload [game-labs.aab](https://github.com/thomas-gleiforst/android-game/releases/latest/download/game-labs.aab).
2. **Connect Google.** In [Cloud Shell](https://shell.cloud.google.com), run [`scripts/play-connect.sh`](../../scripts/play-connect.sh). It prints a project number, which goes in `PROJECT_NUMBER` in `.github/workflows/play-upload.yml`, and an email address.
3. **Invite that email** in Play Console under **Users and permissions → Invite new users**. Add the app Game Labs under **App permissions** with **Release apps to testing tracks**. Leave the production permission off until the app has production access.

There is no key to store. Google accepts the sign-in only from this workflow on this repo's `main` branch. To disconnect, remove that user in Play Console.

## Each release

Actions tab → **Upload to Google Play** → Run workflow:

- **check** lists what's on each track and changes nothing.
- **upload** releases the bundle from the latest release to the chosen track. `alpha` is the API's name for closed testing. It stops if the bundle isn't the version code given, and if Google is already reviewing changes.

Until Google has approved the app's first release, an upload arrives as a draft to finish in Play Console.

Store listing, screenshots, Data safety and the other App content answers are still changed in Play Console ([listing.md](listing.md)).
