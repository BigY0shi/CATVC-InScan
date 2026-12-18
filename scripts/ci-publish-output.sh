#!/usr/bin/env bash
# Publishes a CI job's logs and screenshots to a branch of their own (ci-output/<job>), replacing
# the last run's. Lets anyone read them with git, without downloading Actions artifacts.
# Usage: scripts/ci-publish-output.sh <job> <folder>
set -euo pipefail
job="$1"; dir="$2"
[ -d "$dir" ] || { echo "nothing to publish: $dir"; exit 0; }
work="$(mktemp -d)"
cp -R "$dir"/. "$work"/
cd "$work"
{
  echo "run: ${GITHUB_SERVER_URL:-}/${GITHUB_REPOSITORY:-}/actions/runs/${GITHUB_RUN_ID:-}"
  echo "commit: ${GITHUB_SHA:-}"
  echo "ref: ${GITHUB_HEAD_REF:-${GITHUB_REF_NAME:-}}"
} > RUN.txt
git init -q -b "ci-output/$job"
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add -A
git commit -qm "CI output for $job, run ${GITHUB_RUN_ID:-local}"
git push -qf "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" "HEAD:refs/heads/ci-output/$job"
echo "published to ci-output/$job"
