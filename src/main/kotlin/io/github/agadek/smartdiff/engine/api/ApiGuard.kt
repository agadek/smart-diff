package io.github.agadek.smartdiff.engine.api

import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * A feature that needs an experimental, internal or optional-plugin API listed in `docs/PLATFORM-API.md`
 * (platform/01 R6, R10). [api] names that API in the warning [ApiGuard] logs when it turns the feature off.
 */
enum class GuardedFeature(val displayName: String, val api: String) {
    SCALA_PROVIDER("the Scala declaration provider", "the Scala plugin PSI"),
    PYTHON_PROVIDER("the Python declaration provider", "the Python plugin PSI"),
    RUST_PROVIDER("the Rust declaration provider", "the Rust plugin PSI"),
    JAVASCRIPT_PROVIDER("the JavaScript and TypeScript declaration provider", "the JavaScript plugin PSI"),
    GO_PROVIDER("the Go declaration provider", "the Go plugin PSI"),
    CSS_PROVIDER("the CSS, SCSS and Less declaration provider", "the CSS plugin PSI"),
    PHP_PROVIDER("the PHP declaration provider", "the PHP plugin PSI"),
    SQL_PROVIDER("the SQL declaration provider", "the Database Tools and SQL plugin PSI"),
    MARKDOWN_PROVIDER("the Markdown declaration provider", "the experimental Markdown front matter PSI"),
    KOTLIN_REFERENCES("Kotlin rename usages", "the Kotlin plugin PSI"),
    SCALA_REFERENCES("Scala rename usages", "the Scala plugin PSI"),
    PYTHON_REFERENCES("Python rename usages", "the Python plugin PSI"),
    RUST_REFERENCES("Rust rename usages", "the Rust plugin PSI"),
    JAVASCRIPT_REFERENCES("JavaScript and TypeScript rename usages", "the JavaScript plugin PSI"),
    GO_REFERENCES("Go rename usages", "the Go plugin PSI"),
    PHP_REFERENCES("PHP rename usages", "the PHP plugin PSI"),
    SQL_REFERENCES("SQL rename usages", "the Database Tools and SQL plugin PSI"),
    CHANGES_TREE_HOOK("the Changes tree summaries", "the experimental Changes view API"),
    REVIEW_TREE_HOOK("the Git log and pull request tree summaries", "the changes tree, Git or collaboration tools API"),
    REVIEW_ACROSS_FILES("review navigation into the next file", "the diff window's file navigation actions"),
    REVIEW_COMMENTS("pull request comments in the outline", "the collaboration tools' editor review model"),
    REVIEW_THREADS_GITHUB("pull request thread details in the outline", "the GitHub plugin's review thread view models"),
    REVIEW_THREADS_GITLAB("merge request thread details in the outline", "the GitLab plugin's discussion view models"),
    REVIEW_THREAD_TEXT("the review thread previews' comment text", "the GitHub or GitLab plugin's comment body view models"),
    REVIEW_THREAD_ACTIONS_GITHUB("resolving and replying to pull request threads from the outline", "the GitHub plugin's review thread view models and inlays"),
    REVIEW_THREAD_ACTIONS_GITLAB("resolving and replying to merge request threads from the outline", "the GitLab plugin's discussion view models and inlays"),
    DECLARATION_CHECKBOX("hiding the commit checkbox on declaration rows", "the Changes tree's key that hides a row's checkbox"),
    VIEWER_SWITCH("switching to the SMART Diff viewer from the outline", "the diff window's private viewer switch"),
    GIT_LOG_COLUMN("the SMART Diff column of the Git log", "the Git log's experimental column API"),
    VIEWED_FILES("the Viewed ticks of fully reviewed files", "the pull or merge request's change list view model"),
    EDITOR_LETTER_KEYS("the J and K review keys in read-only editors", "the platform's setting for letter shortcuts in a text component"),
    CONFLICTS_DIALOG("the conflict summaries in the Conflicts dialog", "the Conflicts dialog's file tree"),
}

/**
 * Turns off, for the rest of the IDE session, only the feature whose platform or plugin API is missing or changed
 * (platform/01 R10 to R15). It catches [LinkageError] alone: it is not an [Exception], so the plugin's other catch blocks
 * miss it, while cancellation and every other failure pass through unchanged.
 *
 * It depends on nothing in the plugin or the IntelliJ Platform (technical specification §2); the plugin connects
 * [reporter] to its log, which reports a warning, never an error, so no IDE error report opens (R14).
 */
object ApiGuard {

    private val off: MutableSet<GuardedFeature> = Collections.newSetFromMap(ConcurrentHashMap())

    /** Why each turned-off feature is off, in words for the settings page (platform/02 R2). */
    private val reasons = ConcurrentHashMap<GuardedFeature, String>()

    /** A feature turned off in this IDE session, with the reason the settings page gives (platform/02 R1, R2). */
    data class TurnedOff(val feature: GuardedFeature, val reason: String)

    /** Where the one warning per turned-off feature goes; the plugin sets it to `Logger.warn`. */
    @Volatile
    var reporter: (String) -> Unit = { message -> java.util.logging.Logger.getLogger("SMART Diff").warning(message) }

    /** Whether [feature] is still on in this IDE session. */
    fun isOn(feature: GuardedFeature): Boolean = feature !in off

    /** The features turned off in this IDE session, in the order [GuardedFeature] lists them (platform/02 R1, R3). */
    fun turnedOff(): List<TurnedOff> =
        GuardedFeature.entries.filter { it in off }.map { TurnedOff(it, reasons[it] ?: reason(null)) }

    /**
     * [fallback] when [feature] is off; otherwise [block], or [fallback] after turning the feature off when [block] meets
     * a missing class, method or field, or an incompatible change to one (R10).
     */
    fun <T> run(feature: GuardedFeature, fallback: () -> T, block: () -> T): T {
        if (feature in off) return fallback()
        return try {
            block()
        } catch (e: LinkageError) {
            turnOff(feature, e)
            fallback()
        }
    }

    /** Turns [feature] off and logs the warning once, naming the API and the feature (R10). */
    fun turnOff(feature: GuardedFeature, error: Throwable) {
        reasons.putIfAbsent(feature, reason(error))
        if (off.add(feature)) {
            reporter("SMART Diff turned off ${feature.displayName}: ${feature.api} is not available in this IDE ($error).")
        }
    }

    /** Turns every feature on again, so each test starts from a fresh IDE session. */
    internal fun resetForTests() {
        off.clear()
        reasons.clear()
    }

    /** What went wrong, in plain words: the kind of [error], never its message, which names internal classes (platform/02 R2). */
    fun reason(error: Throwable?): String = when (error) {
        is NoSuchMethodError, is AbstractMethodError -> "a method it calls is missing"
        is NoSuchFieldError -> "a field it reads is missing"
        is NoClassDefFoundError, is ClassNotFoundException -> "a class it needs was not found"
        is IncompatibleClassChangeError -> "an API it uses has changed"
        else -> "an API it uses failed"
    }
}
