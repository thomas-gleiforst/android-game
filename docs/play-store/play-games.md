# Cloud save and leaderboards (Google Play Games Services)

Both are opt-in. Google's SDK signs in as soon as it starts, so the app doesn't start it until the player turns on cloud save or leaderboards. The SDK also adds a provider that contacts Play Games on every app start; `AndroidManifest.xml` removes it. After updating the SDK, check that the merged manifest has no new one. Starting the SDK late has a catch: it only learns which screen is showing when one opens, and without that it can't show Google's sign-in. So the first time a switch is turned on, `PlayGamesLink` starts the SDK, reopens the app's screen and then signs in. While `game_services_project_id` in `app/src/main/res/values/play_games.xml` is `0`, the feature is hidden. Test builds (`game-lab.apk`) never show it, because Google ties sign-in to the Play package name and signing key.

## One-time setup

1. **Turn on two APIs** in Google Cloud project `game-labs-play-7f3k2`: [Play Game Services](https://console.cloud.google.com/apis/library/games.googleapis.com?project=game-labs-play-7f3k2) and [Play Game Services Publishing](https://console.cloud.google.com/apis/library/gamesconfiguration.googleapis.com?project=game-labs-play-7f3k2).
2. **Create the Play Games project.** Play Console → Game Labs → **Grow users → Play Games Services → Setup and management → Configuration**. Choose **Yes, my game already uses Google APIs**, pick `game-labs-play-7f3k2` and click **Use**. The number shown under the game's name is the project ID.
3. **Consent screen.** On the same page, **Configure** opens Google Cloud. App name `Game Labs`, support and developer email `labs@gleiforst.com`, audience **External**, scopes `games` and `games_lite`. Then on [Branding](https://console.cloud.google.com/auth/branding?project=game-labs-play-7f3k2), which has to be complete before the app can be published:
   - Authorized domain (add this first): `gleiforst.com`
   - Home page: `https://www.gleiforst.com/game-labs/` (Google wants a page about the app that links to its privacy policy)
   - Privacy policy: `https://www.gleiforst.com/game-labs/privacy-policy.html`
   - Terms of service and logo: leave blank

   Save, then choose **Publish app** on [Audience](https://console.cloud.google.com/auth/audience?project=game-labs-play-7f3k2) and check that it says **In production**. While it says Testing, only accounts on Google Cloud's own test user list can sign in, and Play Console testers aren't on it. These scopes need no Google review.
4. **Credentials, one for each signing key.** Google Play signs new apps with three keys: one for Android 16 and older, and two for Android 17 and newer. Sign-in fails with `STATUS_APP_MISCONFIGURED` on phones whose key has no credential. The SHA-1 of each is in the **App signing key** section of Play Console's app signing page (**Protected with Play → Play Store protection → Manage Play app signing**); the upload key isn't one of them. For each SHA-1: **Add credential → Android → Create OAuth client**, type **Android**, package `com.gleiforst.gamelab`, then back in Play Console pick it and **Save changes**. Credentials added after the Play Games project was published have to be published too (step 8).
5. **Saved Games.** **Edit properties → Saved Games → On → Save**. It can take 24 hours to start working.
6. **Testers.** Under **Play Games Services → Setup and management → Testers**, use **Add testers** to add the Google account on your own phone (owning the app isn't enough), then **Release tracks → Add tracks** and pick closed testing. Until the Play Games project is published, only testers can sign in, and a new tester can take a couple of hours to work.
7. **Leaderboards.** Under **Users and permissions**, give `play-upload@game-labs-play-7f3k2.iam.gserviceaccount.com` the permission **Edit Google Play Games Services projects**. Put the project ID in `play_games.xml`, merge, run the **Upload to Google Play** workflow with **leaderboards**, and paste the IDs it prints into `Leaderboards.kt`.
8. **Publish** under **Play Games Services → Setup and management → Publishing** before the app goes to production. It asks for a description, icon and feature graphic; reuse the ones in [listing.md](listing.md).

## When sign-in fails

Google's SDK only says "not signed in", so `SignInLog.kt` adds more to **Recent events** in bug reports: the versions of the Play Games app and Play services, whether Google's sign-in screen opened, how long it stayed open and the code it closed with, and what Play services answered before and after that screen. If it closes by itself within a second or two, check steps 3, 4 and 6 first. The report also lists the SHA-1 of the keys that install is signed with; each needs a credential from step 4. `SignInLog.kt` uses names inside the SDK, so check that it still works after updating the SDK.

If sign-in works but cloud save says it couldn't reach the cloud save, look for **Cloud save error** or **Cloud save upload error** in the same place. Turning on Saved Games (step 5) can take 24 hours to start working.

## How syncing works

`CloudSave.kt` holds the merge rules and `PlayGamesLink.kt` talks to Google. A sync runs when the app opens, when you return to the main menu and when you leave the app. Downloaded progress is only put in place on the main menu, never during a game. New saved data is picked up by itself if it's in the `high_scores`, `hill_rider_garage`, `tutorials` or `saved_games` preferences; anything that can go down as well as up (like coins) needs a rule in `CloudSave.merge`. The menu's play times (`play_stats`) stay on the device on purpose.

Zen versions used to share a saved run with their game. `SplitModes.kt` moves such runs to the right game whenever an older save is read.

If two devices both play offline after their last sync, their wallets can't be told apart, so the larger one is kept rather than the sum.

Importing a save file from another device that also uses cloud save, before that device has synced, can count its newest coins twice.

A new game needs an entry in `Leaderboards.kt` and `leaderboards.json`, then the workflow's **leaderboards** action again.
