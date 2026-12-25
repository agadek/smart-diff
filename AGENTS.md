# Agent instructions

- Before adding or changing a feature specification in `docs/specs/`, read [docs/SPEC-GUIDE.md](docs/SPEC-GUIDE.md) and follow it. A new feature gets a feature file and a details file. Change the spec before the code.
- Before every push, run the CI steps locally and push only when they pass: `./gradlew buildPlugin check`, then `./gradlew testNewestIde` (the tests on the newest IntelliJ IDEA release, [platform/03](docs/specs/platform/03-newest-ide-tests.md)), and `./gradlew verifyPlugin`.
- Never name people in repository content (documents, commit messages, pull requests); write "the maintainer" or leave the person out.
