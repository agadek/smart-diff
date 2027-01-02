package io.github.agadek.smartdiff.ui.review

import java.lang.reflect.Proxy

/**
 * A fake of the plugin interface [type] that answers only the getters in [answers], by method name; every other method,
 * a writing one included, fails the test (outline/29 R21).
 */
internal fun <T> fake(type: Class<T>, answers: Map<String, Any?>): T = type.cast(
    Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
        when (method.name) {
            "toString" -> "fake ${type.simpleName}"
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.get(0)
            in answers -> answers[method.name].let { if (it is FakeCall) it.block() else it }
            else -> throw UnsupportedOperationException("${type.simpleName}.${method.name} is not read by the thread sources")
        }
    },
)

/** An answer of [fake] that runs [block] on each call, for the writing methods outline/64 calls. */
internal class FakeCall(val block: () -> Any?)
