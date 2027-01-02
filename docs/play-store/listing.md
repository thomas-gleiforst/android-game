# Game Labs: Google Play listing

Everything to paste into Play Console for **Game Labs** (`com.gleiforst.gamelab`).

## Files

| What | File | Play's rule |
| --- | --- | --- |
| App bundle | `game-labs.aab` from the [latest release](../../../../releases/latest) (built by CI, signed with the upload key) | .aab, higher version code each upload |
| App icon | [icon-512.png](icon-512.png) | 512×512 PNG, 32-bit |
| Feature graphic | [feature-graphic-1024x500.png](feature-graphic-1024x500.png) | 1024×500 PNG/JPEG, no transparency |
| Phone screenshots | `play-screenshots-phone` release (run the **Play screenshots** workflow) | 2–8 images, 1080×1920 |
| Tablet screenshots (optional) | `play-screenshots-tablet` release | 7" and 10" tablet slots |
| Privacy policy | https://www.gleiforst.com/game-labs/privacy-policy.html | Public web page |

## Store listing

**App name** (30 max): `Game Labs`

**Short description** (80 max):

> Quick offline games: physics driving, puzzles, cards, words and tower defense.

**Full description** (4000 max):

> Game Labs is a pocket collection of quick, original games that all run offline. No ads, no account and no internet needed, so it's perfect for flights, commutes and waiting rooms.
>
> WHAT'S INSIDE
> • Hill Rider: drive a bouncy car over endless hills, collect coins and build your own car part by part on a grid.
> • Tiny Towers: tower defense with six towers, upgrade paths and specialisations against tanks, splitters, healers and bosses. Merge maxed towers into starred giants.
> • Drop & Merge: drop numbered tiles into columns, merge matching neighbours and set off chains.
> • Cascade: falling coloured blocks. Clear rows or groups of six, then watch loose blocks tumble into chain reactions.
> • Overflow: sort colours into tubes while a pipe keeps dripping. Never let a drip land in a full tube.
> • Lumen: turn mirrors to steer a laser through every crystal and around the mines.
> • Ricochet: launch a stream of balls through numbered bricks, with bombs, lasers and angled bricks to bounce off.
> • Shortcut: drivers cut across the grass wherever they like. Pave the tracks they wear and keep a growing town moving.
> • Boomtown: buy up a little town against 1 to 3 AI rivals, charge rent and haggle for the lots you need.
> • Lucky 21: a solo card game. Hit exactly 21 in four lanes, chain clears for bigger multipliers and beat the clock.
> • Word Vault: crack secret words one vault after another. They grow as you go. Race the clock in Timed or take your time in Zen.
> • Word Alchemy: turn one word into another, one real word at a time.
> • Snug: fit pieces onto the board to fill rows and columns. Every deal can be placed if you find the order.
> • Dodge: drag to dodge falling blocks that keep getting faster.
>
> MADE FOR QUICK BREAKS
> • Every game has a short animated tutorial, so you can start playing straight away.
> • Every game pauses and saves when you leave, so you can pick up later.
> • Each game has a "bot score to beat" and keeps your best score.
> • Share a picture of your best scores with friends through any messaging app.
> • Optional cloud save and leaderboards through Google Play Games. Both are off until you turn them on.
> • Works on phones and tablets, in portrait or landscape.
>
> PRIVATE BY DESIGN
> Game Labs has no ads and no in-app purchases. Your scores and saves stay on your device unless you choose to turn on cloud save or leaderboards.

**Category:** Game → Casual (Puzzle also fits)
**Tags:** Casual, Puzzle, Arcade, Card, Word, Strategy, Offline
**Contact email:** labs@gleiforst.com
**Website:** https://www.gleiforst.com/game-labs/
**Privacy policy URL:** https://www.gleiforst.com/game-labs/privacy-policy.html

## App content answers

- **Privacy policy:** the URL of the public policy page.
- **Ads:** No, the app doesn't contain ads.
- **App access:** All functionality is available without special access. Cloud save and leaderboards are optional and use the reviewer's own Google account.
- **Content rating (IARC questionnaire):** category *Game*. Answer No to violence, fear, sexuality, language, controlled substances, gambling with real money, user interaction/chat and sharing location. Leaderboards only show names and scores, with no way to message anyone, so user interaction stays No. Boomtown and Lucky 21 use dice and cards but no real-money or simulated casino gambling, so answer No to "simulated gambling". Expected rating: Everyone / PEGI 3.
- **Target audience:** 13+ is simplest (picking under-13 ages adds Families policy reviews and limits on Play Games sign-in).
- **News app:** No. **COVID-19 tracing:** No. **Government app:** No. **Financial features:** None. **Health:** None.
- **Data safety:** see below.

### Data safety, from the first version with cloud save and leaderboards

Google counts what its Play Games SDK sends as collected by the app, even though it's optional. Based on [Google's list for Play Games Services](https://developer.android.com/games/pgs/data-collection).

- **Does your app collect or share any of the required user data types?** Yes
- **Is all of the user data collected by your app encrypted in transit?** Yes
- **Account creation:** My app does not allow users to create an account. If asked whether people can log in with an account made elsewhere: Yes (Google Play Games, optional).
- **Do you provide a way for users to request that their data is deleted?** Yes. Link: the privacy policy URL.
- **Data types.** For every one: **Collected** (not shared), **not** processed ephemerally, **Users can choose** whether it's collected.

| Data type | Why it's there | Purposes to tick |
| --- | --- | --- |
| Personal info → User IDs | Play Games player ID and name | App functionality |
| App activity → App interactions | The SDK's own analytics | Analytics |
| App activity → Other actions | Scores and saved games | App functionality |
| App info and performance → Diagnostics | The SDK's own diagnostics | Analytics |

Not "shared": Google processes it to run the feature, and scores appear on a leaderboard only after the player turns that on, on a screen that says so. A shared score picture and a bug report are sent by the player from other apps, so they don't count either.

## Privacy policy URL

`https://www.gleiforst.com/game-labs/privacy-policy.html`, served from the personal site repo (thomas-gleiforst.github.io, `public/game-labs/`). The copy in `docs/privacy-policy.html` is the same page. Support page: `https://www.gleiforst.com/game-labs/`.

## Testing track (new personal developer accounts)

Personal accounts created after November 2023 must run a **closed test with at least 12 testers opted in for 14 days in a row** before they can apply for production access. Upload `game-labs.aab` to **Test and release → Testing → Closed testing**, add testers by Google account email (or a Google Group), share the opt-in link, and keep at least 12 of them opted in for 14 days.
