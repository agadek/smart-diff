package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature

/**
 * Hides the commit checkbox the Changes tree draws on every row, on declaration rows, which are never included in a
 * commit (changes-tree/02 R23). From 2025.3 the platform's renderer reads `ChangesBrowserNodeKeys.HIDE_INCLUSION_CHECKBOX`
 * on a node; that object is internal and missing in 2025.1 and 2025.2, so it is read by reflection from the class loader
 * of the platform's tree nodes, listed in docs/PLATFORM-API.md under [GuardedFeature.DECLARATION_CHECKBOX]. Without
 * it the rows keep the checkbox.
 */
internal object DeclarationCheckbox {

    /** The platform's internal object that holds the key, from 2025.3. */
    const val KEYS_CLASS = "com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeKeys"

    /** The key's field in [KEYS_CLASS]. */
    const val KEY_FIELD = "HIDE_INCLUSION_CHECKBOX"

    /** Finds the platform's key, or null when this build has none; tests replace it. */
    internal var lookup: () -> Key<Boolean>? = ::platformKey

    @Volatile
    private var looked = false

    @Volatile
    private var key: Key<Boolean>? = null

    /** Marks [node] so the tree draws no checkbox for it. The key is looked up once. */
    fun hide(node: ChangesBrowserNode<*>) {
        ApiGuard.run(GuardedFeature.DECLARATION_CHECKBOX, fallback = {}) {
            if (!looked) {
                key = lookup()
                looked = true
            }
            val hideKey = key ?: return@run
            if (node.getUserData(hideKey) != true) node.putUserData(hideKey, true)
        }
    }

    private fun platformKey(): Key<Boolean>? = try {
        val keys = Class.forName(KEYS_CLASS, true, ChangesBrowserNode::class.java.classLoader)
        @Suppress("UNCHECKED_CAST")
        keys.getField(KEY_FIELD).get(null) as? Key<Boolean>
    } catch (e: ReflectiveOperationException) {
        null
    } catch (e: ClassCastException) {
        null
    }

    /** Forgets the key and restores the platform lookup, so each test looks it up again. */
    internal fun resetForTests(lookup: () -> Key<Boolean>? = ::platformKey) {
        this.lookup = lookup
        looked = false
        key = null
    }
}
