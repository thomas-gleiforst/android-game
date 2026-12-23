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

> Game Labs is a pocket collection of quick, original games that all run offline. No ads, no accounts, no internet needed, so it's perfect for flights, commutes and waiting rooms.
>
> WHAT'S INSIDE
> • Hill Rider: drive a bouncy car over endless hills, collect coins and build your own car part by part on a grid.
> • Tiny Towers: tower defense with six towers, upgrade paths and specialisations against tanks, splitters, healers and bosses. Merge maxed towers into starred giants.
> • Drop & Merge: drop numbered tiles into columns, merge matching neighbours and set off chains.
> • Cascade: falling coloured blocks. Clear rows or groups of six, then watch loose blocks tumble into chain reactions.
> • Overflow: sort colours into tubes while a pipe keeps dripping. Never let a drip land in a full tube.
> • Lumen: turn mirrors to steer a laser through every crystal and around the mines.
> • Boomtown: buy up a little town against 1 to 3 AI rivals, charge rent and haggle for the lots you need.
> • Lucky 21: a solo card game. Hit exactly 21 in four lanes, chain clears for bigger multipliers and beat the clock.
> • Word Vault: crack secret words one vault after another.
> • Word Alchemy: turn one word into another, one real word at a time.
> • Dodge: drag to dodge falling blocks that keep getting faster.
>
> MADE FOR QUICK BREAKS
> • Every game has a short animated tutorial, so you can start playing straight away.
> • Every game pauses and saves when you leave, so you can pick up later.
> • Each game has a "bot score to beat" and keeps your best score.
> • Share a picture of your best scores with friends through any messaging app.
> • Works on phones and tablets, in portrait or landscape.
>
> PRIVATE BY DESIGN
> Game Labs has no ads, no in-app purchases, no tracking and no internet permission. Your scores and saves stay on your device.

**Category:** Game → Casual (Puzzle also fits)
**Tags:** Casual, Puzzle, Arcade, Card, Word, Strategy, Offline
**Contact email:** labs@gleiforst.com
**Website:** https://www.gleiforst.com/game-labs/
**Privacy policy URL:** https://www.gleiforst.com/game-labs/privacy-policy.html

## App content answers

- **Privacy policy:** the URL of the public policy page.
- **Ads:** No, the app doesn't contain ads.
- **App access:** All functionality is available without special access.
- **Content rating (IARC questionnaire):** category *Game*. Answer No to violence, fear, sexuality, language, controlled substances, gambling with real money, user interaction/chat and sharing location. Boomtown and Lucky 21 use dice and cards but no real-money or simulated casino gambling, so answer No to "simulated gambling". Expected rating: Everyone / PEGI 3.
- **Target audience:** 13+ is simplest (picking under-13 ages adds Families policy reviews). The app is fine for all ages either way.
- **News app:** No. **COVID-19 tracing:** No. **Government app:** No. **Financial features:** None. **Health:** None.
- **Data safety:** "Does your app collect or share any of the required user data types?" → **No**. The app has no internet permission; sharing a score picture is started by the user through the Android share sheet, and a bug report is one the user pastes into a GitHub form in their own browser. Play doesn't count either as collection. Encryption in transit and deletion requests then don't apply.

## Privacy policy URL

`https://www.gleiforst.com/game-labs/privacy-policy.html`, served from the personal site repo (thomas-gleiforst.github.io, `public/game-labs/`). The copy in `docs/privacy-policy.html` is the same page. Support page: `https://www.gleiforst.com/game-labs/`.

## Testing track (new personal developer accounts)

Personal accounts created after November 2023 must run a **closed test with at least 12 testers opted in for 14 days in a row** before they can apply for production access. Upload `game-labs.aab` to **Test and release → Testing → Closed testing**, add testers by Google account email (or a Google Group), share the opt-in link, and keep at least 12 of them opted in for 14 days.
