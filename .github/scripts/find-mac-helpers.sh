#!/usr/bin/env bash
# Finds the Mac Tree-sitter helpers that a run on main already built and started for the helper key $1, and writes
# run-id=<that run> to $GITHUB_OUTPUT (nothing when there is none). Only an artifact that the Mac Tree-sitter helper
# workflow uploaded in a successful push, scheduled or manual (workflow_dispatch) run on main of this repository
# counts: a pull request run, a run of another workflow or a failed run can't supply the helpers. An artifact that expires within $2 days (default 0) is
# passed over, so the scheduled run on main rebuilds the helpers before the last one expires.
#
# Needs GH_TOKEN (actions: read) and GITHUB_REPOSITORY.
set -euo pipefail

key=$1
margin_days=${2:-0}
name="treesitter-helpers-mac-$key"
cutoff=$(date -u -d "+${margin_days} days" +%Y-%m-%dT%H:%M:%SZ)

# Newest first; each line is "<run id> <expires at>".
candidates=$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=$name&per_page=100" \
  --jq '.artifacts | sort_by(.created_at) | reverse | .[] | select(.expired | not)
        | select(.workflow_run.head_branch == "main") | "\(.workflow_run.id) \(.expires_at)"')

while read -r run expires; do
  [ -n "$run" ] || continue
  [[ "$expires" > "$cutoff" ]] || continue
  ok=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$run" \
    --jq \
    '(.event == "push" or .event == "schedule" or .event == "workflow_dispatch") and .head_branch == "main" and .conclusion == "success"
     and .path == ".github/workflows/treesitter-helper-mac.yml" and .head_repository.full_name == env.GITHUB_REPOSITORY' 2>/dev/null || echo false)
  if [ "$ok" = true ]; then
    echo "Mac helpers for $key: artifact $name of run $run on main (expires $expires)"
    echo "run-id=$run" >> "${GITHUB_OUTPUT:-/dev/null}"
    exit 0
  fi
done <<< "$candidates"
echo "No run on main has Mac helpers for $key yet"
