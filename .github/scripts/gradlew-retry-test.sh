#!/usr/bin/env bash
# Checks gradlew-retry.sh against a stub ./gradlew: which failures it retries, and that it never retries a real one.
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/gradlew-retry.sh"
failures=0

# check <name> <expected exit> <expected runs> <first run's output> [<first run's exit>]
# The stub prints the first run's output and exits with its code (1 by default); every later build run passes.
check() {
  local name=$1 expected_exit=$2 expected_runs=$3 output=$4 first_exit=${5:-1}
  local dir
  dir=$(mktemp -d)
  cat > "$dir/gradlew" <<STUB
#!/usr/bin/env bash
[ "\$1" = --stop ] && exit 0
echo "\$*" >> runs
if [ ! -f first ]; then touch first; printf '%s\n' "$output"; exit $first_exit; fi
exit 0
STUB
  chmod +x "$dir/gradlew"
  local actual_exit=0
  (cd "$dir" && GRADLEW_RETRY_PAUSE_SECONDS=0 "$script" verifyPlugin > out 2>&1) || actual_exit=$?
  local runs
  runs=$(wc -l < "$dir/runs" | tr -d ' ')
  if [ "$actual_exit" = "$expected_exit" ] && [ "$runs" = "$expected_runs" ]; then
    echo "ok: $name"
  else
    echo "FAILED: $name: exit $actual_exit (expected $expected_exit), $runs runs (expected $expected_runs)"
    failures=$((failures + 1))
  fi
  if [ "$runs" -gt 1 ] && ! grep -q -- "--no-parallel verifyPlugin" "$dir/runs"; then
    echo "FAILED: $name: the retry did not run with --no-parallel"
    failures=$((failures + 1))
  fi
  rm -rf "$dir"
}

check "a passing build runs once" 0 1 "BUILD SUCCESSFUL" 0
check "a failing test is not retried" 1 1 "There were failing tests. See the report at: file:///x"
check "a compatibility problem is not retried" 1 1 "Plugin x against IU-251.1: 2 compatibility problems"
check "an unknown failure is not retried" 1 1 "Something else went wrong"
check "ClosedFileSystemException is retried once" 0 2 "java.nio.file.ClosedFileSystemException"
check "a missing verifier is retried once" 0 2 "IntelliJ Plugin Verifier executable not found"
check "HTTP 429 from Gradle is retried once" 0 2 "Received status code 429 from server: Too Many Requests"
check "HTTP 503 from a Java download is retried once" 0 2 "Server returned HTTP response code: 503 for URL: https://github.com/x"
check "Connection timed out is retried once" 0 2 "java.net.ConnectException: Connection timed out"
check "HTTP 404 is not retried" 1 1 "Received status code 404 from server: Not Found"
check "a download error with a failing test is not retried" 1 1 "Received status code 429 from server
There were failing tests. See the report at: file:///x"
check "a download error with a Kotlin compile error is not retried" 1 1 "Connection reset
e: file:///x/A.kt:1:1 Unresolved reference"
check "a download error with a compatibility problem is not retried" 1 1 "Read timed out
Plugin x against IU-251.1: 1 compatibility problem"

if [ "$failures" -gt 0 ]; then
  echo "$failures check(s) failed"
  exit 1
fi
