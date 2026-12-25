# Tests on the newest IDE

Status: implemented, 2026-12-25

**Description:** Continuous integration runs the light tests a second time on the newest IntelliJ IDEA release, plus one short smoke test for each [guarded feature](01-platform-api-stability.md#degrading) that IntelliJ IDEA contains, so a feature that a newer IDE turns off shows in CI before users meet it.

**Use case:** IntelliJ IDEA 2026.3 renames a private method that the viewer switch reaches by reflection. Plugin Verifier reads only signatures, so it stays green, and today every test runs on 2025.1.3, where the method still exists. With this, the pull request's "Tests (newest IDE)" job fails with the smoke test that names the viewer switch, and the maintainer sees it before a release.

## Requirements

### What runs

- **R1** A Gradle task `testNewestIde` runs the test source set against the newest IntelliJ IDEA release, whose version is pinned in `gradle.properties` as `newestIdeVersion`, next to `platformVersion`.
- **R2** The task runs the light tests: the test classes that need no optional plugin missing from IntelliJ IDEA, chosen by an include list in the build, not by hand-picked tests.
- **R3** A smoke test per guarded feature that IntelliJ IDEA contains runs the feature's adapter once on a small fixture and fails, naming the feature, when `ApiGuard` turned the feature off or the adapter's result is empty. Features whose plugin IntelliJ IDEA does not bundle (Rust, Go, PHP, SQL, JavaScript, CSS) are listed as out of reach in the details, not skipped silently.
- **R4** The smoke tests also run in the regular `check`, on `platformVersion`, so a smoke test that fails only on the newest IDE points at the IDE, not at the test.

### Where it runs

- **R5** The Build workflow gets a job "Tests (newest IDE)" on pull requests and pushes to `main`, beside "Build and test", with the same Java and Gradle setup and retry script. It uploads its test reports as `test-reports-newest-ide`.
- **R6** The job fails the pull request like the other checks. A test that cannot pass on the newest IDE for a reason outside the plugin is excluded in the build with a comment that names the IDE build and the reason, never disabled in the test itself.
- **R7** Raising `newestIdeVersion` is a step of [RELEASING.md](../../RELEASING.md) "Every release": the newest IntelliJ IDEA release at the time.

### Local CI

- **R8** The local CI steps in `AGENTS.md` include `./gradlew testNewestIde` after `buildPlugin check`.

## Out of scope

- Running the heavy tests, the integration tests with the GitHub and GitLab plugins, or the Plugin Verifier on the newest IDE again; the verifier already covers the latest release.
- Early-access builds; the weekly early-access verifier run covers them.
- PyCharm, RustRover, WebStorm, GoLand, PhpStorm and DataGrip as test targets.
- Screenshot tests.

## References

- [Details: design and tests](03-newest-ide-tests-details.md)
- [Platform API stability](01-platform-api-stability.md)
- [RELEASING.md](../../RELEASING.md)
