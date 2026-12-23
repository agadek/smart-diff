package io.github.agadek.smartdiff.engine.api

import java.util.concurrent.CancellationException

/**
 * Runs [engine] the way the host must (technical specification §3.1 rule 4, §9.3): a side over
 * [Limits.maxChars] gives [Status.TOO_LARGE] without calling the engine, an exception other than cancellation becomes a
 * [Status.FAILED] result, and cancellation propagates to the caller.
 */
fun compareSafely(engine: ComparisonEngine, request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
    val largest = maxOf(request.oldText.length, request.newText.length)
    if (largest > request.limits.maxChars) {
        return ComparisonResult.tooLarge(engine, "file has ${grouped(largest)} characters, the limit is ${grouped(request.limits.maxChars)}")
    }
    return try {
        engine.compare(request, cancellation)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ComparisonResult.threw(engine, e.message ?: e.javaClass.simpleName)
    } catch (e: StackOverflowError) {
        ComparisonResult.threw(engine, "stack overflow")
    }
}

/** [n] with thousands separators, the same in every locale, such as `1,200,000` (outline/05 R16). */
fun grouped(n: Int): String = grouped(n.toLong())

/** [n] with thousands separators, as [grouped] for an [Int] does, such as a timeout of `10,000` ms (outline/05 R16). */
fun grouped(n: Long): String = String.format(java.util.Locale.ROOT, "%,d", n)
