package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature

/**
 * Hides the commit checkbox the Changes tree draws on every row, on declaration rows, which are never included in a
 * commit (changes-tree/02 R23). The platform reads a node's `changes.node.hide.checkbox` key from 2025.3; the key's
 * object is internal and missing in 2025.1, so it is looked up by its name, listed in docs/PLATFORM-API.md under
 * [GuardedFeature.DECLARATION_CHECKBOX]. Before 2025.3 there is no such key and the rows keep the checkbox.
 */
internal object DeclarationCheckbox {

    /** The name of the platform's key (`ChangesBrowserNodeKeys.HIDE_INCLUSION_CHECKBOX`). */
    const val HIDE_KEY_NAME = "changes.node.hide.checkbox"

    @Volatile
    private var key: Key<Boolean>? = null

    /**
     * Marks [node] so the tree draws no checkbox for it. The key exists once the platform's renderer has loaded it,
     * which is before a row is drawn, so the lookup is tried again until it is found.
     */
    fun hide(node: ChangesBrowserNode<*>) {
        ApiGuard.run(GuardedFeature.DECLARATION_CHECKBOX, fallback = {}) {
            val hideKey = key ?: find()?.also { key = it } ?: return@run
            if (node.getUserData(hideKey) != true) node.putUserData(hideKey, true)
        }
    }

    @Suppress("DEPRECATION", "UNCHECKED_CAST")
    private fun find(): Key<Boolean>? = Key.findKeyByName(HIDE_KEY_NAME) as Key<Boolean>?

    /** Forgets the key, so each test looks it up again. */
    internal fun resetForTests() {
        key = null
    }
}
