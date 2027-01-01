package io.github.rajumark.kazoo.safeemit

import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory1
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory2
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap
import org.jetbrains.kotlin.diagnostics.KtDiagnosticsContainer
import org.jetbrains.kotlin.diagnostics.Severity
import org.jetbrains.kotlin.diagnostics.SourceElementPositioningStrategies
import org.jetbrains.kotlin.diagnostics.rendering.BaseDiagnosticRendererFactory
import org.jetbrains.kotlin.diagnostics.rendering.CommonRenderers

/** The five Kazoo Safe Emit rules. The id is what @Suppress("...") and the severity options use. */
enum class FlowRule(val id: String, val shortName: String) {
    CONTEXT_VIOLATION("FLOW_EMIT_CONTEXT_VIOLATION", "context"),
    OTHER_COROUTINE("FLOW_EMIT_FROM_OTHER_COROUTINE", "other-coroutine"),
    EMIT_AFTER_CAUGHT("FLOW_EMIT_AFTER_CAUGHT_EMISSION", "emit-after-catch"),
    EXCEPTION_TRANSPARENCY("FLOW_EXCEPTION_TRANSPARENCY", "exception-transparency"),
    UNRESOLVED_LAMBDA("FLOW_EMIT_IN_UNRESOLVED_LAMBDA", "unresolved-lambda");

    companion object {
        fun parse(name: String): FlowRule? =
            entries.firstOrNull { it.id.equals(name, ignoreCase = true) || it.shortName.equals(name, ignoreCase = true) }
    }
}

enum class Level { ERROR, WARNING, OFF }

/**
 * Each rule exists as an error and a warning factory with the same id, so the chosen severity doesn't change how
 * the diagnostic is named or suppressed.
 */
object SafeEmitErrors : KtDiagnosticsContainer() {
    private fun <A, B> f2(rule: FlowRule, severity: Severity) = KtDiagnosticFactory2<A, B>(
        rule.id, severity, SourceElementPositioningStrategies.DEFAULT, PsiElement::class, SafeEmitRenderers,
    )
    private fun <A> f1(rule: FlowRule, severity: Severity) = KtDiagnosticFactory1<A>(
        rule.id, severity, SourceElementPositioningStrategies.DEFAULT, PsiElement::class, SafeEmitRenderers,
    )

    val CONTEXT_VIOLATION = FlowRule.CONTEXT_VIOLATION.let { f2<String, String>(it, Severity.ERROR) to f2<String, String>(it, Severity.WARNING) }
    val OTHER_COROUTINE = FlowRule.OTHER_COROUTINE.let { f2<String, String>(it, Severity.ERROR) to f2<String, String>(it, Severity.WARNING) }
    val EMIT_AFTER_CAUGHT = FlowRule.EMIT_AFTER_CAUGHT.let { f1<String>(it, Severity.ERROR) to f1<String>(it, Severity.WARNING) }
    val EXCEPTION_TRANSPARENCY = FlowRule.EXCEPTION_TRANSPARENCY.let { f1<String>(it, Severity.ERROR) to f1<String>(it, Severity.WARNING) }
    val UNRESOLVED_LAMBDA = FlowRule.UNRESOLVED_LAMBDA.let { f2<String, String>(it, Severity.ERROR) to f2<String, String>(it, Severity.WARNING) }

    override fun getRendererFactory(): BaseDiagnosticRendererFactory = SafeEmitRenderers
}

private const val CONTEXT_TEXT =
    "Flow context preservation is violated: {0} runs inside ''{1}'', which changes the coroutine context. " +
        "At run time this throws IllegalStateException(\"Flow invariant is violated\"). " +
        "Move the emission out of the block, or use flowOn() to change the upstream context."
private const val OTHER_TEXT =
    "Flow context preservation is violated: {0} runs in a coroutine started by ''{1}'', not in the collector''s coroutine. " +
        "At run time this throws IllegalStateException(\"Emission from another coroutine is detected\"). " +
        "Use channelFlow with send() for concurrent emissions, or transformLatest instead of collectLatest."
private const val AFTER_CAUGHT_TEXT =
    "Flow exception transparency is violated: {0}. " +
        "If a downstream collector throws, the later emission throws IllegalStateException(\"Flow exception transparency is violated\"). " +
        "Use the catch operator instead."
private const val TRANSPARENCY_TEXT =
    "Flow exception transparency: emit() is wrapped in {0}, which also catches exceptions thrown by downstream collectors " +
        "(including cancellation and take()/first() aborts). Rethrow them, or use the catch operator."
private const val UNRESOLVED_TEXT =
    "{0} runs inside a non-inline lambda passed to ''{1}''; Kazoo Safe Emit cannot prove it runs in the collector''s context."

object SafeEmitRenderers : BaseDiagnosticRendererFactory() {
    override val MAP by KtDiagnosticFactoryToRendererMap("KazooSafeEmit") { map ->
        with(SafeEmitErrors) {
            listOf(CONTEXT_VIOLATION to CONTEXT_TEXT, OTHER_COROUTINE to OTHER_TEXT, UNRESOLVED_LAMBDA to UNRESOLVED_TEXT).forEach { (pair, text) ->
                map.put(pair.first, text, CommonRenderers.STRING, CommonRenderers.STRING)
                map.put(pair.second, text, CommonRenderers.STRING, CommonRenderers.STRING)
            }
            listOf(EMIT_AFTER_CAUGHT to AFTER_CAUGHT_TEXT, EXCEPTION_TRANSPARENCY to TRANSPARENCY_TEXT).forEach { (pair, text) ->
                map.put(pair.first, text, CommonRenderers.STRING)
                map.put(pair.second, text, CommonRenderers.STRING)
            }
        }
    }
}
