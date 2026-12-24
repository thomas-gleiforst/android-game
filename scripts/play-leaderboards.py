#!/usr/bin/env python3
"""Creates the leaderboards in docs/play-store/leaderboards.json on Google Play Games.

  play-leaderboards.py list      Shows which ones exist. Changes nothing.
  play-leaderboards.py create    Creates the missing ones as drafts, then prints every ID in the
                                 form Leaderboards.kt wants. Safe to run again.

Publishing the drafts is done by hand in Play Console. PLAY_ACCESS_TOKEN must hold an OAuth
access token with the androidpublisher scope, and PLAY_GAMES_ID the Play Games Services project ID.
"""
import json
import os
import pathlib
import sys
import urllib.error
import urllib.request

HOST = os.environ.get("PLAY_GAMES_HOST", "https://gamesconfiguration.googleapis.com")
LIST = pathlib.Path(__file__).parent.parent / "docs/play-store/leaderboards.json"


def call(method, path, body=None):
    request = urllib.request.Request(HOST + path, method=method, data=json.dumps(body).encode() if body else None)
    request.add_header("Authorization", "Bearer " + os.environ["PLAY_ACCESS_TOKEN"])
    request.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            return json.loads(response.read() or b"{}")
    except urllib.error.HTTPError as error:
        sys.exit(f"Google Play said ({error.code}): {error.read().decode(errors='replace')}\n"
                 "For a 403, check that the Google Play Game Services Publishing API is on in Google Cloud and that "
                 "the service account may edit Play Games Services projects in Play Console.")


def text(value):
    return {"translations": [{"locale": "en-US", "value": value}]}


def existing(path):
    found, page = {}, ""
    while True:
        answer = call("GET", f"{path}?maxResults=200{page}")
        for item in answer.get("items", []):
            detail = item.get("draft") or item.get("published") or {}
            for name in detail.get("name", {}).get("translations", []):
                found[name["value"]] = item["id"]
        if not answer.get("nextPageToken"):
            return found
        page = "&pageToken=" + answer["nextPageToken"]


def main():
    if sys.argv[1:] not in (["list"], ["create"]):
        sys.exit(__doc__)
    game = os.environ.get("PLAY_GAMES_ID", "")
    if not game.isdigit() or game == "0":
        sys.exit("Put the Play Games Services project ID in app/src/main/res/values/play_games.xml first.")
    path = f"/games/v1configuration/applications/{game}/leaderboards"
    found = existing(path)
    for board in json.loads(LIST.read_text()):
        id = found.get(board["name"])
        if id is None and sys.argv[1] == "create":
            unit = text(" " + board["unit"])
            id = call("POST", path, {
                "scoreOrder": "LARGER_IS_BETTER",
                "scoreMin": "1",
                "draft": {
                    "name": text(board["name"]),
                    "scoreFormat": {"numberFormatType": "NUMERIC", "numDecimalPlaces": 0, "suffix": {"one": unit, "other": unit}},
                },
            })["id"]
        print(f'        "{board["key"]}" to "{id or ""}",')


if __name__ == "__main__":
    main()
