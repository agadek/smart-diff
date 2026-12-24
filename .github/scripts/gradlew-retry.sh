#!/usr/bin/env bash
# Runs ./gradlew with the given arguments. When it fails for a known infrastructure reason, and only then, it runs the
# same build once more, serially and in a fresh Gradle daemon. A test failure or a Plugin Verifier compatibility problem
# is never retried, and the retry has to pass in full, so it cannot hide a real failure.
#
# The infrastructure failures seen on the GitHub runners:
# - java.nio.file.ClosedFileSystemException while the IntelliJ Platform Gradle plugin reads a bundled plugin's jar
#   (JetBrains/intellij-platform-gradle-plugin#2192), followed by "Could not find bundled plugin with ID", before any
#   plugin code is compiled.
# - "IntelliJ Plugin Verifier executable not found": the verifier CLI could not be downloaded.
# - HTTP 429 (rate limited) or 5xx answers, timeouts and reset connections from Maven Central or the Gradle Plugin
#   Portal, once Gradle's own network retries (gradle.properties) are used up.
set -uo pipefail

log=$(mktemp)
trap 'rm -f "$log"' EXIT

./gradlew "$@" 2>&1 | tee "$log"
status=${PIPESTATUS[0]}
if [ "$status" -eq 0 ]; then
  exit 0
fi

infrastructure='java\.nio\.file\.ClosedFileSystemException|IntelliJ Plugin Verifier executable not found|Received status code (429|5[0-9][0-9])|Read timed out|Connect timed out|Connection reset|Remote host terminated the handshake'
reason=$(grep -oE "$infrastructure" "$log" | head -n 1)
if [ -z "$reason" ]; then
  exit "$status"
fi

echo "::warning::Gradle failed for an infrastructure reason ($reason); retrying once, serially, in a fresh daemon."
./gradlew --stop
# A rate-limited repository needs a pause before it answers again.
sleep 30
./gradlew --no-parallel "$@"
