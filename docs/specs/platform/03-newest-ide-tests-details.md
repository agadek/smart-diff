# Tests on the newest IDE: details

Status: implemented, 2026-12-25

**Feature:** [Tests on the newest IDE](03-newest-ide-tests.md)

## Design

### The task (R1, R2)

`build.gradle.kts` registers `testNewestIde` with the IntelliJ Platform Gradle Plugin's `intellijPlatformTesting.testIde`, type `IntelliJPlatformType.IntellijIdea`, version `newestIdeVersion`. It uses the root test source set and the same bundled plugins and modules as the main build, plus the structure view (`com.intellij.structureView`) and test runner (`com.intellij.platform.testRunner`) plugins, which from 2026.3 are bundled plugins of their own that the Java, Kotlin, Groovy, Properties and Python plugins depend on. Its test framework is the newest IDE's, version `newestIdeBuild` (the build number of `newestIdeVersion`): the test framework of `platformVersion` does not run on it. The Scala and Python plugins are Marketplace releases pinned for `platformVersion`; the task asks for the releases compatible with `newestIdeVersion` (`newestScalaPluginVersion`, `newestPythonPluginVersion` in `gradle.properties`); both resolve for 2026.3.2 (2026.3.34 and 263.9005.84). The task gets the Tree-sitter helper as `test` does.

The include list is a `Test` filter in the build: every root test class, which is light (`BasePlatformTestCase` or plain JUnit) and needs only the plugins above, minus the heavy `LocalChangeTitlesTest` and the GitHub and GitLab thread integration tests (`ui.review.github`, `ui.review.gitlab`), each with a comment giving the reason. The tests that cannot pass on the newest IDE for a reason outside the plugin (R6) are excluded below that, each with the IDE build and the reason. On 2026.3.2 (263.9005.84) they are:

| Excluded test | Reason |
| --- | --- |
| `RefactoringOnlyColumnTest` | The test builds the Git log's table with a `VcsLogData` constructor that 2026.3 no longer has |
| `ChangesTreeInteractionTest`, the preview handler test | The test reads `ChangesTreeEditorDiffPreview`, which 2026.3 removed |
| `OutlineIntegrationTest` R12, the toggle's shortcut | The Python plugin of 2026.3 binds Ctrl/Cmd+Alt+Shift+O to "Install Package" as well |
| `OutlineIntegrationTest`, the toggle hides the outline | The diff toolbar of 2026.3 holds the toggle under another action instance |
| `StructureViewSpikeTest`, `StructureViewDeclarationProviderTest` R1 R3 R4 R5 | Groovy's structure view of 2026.3 lists a class's methods before its fields |
| `ReviewAcrossFilesTest` (outline/21, 26 R27, 40), `GuardedFeatureSmokeTest` `REVIEW_ACROSS_FILES` | "Compare Next File" is one global action in 2026.3 that reads `DiffDataKeys.PREV_NEXT_FILE_ITERABLE` from the window's data context, which a light test's data context does not supply; the per-window copies the feature finds in 2025.1 are gone. The guard stays on; the feature is checked by hand on the newest IDE |

`check` does not depend on `testNewestIde`, because it downloads a second IDE; CI and local CI run it as its own step.

### Smoke tests (R3, R4)

`src/test/kotlin/io/github/agadek/smartdiff/platform/GuardedFeatureSmokeTest.kt`, a `BasePlatformTestCase` with one test per reachable feature, each named after the `GuardedFeature` constant. Each runs the adapter's entry point once on a fixture of a few lines, then asserts `ApiGuard.isOn(feature)` (or the equivalent) and a non-empty result. A test `every reachable feature has a smoke test` compares the test methods with `GuardedFeature.entries` minus the out-of-reach list below, so a new guarded feature needs a smoke test.

| Out of reach in IntelliJ IDEA | Why |
| --- | --- |
| `RUST_PROVIDER`, `RUST_REFERENCES` | The Rust plugin is not bundled |
| `GO_PROVIDER`, `GO_REFERENCES` | The Go plugin is bundled only in Ultimate and GoLand |
| `PHP_PROVIDER`, `PHP_REFERENCES` | The PHP plugin is bundled only in PhpStorm |
| `SQL_PROVIDER`, `SQL_REFERENCES` | The Database Tools and SQL plugin is not in IntelliJ IDEA Community 2025.1.3, which `check` runs the smoke tests on (R4); IntelliJ IDEA 2026.3 bundles it, but the provider is in the `:sql` module, not the root test source set |
| `JAVASCRIPT_PROVIDER`, `JAVASCRIPT_REFERENCES`, `CSS_PROVIDER` | The JavaScript and CSS plugins are not in IntelliJ IDEA Community 2025.1.3 (R4); IntelliJ IDEA 2026.3 bundles them, but the providers are in the `:javascript` and `:css` modules |

The implementation may move a feature from the table to a smoke test when its plugin turns out to be available; the table is the source the completeness test reads.

### Workflow (R5, R6)

`.github/workflows/build.yml` gets a job `test-newest-ide` ("Tests (newest IDE)"), `needs: helper` like `build`, that frees disk space as the verifier jobs do, then runs `.github/scripts/gradlew-retry.sh testNewestIde` and uploads `build/reports/tests/testNewestIde` as `test-reports-newest-ide`.

## Tests

| Test | Checks |
| --- | --- |
| `GuardedFeatureSmokeTest` | R3, R4: one test per reachable guarded feature, and the completeness test |
| CI job "Tests (newest IDE)" | R1, R2, R5, R6 |
| Manual check | R7, R8: RELEASING.md and AGENTS.md steps |
