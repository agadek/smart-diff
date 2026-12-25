# Turned-off features on the settings page: details

Status: implemented, 2026-12-25

Feature: [Turned-off features on the settings page](02-turned-off-features.md)

## Design

`ApiGuard` keeps, next to its set of turned-off features, the reason for each, taken from the error the first time the feature is turned off (R7). `ApiGuard.reason(error)` maps the kind of error to words: `NoSuchMethodError` and `AbstractMethodError` to "a method it calls is missing", `NoSuchFieldError` to "a field it reads is missing", `NoClassDefFoundError` and `ClassNotFoundException` to "a class it needs was not found", any other `IncompatibleClassChangeError` to "an API it uses has changed", and anything else to "an API it uses failed" (R2). The error's message is left out: it names internal classes and is already in `idea.log`. `ApiGuard.turnedOff()` lists the features in `GuardedFeature` order (R3); `ApiGuard` still depends on nothing in the platform.

`TurnedOffFeatures` builds the text: the heading with `ApplicationInfo.fullApplicationName` and the build (R4), one `<li>` per feature with its `displayName`, capitalized, the reason and its `api` (R2), and the closing sentence (R5). `SmartDiffConfigurable.content()` adds it first, as a `JBLabel` with `AllIcons.General.Warning`, and a "Report a Problem" link under it that opens `FallbackReport.url` with the title `Features turned off in <IDE>` and a body of the same lines, the IDE and `FallbackReport.pluginVersion()` (R6). The page reads the list when it is created, so it shows the features turned off until the settings dialog opened.

## Tests

| Test | Checks |
| --- | --- |
| `ApiGuardTest` | R2, R3, R7: reasons by kind of error, fixed order, the first reason kept |
| `TurnedOffFeaturesTest` | R1, R4, R5, R6: the heading, lines, closing sentence, no list when all are on, the report's title and body |
| Manual check | R1: the list at the top of the page, with a feature turned off by a test build |
