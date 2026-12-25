# Tests on the newest IDE: details

Status: proposed, 2026-12-25

**Feature:** [Tests on the newest IDE](03-newest-ide-tests.md)

## Design

### The task (R1, R2)

`build.gradle.kts` registers `testNewestIde` with the IntelliJ Platform Gradle Plugin's `intellijPlatformTesting.testIde`, type `IntelliJPlatformType.IntellijIdea`, version `newestIdeVersion`. It uses the root test source set and the same bundled plugins as the main build. The Scala and Python plugins are Marketplace releases pinned for `platformVersion`; the task asks for the releases compatible with `newestIdeVersion` (`newestScalaPluginVersion`, `newestPythonPluginVersion` in `gradle.properties`), or leaves them out when none resolves, in which case their tests are not in the include list.

The include list is a `Test` filter in the build: the packages whose tests are light (`BasePlatformTestCase` or plain JUnit) and need only bundled plugins, with a comment per excluded package giving the reason. `check` does not depend on `testNewestIde`, because it downloads a second IDE; CI and local CI run it as its own step.

### Smoke tests (R3, R4)

`src/test/kotlin/io/github/agadek/smartdiff/platform/GuardedFeatureSmokeTest.kt`, a `BasePlatformTestCase` with one test per reachable feature, each named after the `GuardedFeature` constant. Each runs the adapter's entry point once on a fixture of a few lines, then asserts `ApiGuard.isOn(feature)` (or the equivalent) and a non-empty result. A test `every reachable feature has a smoke test` compares the test methods with `GuardedFeature.entries` minus the out-of-reach list below, so a new guarded feature needs a smoke test.

| Out of reach in IntelliJ IDEA | Why |
| --- | --- |
| `RUST_PROVIDER`, `RUST_REFERENCES` | The Rust plugin is not bundled |
| `GO_PROVIDER`, `GO_REFERENCES` | The Go plugin is bundled only in Ultimate and GoLand |
| `PHP_PROVIDER`, `PHP_REFERENCES` | The PHP plugin is bundled only in PhpStorm |
| `SQL_PROVIDER`, `SQL_REFERENCES` | The Database Tools and SQL plugin is bundled only in Ultimate and DataGrip |
| `JAVASCRIPT_PROVIDER`, `JAVASCRIPT_REFERENCES`, `CSS_PROVIDER` | The JavaScript and CSS plugins are bundled only in Ultimate and WebStorm |

The implementation may move a feature from the table to a smoke test when its plugin turns out to be available; the table is the source the completeness test reads.

### Workflow (R5, R6)

`.github/workflows/build.yml` gets a job `test-newest-ide` ("Tests (newest IDE)"), `needs: helper` like `build`, that frees disk space as the verifier jobs do, then runs `.github/scripts/gradlew-retry.sh testNewestIde` and uploads `build/reports/tests/testNewestIde` as `test-reports-newest-ide`.

## Tests

| Test | Checks |
| --- | --- |
| `GuardedFeatureSmokeTest` | R3, R4: one test per reachable guarded feature, and the completeness test |
| CI job "Tests (newest IDE)" | R1, R2, R5, R6 |
| Manual check | R7, R8: RELEASING.md and AGENTS.md steps |
