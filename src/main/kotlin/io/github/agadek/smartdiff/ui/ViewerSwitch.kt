package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffTool
import com.intellij.diff.impl.DiffRequestProcessor
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.diff.util.DiffUserDataKeysEx
import com.intellij.openapi.diagnostic.logger
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * Shows a diff window's request in another viewer, as picking it from the window's viewer list does (outline/48 R2,
 * outline/49 R2). The list calls the window's private `DiffRequestProcessor.switchToDiffTool`, which also saves the
 * window's viewer order for its place; no public API reaches it, so it is called by reflection, listed in
 * docs/PLATFORM-API.md under [GuardedFeature.VIEWER_SWITCH].
 */
internal object ViewerSwitch {

    /** The private method the viewer list calls. */
    const val SWITCH_METHOD = "switchToDiffTool"

    /** The place a diff that names none counts as (outline/48 R3). */
    const val DEFAULT_PLACE = "Default"

    private val LOG = logger<ViewerSwitch>()

    @Volatile
    private var method: Method? = null

    /** Switches the viewer of one diff window. */
    fun interface Switch {
        /** Shows the window's request in [tool]'s viewer; the window replaces the current viewer. */
        fun switchTo(tool: DiffTool)
    }

    /**
     * The switch of the diff window whose context is [context], or null when it has none: a diff panel outside a
     * processor, a context that names its tool, or a build in which the processor's method cannot be reached
     * (outline/48 R6).
     */
    fun of(context: DiffContext): Switch? {
        if (context.getUserData(DiffUserDataKeysEx.FORCE_DIFF_TOOL) != null) return null
        return ApiGuard.run(GuardedFeature.VIEWER_SWITCH, fallback = { null }) {
            val processor = processorOf(context) ?: return@run null
            val switch = switchMethod() ?: return@run null
            Switch { tool -> invoke(switch, processor, tool) }
        }
    }

    /** The place a diff names (outline/48 R3): its context's place, or [DEFAULT_PLACE]. */
    fun place(context: DiffContext): String = context.getUserData(DiffUserDataKeys.PLACE)?.takeIf { it.isNotBlank() } ?: DEFAULT_PLACE

    /** The registered tool of class [type], such as the SMART Diff viewer's tool. */
    fun <T : DiffTool> tool(type: Class<T>): T? = DiffTool.EP_NAME.extensionList.filterIsInstance(type).firstOrNull()

    /** The processor whose inner context [context] is, through the context's outer instance field. */
    private fun processorOf(context: DiffContext): DiffRequestProcessor? {
        var type: Class<*>? = context.javaClass
        while (type != null && type != Any::class.java) {
            for (field in type.declaredFields) {
                if (DiffRequestProcessor::class.java.isAssignableFrom(field.type)) {
                    return read(field, context) as? DiffRequestProcessor
                }
            }
            type = type.superclass
        }
        return null
    }

    private fun read(field: Field, owner: Any): Any? = try {
        field.isAccessible = true
        field.get(owner)
    } catch (e: ReflectiveOperationException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    private fun switchMethod(): Method? {
        method?.let { return it }
        return try {
            DiffRequestProcessor::class.java.getDeclaredMethod(SWITCH_METHOD, DiffTool::class.java)
                .also { it.isAccessible = true }
                .also { method = it }
        } catch (e: ReflectiveOperationException) {
            null
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun invoke(switch: Method, processor: DiffRequestProcessor, tool: DiffTool) {
        ApiGuard.run(GuardedFeature.VIEWER_SWITCH, fallback = {}) {
            try {
                switch.invoke(processor, tool)
            } catch (e: InvocationTargetException) {
                // The window's own failure while it shows the request again; the plugin's part worked, so the switch stays on.
                LOG.warn("The diff window could not switch its viewer (outline/48)", e.targetException)
            } catch (e: ReflectiveOperationException) {
                ApiGuard.turnOff(GuardedFeature.VIEWER_SWITCH, e)
            }
        }
    }
}
