# Language modules load in the packaged plugin: details

Status: implemented, 2026-12-29

**Feature:** [Language modules load in the packaged plugin](04-language-module-packaging.md)

## Cause

IntelliJ Platform Gradle Plugin 2.7.0 changed `pluginModule(…)`: it no longer composes the module into the main plugin jar, but puts it in its own jar in `lib/modules`. That folder is for content modules of the plugin model 2, which `plugin.xml` declares in `<content>` and the IDE loads with a class loader of their own. SMART Diff declares its language providers in optional descriptors (`<depends optional="true" config-file="smartdiff-css.xml">`), which the main plugin class loader reads, and that class loader holds only the jars directly in `lib/`. So the descriptors in the main jar named classes that the class loader could not find. Tests and `verifyPlugin` did not show it: tests put the subprojects' classes on the class path, and the Plugin Verifier reads every jar of the plugin.

## Design

### Packaging (R1)

The root build packages each language subproject with `pluginComposedModule(runtimeOnly(project(":<language>")))` instead of `pluginModule(…)`. Its classes and its `META-INF/smartdiff-<language>.xml` go into the main plugin jar, as they did before IntelliJ Platform Gradle Plugin 2.7.0. `runtimeOnly` still keeps them off the root's compile class path, so the subprojects compile against the root without a task cycle ([Rust details §2](../languages/05-rust-details.md)).

### The layout check (R2, R3)

`checkPluginLayout`, a task in `build.gradle.kts` that `check` depends on, reads the zip that `buildPlugin` makes:

- It lists the jars directly in `lib/` and the jars in any subfolder of `lib/`.
- It reads every class name and every `META-INF/*.xml` from the jars directly in `lib/`.
- Without `<content` in `plugin.xml`, each jar in a subfolder is a problem (R2).
- Each `config-file` that `plugin.xml` names must be one of those descriptors, and each attribute of `plugin.xml` or of those descriptors whose name contains `implementation`, `class` or `instance` and whose value is in the package `io.github.agadek.smartdiff` must name one of those classes (R3).
- It fails with one line per problem, or logs `PLUGIN LAYOUT ok`.

## Tests

| Test | Checks |
| --- | --- |
| `checkPluginLayout`, run by `check` | R1, R2, R3: fails on the zip that `pluginModule(…)` makes, with a line for each `lib/modules` jar and each provider class |
| Manual check in IntelliJ IDEA Ultimate 2025.1.3 and 2026.3.2, each in a separate sandbox | R4: the plugin zip from `main` logs a `ClassNotFoundException` for the CSS and JavaScript providers (and on 2025.1.3 the SQL provider), and they fall back to the generic provider; the zip with this change logs none, and the providers give their own declarations |
