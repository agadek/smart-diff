#!/usr/bin/env bash
# Checks the Tree-sitter helpers downloaded into $1 (one folder per platform) before Build packages the plugin.
#
# Every Linux and Windows helper must be there. The two Mac helpers come from a push run on main of the Mac Tree-sitter
# helper workflow, which runs on its own (treesitter-helper.yml), so they may be missing; they must then both be
# missing, never one of them. Writes mac=present or mac=missing to $GITHUB_OUTPUT. Release doesn't use this script: it
# needs all six.
set -euo pipefail

dir=$1
missing=()
for platform in linux-x64 linux-arm64; do
  [ -x "$dir/$platform/smartdiff-treesitter" ] || missing+=("$platform")
done
for platform in windows-x64 windows-arm64; do
  [ -f "$dir/$platform/smartdiff-treesitter.exe" ] || missing+=("$platform")
done
mac=0
for platform in mac-arm64 mac-x64; do
  [ -x "$dir/$platform/smartdiff-treesitter" ] && mac=$((mac + 1))
done
if [ "$mac" -eq 1 ]; then
  missing+=("one of mac-arm64 and mac-x64")
fi
if [ ${#missing[@]} -gt 0 ]; then
  echo "::error::Tree-sitter helpers missing: ${missing[*]}"
  exit 1
fi

if [ "$mac" -eq 2 ]; then
  echo "mac=present" >> "${GITHUB_OUTPUT:-/dev/null}"
else
  echo "::warning::This run has no Mac Tree-sitter helpers (main has none for this commit's helper sources yet), so its plugin zip lacks them and is uploaded as plugin-without-mac-helpers."
  echo "mac=missing" >> "${GITHUB_OUTPUT:-/dev/null}"
fi
