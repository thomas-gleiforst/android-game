#!/usr/bin/env bash
# One-time setup, run in Google Cloud Shell (https://shell.cloud.google.com).
# Lets this repo's "Upload to Google Play" workflow, on main only, sign in to Google as a
# service account. There is no key or password to store. The service account can't do anything
# in Play until it's invited in Play Console. Safe to run again.
set -euo pipefail

PROJECT=game-labs-play-7f3k2
REPO_ID=1474187870   # thomas-gleiforst/android-game
WORKFLOW=thomas-gleiforst/android-game/.github/workflows/play-upload.yml@refs/heads/main
ACCOUNT="play-upload@$PROJECT.iam.gserviceaccount.com"
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

# Runs "gcloud <args>", trying again for a while: a new project or account takes a moment to exist.
retry() {
  for _ in 1 2 3 4 5; do
    if gcloud "$@"; then return; fi
    echo "Not ready yet, trying again in 15 seconds..."
    sleep 15
  done
  return 1
}

gcloud projects describe "$PROJECT" >/dev/null 2>&1 ||
  gcloud projects create "$PROJECT" --name="Game Labs Play"
retry services enable androidpublisher.googleapis.com iam.googleapis.com \
  iamcredentials.googleapis.com sts.googleapis.com \
  games.googleapis.com gamesconfiguration.googleapis.com --project="$PROJECT"

gcloud iam service-accounts describe "$ACCOUNT" --project="$PROJECT" >/dev/null 2>&1 ||
  retry iam service-accounts create play-upload --project="$PROJECT" \
    --display-name="Game Labs Play upload"
gcloud iam workload-identity-pools describe github --project="$PROJECT" --location=global >/dev/null 2>&1 ||
  retry iam workload-identity-pools create github --project="$PROJECT" --location=global \
    --display-name="GitHub Actions"
gcloud iam workload-identity-pools providers describe android-game --project="$PROJECT" \
  --location=global --workload-identity-pool=github >/dev/null 2>&1 ||
  retry iam workload-identity-pools providers create-oidc android-game --project="$PROJECT" \
    --location=global --workload-identity-pool=github \
    --issuer-uri="https://token.actions.githubusercontent.com" \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository_id=assertion.repository_id" \
    --attribute-condition="assertion.repository_id=='$REPO_ID' && assertion.workflow_ref=='$WORKFLOW'"

NUMBER=$(gcloud projects describe "$PROJECT" --format="value(projectNumber)")
retry iam service-accounts add-iam-policy-binding "$ACCOUNT" --project="$PROJECT" \
  --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$NUMBER/locations/global/workloadIdentityPools/github/attribute.repository_id/$REPO_ID" \
  >/dev/null

echo
echo "All done. Send Claude this number:   $NUMBER"
echo "Invite this email in Play Console:   $ACCOUNT"
