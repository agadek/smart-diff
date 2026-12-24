#!/usr/bin/env bash
# Runs ./gradlew with the given arguments. When it fails for a known infrastructure reason, and only then, it runs the
# same build once more, serially and in a fresh Gradle daemon. When the log also shows a failing test, a compile error or
# a Plugin Verifier compatibility problem, it is not retried, so a flaky test cannot pass on a retry that a download error
# started. The retry has to pass in full, so it cannot hide a real failure.
#
# The infrastructure failures seen on the GitHub runners:
# - java.nio.file.ClosedFileSystemException while the IntelliJ Platform Gradle plugin reads a bundled plugin's jar
#   (JetBrains/intellij-platform-gradle-plugin#2192), followed by "Could not find bundled plugin with ID", before any
#   plugin code is compiled.
# - "IntelliJ Plugin Verifier executable not found": the verifier CLI could not be downloaded.
# - HTTP 429 (rate limited) or 5xx answers, timeouts and reset connections from Maven Central or the Gradle Plugin
#   Portal, once Gradle's own network retries (gradle.properties) are used up, or from GitHub's Tree-sitter source
#   archives, once fetchTreeSitterSources' own retries (gradle/treesitter-helper.gradle.kts) are used up.
set -uo pipefail

log=$(mktemp)
trap 'rm -f "$log"' EXIT

./gradlew "$@" 2>&1 | tee "$log"
status=${PIPESTATUS[0]}
if [ "$status" -eq 0 ]; then
  exit 0
fi

# Gradle's downloads report "Received status code NNN"; Java's URL downloads report "Server returned HTTP response code: NNN".
infrastructure='java\.nio\.file\.ClosedFileSystemException|IntelliJ Plugin Verifier executable not found|Received status code (429|5[0-9][0-9])|Server returned HTTP response code: (429|5[0-9][0-9])|Read timed out|Connect timed out|Connection timed out|Connection reset|Remote host terminated the handshake'
# Gradle's test failure, a Kotlin ("e: ...") or Java compile error, and the verifier's verdict line with problems.
real_failure='There were failing tests|^e: |Compilation error|Compilation failed|[0-9]+ compatibility problems?'
reason=$(grep -oE "$infrastructure" "$log" | head -n 1)
if [ -z "$reason" ]; then
  exit "$status"
fi
if grep -qE "$real_failure" "$log"; then
  echo "::warning::Gradle failed for an infrastructure reason ($reason), but the log also shows a test, compile or verifier failure; not retrying."
  exit "$status"
fi

echo "::warning::Gradle failed for an infrastructure reason ($reason); retrying once, serially, in a fresh daemon."
./gradlew --stop
# A rate-limited repository needs a pause before it answers again.
sleep "${GRADLEW_RETRY_PAUSE_SECONDS:-30}"
./gradlew --no-parallel "$@"
