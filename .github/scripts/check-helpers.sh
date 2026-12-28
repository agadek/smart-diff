#!/usr/bin/env bash
# Checks the Tree-sitter helpers downloaded into $1 (one folder per platform) before the plugin is built.
#
# Every helper but the two Mac ones must be there. The Mac ones (both built by the mac-arm64 job) may be missing only
# when that job never got a runner: GitHub cancels a job it can't place on a macOS runner within 15 minutes. A Mac
# job that started and then failed still fails this check. Writes mac=present or mac=missing to $GITHUB_OUTPUT.
#
# Needs GH_TOKEN (actions: read), GITHUB_REPOSITORY, GITHUB_RUN_ID and GITHUB_RUN_ATTEMPT to look up the Mac job.
set -euo pipefail

dir=$1
missing=()
for platform in linux-x64 linux-arm64; do
  [ -x "$dir/$platform/smartdiff-treesitter" ] || missing+=("$platform")
done
for platform in windows-x64 windows-arm64; do
  [ -f "$dir/$platform/smartdiff-treesitter.exe" ] || missing+=("$platform")
done
if [ ${#missing[@]} -gt 0 ]; then
  echo "::error::Tree-sitter helpers missing: ${missing[*]}"
  exit 1
fi

if [ -x "$dir/mac-arm64/smartdiff-treesitter" ] && [ -x "$dir/mac-x64/smartdiff-treesitter" ]; then
  echo "mac=present" >> "${GITHUB_OUTPUT:-/dev/null}"
  exit 0
fi

# The Mac job's conclusion and runner in this attempt of the run. A job that never got a runner has no runner name.
job=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/attempts/$GITHUB_RUN_ATTEMPT/jobs?per_page=100" \
  --jq '.jobs[] | select(.name | endswith("Tree-sitter helper (mac-arm64)")) | "\(.conclusion) \(.runner_name // "")"')
read -r conclusion runner <<< "$job" || true
if [ "$conclusion" = "cancelled" ] && [ -z "$runner" ]; then
  echo "::warning::No macOS runner was free, so the Mac Tree-sitter helpers were not built. The plugin zip of this run lacks them and is uploaded as plugin-without-mac-helpers."
  echo "mac=missing" >> "${GITHUB_OUTPUT:-/dev/null}"
  exit 0
fi
echo "::error::Mac Tree-sitter helpers missing, and their job ran (conclusion: ${conclusion:-unknown}, runner: ${runner:-none})"
exit 1
