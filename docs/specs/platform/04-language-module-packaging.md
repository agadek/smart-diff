# Language modules load in the packaged plugin

Status: implemented, 2026-12-29

**Description:** The Rust, JavaScript and TypeScript, Go, CSS, PHP and SQL providers are built in Gradle subprojects of their own, and the released plugin must load their classes in every supported IDE. The build puts their classes in the main plugin jar and checks the built zip, so a packaging mistake fails `check` instead of reaching users.

**Use case:** A developer opens a diff of a `.css` or `.js` file in IntelliJ IDEA Ultimate, 2025.1 or 2026.3. Until 0.7.2, the IDE logged "Cannot create extension" with a `ClassNotFoundException` for the CSS, JavaScript and SQL providers, because their classes were in jars under `lib/modules`, which the IDE never loaded, and the outline had no CSS, JavaScript or SQL declarations. The tests and the Plugin Verifier did not see it, because they load the classes from the build, not from the plugin zip. With this, the providers load, and a build that packs them where the IDE cannot find them fails.

## Requirements

- **R1** The classes and descriptors of each language subproject are in a jar directly in the plugin zip's `lib/` folder.
- **R2** `check` fails when the plugin zip has a jar in a subfolder of `lib/` while `plugin.xml` declares no `<content>` modules.
- **R3** `check` fails when `plugin.xml` or one of the optional descriptors it names in `config-file` names a plugin class, or a descriptor, that no jar in `lib/` contains.
- **R4** The fix is checked once in a real IntelliJ IDEA Ultimate, on the lowest supported release and the newest one, with the plugin zip installed: opening a diff of a CSS and a JavaScript file logs no `ClassNotFoundException` for a SMART Diff class.

## Out of scope

- Turning the language subprojects into content modules of the plugin model 2. That needs module descriptors and their own dependency declarations; composing them into the main jar keeps the optional descriptors that work on every supported build.
- Checking descriptors of other plugins, or classes that SMART Diff's descriptors name from other plugins.

## References

- [Details: design and tests](04-language-module-packaging-details.md)
- [ADR 0011, amendment of 2026-12-29](../../adr/0011-rust-provider-build-target-spike.md)
