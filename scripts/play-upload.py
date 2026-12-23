#!/usr/bin/env python3
"""Talks to the Google Play Developer API for the "Upload to Google Play" workflow.

  play-upload.py check
      Lists what's on each track. Changes nothing.
  play-upload.py upload --bundle game-labs.aab --version-code 249 --track alpha --notes "..."
      Uploads the bundle and releases it on that track.

PLAY_ACCESS_TOKEN must hold an OAuth access token with the androidpublisher scope.
"""
import argparse
import json
import os
import sys
import urllib.error
import urllib.request

HOST = os.environ.get("PLAY_API_HOST", "https://androidpublisher.googleapis.com")
APP = "/androidpublisher/v3/applications/com.gleiforst.gamelab"
NOTES_LIMIT = 500  # Google Play's limit for "What's new"

HINTS = {
    401: "The Google sign-in was refused.",
    403: "Check that the service account is invited in Play Console (Users and permissions) "
         "with the right to release to this track, and that the Android Developer API is on.",
    404: "Google Play has no bundle for this app yet. The first one has to be uploaded by hand "
         "in Play Console.",
}


class PlayError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status


def call(method, path, body=None, data=None):
    if body is not None:
        data = json.dumps(body).encode()
    request = urllib.request.Request(HOST + path, data=data, method=method)
    request.add_header("Authorization", "Bearer " + os.environ["PLAY_ACCESS_TOKEN"])
    request.add_header("Content-Type", "application/json" if body is not None else "application/octet-stream")
    try:
        with urllib.request.urlopen(request, timeout=300) as response:
            return json.loads(response.read() or b"{}")
    except urllib.error.HTTPError as error:
        text = error.read().decode(errors="replace")
        try:
            text = json.loads(text)["error"]["message"]
        except (ValueError, KeyError, TypeError):
            pass
        raise PlayError(error.code, text) from None


def report(line):
    print(line)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a") as file:
            file.write(line + "\n\n")


def check(edit):
    tracks = call("GET", f"{edit}/tracks").get("tracks", [])
    report("Connected to Google Play. Nothing was changed.")
    for track in tracks:
        for release in track.get("releases", []):
            codes = ", ".join(release.get("versionCodes", [])) or "none"
            report(f"- {track['track']}: {release.get('name', 'unnamed')}, "
                   f"version code {codes}, {release['status']}")


def upload(edit, args):
    with open(args.bundle, "rb") as file:
        bundle = call("POST", f"/upload{edit}/bundles?uploadType=media", data=file.read())
    # The version Thomas agreed to is the only one that may go out.
    if bundle["versionCode"] != args.version_code:
        sys.exit(f"The bundle is version code {bundle['versionCode']}, not {args.version_code}. "
                 "Nothing was released.")

    def release(status):
        entry = {"versionCodes": [str(args.version_code)], "status": status}
        if args.notes:
            entry["releaseNotes"] = [{"language": "en-US", "text": args.notes}]
        call("PUT", f"{edit}/tracks/{args.track}", {"track": args.track, "releases": [entry]})
        # By default a commit cancels a review that's already running, so ask for an error instead.
        call("POST", f"{edit}:commit?changesInReviewBehavior=ERROR_IF_IN_REVIEW", data=b"")

    try:
        release("completed")
        report(f"Version code {args.version_code} was sent to the {args.track} track.")
    except PlayError as error:
        # Until the app's first release is approved, Play only takes drafts from the API.
        if "draft app" not in str(error):
            raise
        release("draft")
        report(f"Version code {args.version_code} is on the {args.track} track as a DRAFT. "
               "The app itself is still a draft, so finish this release in Play Console.")


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("check")
    up = commands.add_parser("upload")
    up.add_argument("--bundle", required=True)
    up.add_argument("--version-code", required=True, type=int)
    up.add_argument("--track", required=True, choices=["internal", "alpha", "production"])
    up.add_argument("--notes", default="")
    args = parser.parse_args()
    if args.command == "upload" and len(args.notes) > NOTES_LIMIT:
        sys.exit(f"The release notes are {len(args.notes)} characters; Google Play allows {NOTES_LIMIT}.")

    edit = None
    committed = False
    try:
        edit = f"{APP}/edits/{call('POST', f'{APP}/edits', {})['id']}"
        if args.command == "check":
            check(edit)
        else:
            upload(edit, args)
            committed = True
    except PlayError as error:
        sys.exit(f"Google Play said ({error.status}): {error}\n{HINTS.get(error.status, '')}".rstrip())
    finally:
        # Nothing in an edit takes effect until it's committed; drop it so none is left open.
        if edit and not committed:
            try:
                call("DELETE", edit)
            except PlayError:
                pass


if __name__ == "__main__":
    main()
