#!/usr/bin/env bash
# Takes Google Play screenshots on a running emulator: the menu and a few games mid-play.
# Usage: scripts/play-screenshots.sh <apk> <package> <out-dir>
# Run by .github/workflows/play-screenshots.yml. Status bar is put in demo mode (full battery,
# 12:00, no notifications) so the shots look clean.
set -uo pipefail
APK=$1; PKG=$2; OUT=$3
mkdir -p "$OUT"

adb install -r "$APK"
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
demo enter
demo clock -e hhmm 1200
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4
demo notifications -e visible false
# Gesture navigation: no 3-button bar on phones, and on tablets the taskbar (with its row of
# app icons) tucks away to a thin handle.
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true
sleep 3

read -r W H < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /')
echo "Screen ${W}x${H}"
n=0
shot() {
  n=$((n + 1))
  local file; file=$(printf '%s/%02d-%s.png' "$OUT" "$n" "$1")
  adb exec-out screencap -p > "$file" && echo "Saved $file"
}

# Taps the middle of the first on-screen element whose text starts with $1. Returns 1 if none.
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 1
  local pos
  pos=$(adb shell cat /sdcard/ui.xml | python3 -c '
import re, sys
want = sys.argv[1]
for m in re.finditer(r"<node [^>]*>", sys.stdin.read()):
    node = m.group(0)
    t = re.search(r" text=\"([^\"]*)\"", node)
    b = re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", node)
    if t and b and t.group(1).replace("&amp;", "&").startswith(want):
        x1, y1, x2, y2 = map(int, b.groups())
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
' "$1")
  [ -n "$pos" ] || return 1
  adb shell input tap $pos
}

scroll_top() { for _ in 1 2 3 4 5 6; do adb shell input swipe $((W / 2)) $((H / 4)) $((W / 2)) $((H * 9 / 10)) 120; done; }

# Opens game $2 from category $1 of the menu, scrolling down until its title shows. On a fresh
# install each game starts with its tutorial, so the back button closes that (unless $3 is
# "keep-tutorial").
open_game() {
  tap_text "$1" || { echo "::warning::Couldn't find category $1 on the menu"; return 1; }
  sleep 2
  scroll_top
  for _ in $(seq 1 12); do
    if tap_text "$2"; then
      sleep 3
      [ "${3:-}" = keep-tutorial ] || { adb shell input keyevent KEYCODE_BACK; sleep 2; }
      return 0
    fi
    adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 400
    sleep 1
  done
  echo "::warning::Couldn't find $2 in $1"
  adb shell input keyevent KEYCODE_BACK
  return 1
}

# Back to the category, then to the main menu.
leave() { for _ in 1 2; do adb shell input keyevent KEYCODE_BACK; sleep 2; done; }

adb shell am start -W -n "$PKG/com.thomasgleiforst.androidgame.MainActivity"
sleep 5
shot menu

# Hill Rider: hold the gas (right side) for a few seconds and take the shot mid-drive.
if open_game "Arcade" "Hill Rider"; then
  adb shell input swipe $((W * 9 / 10)) $((H * 4 / 5)) $((W * 9 / 10)) $((H * 4 / 5)) 6000 &
  sleep 4; shot hill-rider; wait; leave
fi

# Tiny Towers: build a couple of towers is fiddly to script, so show the opening board.
if open_game "Arcade" "Tiny Towers"; then sleep 2; shot tiny-towers; leave; fi

# Lumen: the first board.
if open_game "Puzzle" "Lumen"; then sleep 2; shot lumen; leave; fi

# Lucky 21: deal a few cards into lanes so the table isn't empty.
if open_game "Board" "Lucky 21"; then
  for x in 1 3 5 7 1 3; do adb shell input tap $((W * x / 8)) $((H / 2)); sleep 1; done
  shot lucky-21; leave
fi

# Overflow: let the pipe drip for a while.
if open_game "Puzzle" "Overflow"; then sleep 8; shot overflow; leave; fi

# Cascade: let a few pieces fall.
if open_game "Arcade" "Cascade"; then
  for _ in 1 2 3 4; do adb shell input swipe $((W / 2)) $((H / 3)) $((W / 2)) $((H * 2 / 3)) 100; sleep 2; done
  shot cascade; leave
fi

# Boomtown: start a game with the default settings.
if open_game "Board" "Boomtown"; then tap_text "Start"; sleep 4; shot boomtown; leave; fi

if open_game "Word" "Word Vault"; then sleep 2; shot word-vault; leave; fi

# A tutorial, as it opens the first time a game is played.
if open_game "Arcade" "Dodge" keep-tutorial; then shot how-to-play; adb shell input keyevent KEYCODE_BACK; sleep 1; leave; fi

ls -l "$OUT"
