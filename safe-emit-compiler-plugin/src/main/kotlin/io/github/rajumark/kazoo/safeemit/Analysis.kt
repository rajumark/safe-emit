@file:OptIn(org.jetbrains.kotlin.fir.symbols.SymbolInternals::class)

package io.github.rajumark.kazoo.safeemit

import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.declarations.FirAnonymousFunction
import org.jetbrains.kotlin.fir.declarations.FirDeclaration
import org.jetbrains.kotlin.fir.declarations.FirDeclarationOrigin
import org.jetbrains.kotlin.fir.declarations.FirFunction
import org.jetbrains.kotlin.fir.declarations.InlineStatus
import org.jetbrains.kotlin.fir.expressions.FirAnonymousFunctionExpression
import org.jetbrains.kotlin.fir.expressions.FirCatch
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirPropertyAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirResolvedQualifier
import org.jetbrains.kotlin.fir.expressions.FirSmartCastExpression
import org.jetbrains.kotlin.fir.expressions.FirThisReceiverExpression
import org.jetbrains.kotlin.fir.expressions.FirThrowExpression
import org.jetbrains.kotlin.fir.expressions.FirTryExpression
import org.jetbrains.kotlin.fir.expressions.FirWrappedArgumentExpression
import org.jetbrains.kotlin.fir.expressions.arguments
import org.jetbrains.kotlin.fir.expressions.resolvedArgumentMapping
import org.jetbrains.kotlin.fir.references.FirResolvedNamedReference
import org.jetbrains.kotlin.fir.resolve.toRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.FirBasedSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirCallableSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirReceiverParameterSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirValueParameterSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirVariableSymbol
import org.jetbrains.kotlin.fir.declarations.FirProperty
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.type
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.text

// ---------------------------------------------------------------------------------------------
// Core vocabulary
internal val DEBUG = System.getenv("SAFE_EMIT_DEBUG") != null

/** Research instrumentation: total time spent in the checker, shared across class loaders via system properties. */
internal val PROFILE = System.getProperty("kazoo.safeemit.profile") == "true"

/**
 * Evaluation-only switches (system property `kazoo.safeemit.ablate`, comma-separated) that turn off one part of the
 * analysis so its contribution can be measured. Not a user option; unset by default.
 *  - `summaries`: don't look into the bodies of user functions (emits-to-parameter and lambda-use summaries).
 *  - `lambdas`: no receiver aliases, stored lambdas or local functions that capture a collector.
 *  - `exceptions`: no try/catch/finally, runCatching or withTimeoutOrNull checks.
 */
internal object Ablation {
    private val parts = (System.getProperty("kazoo.safeemit.ablate") ?: "").split(',').map { it.trim() }.toSet()
    val noSummaries = "summaries" in parts
    val noLambdas = "lambdas" in parts
    val noExceptions = "exceptions" in parts
}
internal fun profileCounter(): java.util.concurrent.atomic.AtomicLong =
    System.getProperties().computeIfAbsent("kazoo.safeemit.nanos") { java.util.concurrent.atomic.AtomicLong() } as java.util.concurrent.atomic.AtomicLong
// ---------------------------------------------------------------------------------------------

/** Where a FlowCollector value comes from: the receiver of a function/lambda, or a value parameter. */
sealed class CollectorRef {
    abstract val owner: FirBasedSymbol<*>

    data class Receiver(override val owner: FirBasedSymbol<*>) : CollectorRef()
    data class Parameter(val parameter: FirValueParameterSymbol) : CollectorRef() {
        override val owner: FirBasedSymbol<*> get() = parameter.containingDeclarationSymbol
    }

    /** A collector read from a variable or property (`val out = this`, a class field, ...). */
    data class Variable(val variable: FirVariableSymbol<*>) : CollectorRef() {
        override val owner: FirBasedSymbol<*> get() = variable
        val isLocal: Boolean get() = variable.callableId?.isLocal ?: true
    }
}

/** An emission point: a call that (directly or through a helper) emits to [collector]. */
data class Emission(val collector: CollectorRef, val description: String)

/** The effect a lambda boundary has on the coroutine context, ordered by severity. */
enum class EffectKind { SAME, UNKNOWN, CONTEXT_SWITCH, NEW_COROUTINE }

data class Effect(val kind: EffectKind, val label: String) {
    val isViolation get() = kind == EffectKind.CONTEXT_SWITCH || kind == EffectKind.NEW_COROUTINE

    companion object {
        val SAME = Effect(EffectKind.SAME, "")
        fun worst(a: Effect, b: Effect) = if (b.kind.ordinal > a.kind.ordinal) b else a
    }
}

// ---------------------------------------------------------------------------------------------
// Shared helpers over FIR
// ---------------------------------------------------------------------------------------------

internal fun FirFunctionCall.resolvedCallable(): FirCallableSymbol<*>? =
    (calleeReference as? FirResolvedNamedReference)?.resolvedSymbol as? FirCallableSymbol<*>

internal fun FirCallableSymbol<*>.fqKey(): String = callableId?.asSingleFqName()?.asString() ?: ""

internal fun FirExpression.unwrapArg(): FirExpression {
    var e: FirExpression = this
    while (true) {
        e = when (e) {
            is FirWrappedArgumentExpression -> e.expression
            is FirSmartCastExpression -> e.originalExpression
            else -> {
                // SAM conversions and similar wrappers expose the wrapped expression as `expression`.
                val inner = runCatching {
                    e.javaClass.methods.firstOrNull { it.name == "getExpression" && it.parameterCount == 0 }
                        ?.invoke(e) as? FirExpression
                }.getOrNull()
                if (inner != null && inner !== e && e.javaClass.simpleName.contains("Conversion")) inner else return e
            }
        }
    }
}

internal fun FirExpression.asLambda(): FirAnonymousFunction? =
    (unwrapArg() as? FirAnonymousFunctionExpression)?.anonymousFunction

internal fun ConeKotlinType.classKey(session: FirSession): String? =
    (fullyExpandedType(session) as? ConeClassLikeType)?.lookupTag?.classId?.asSingleFqName()?.asString()

internal fun ConeKotlinType.isSubtypeOfClass(session: FirSession, target: org.jetbrains.kotlin.name.ClassId): Boolean {
    val expanded = fullyExpandedType(session)
    val classId = (expanded as? ConeClassLikeType)?.lookupTag?.classId ?: return false
    if (classId == target) return true
    val symbol = expanded.toRegularClassSymbol(session) ?: return false
    val seen = HashSet<Any>()
    fun walk(types: List<ConeKotlinType>): Boolean = types.any { t ->
        val id = (t.fullyExpandedType(session) as? ConeClassLikeType)?.lookupTag?.classId
        when {
            id == null || !seen.add(id) -> false
            id == target -> true
            else -> t.toRegularClassSymbol(session)?.let { walk(it.resolvedSuperTypes) } ?: false
        }
    }
    return walk(symbol.resolvedSuperTypes)
}

/**
 * A collector whose emit() is guarded by SafeCollector's context checks. MutableSharedFlow / MutableStateFlow are
 * FlowCollectors too, but a hot flow accepts emissions from any context, so they are excluded.
 */
internal fun ConeKotlinType.isFlowCollector(session: FirSession): Boolean =
    isSubtypeOfClass(session, FlowModel.FLOW_COLLECTOR) && !isSubtypeOfClass(session, FlowModel.MUTABLE_SHARED_FLOW)

/** Resolve where a FlowCollector-typed expression comes from. */
internal fun FirExpression.collectorRef(): CollectorRef? {
    // Only look through argument wrappers and smart casts. A SAM conversion (a plain function passed where a
    // FlowCollector is expected) is not a flow's collector, so it is never tracked.
    var e: FirExpression = this
    while (true) {
        e = when (e) {
            is FirWrappedArgumentExpression -> e.expression
            is FirSmartCastExpression -> e.originalExpression
            else -> break
        }
    }
    return when (e) {
        is FirThisReceiverExpression -> when (val bound = e.calleeReference.boundSymbol) {
            is FirReceiverParameterSymbol -> CollectorRef.Receiver(bound.containingDeclarationSymbol)
            null -> null
            else -> CollectorRef.Receiver(bound)
        }
        is FirQualifiedAccessExpression -> {
            val symbol = (e.calleeReference as? FirResolvedNamedReference)?.resolvedSymbol
            when (symbol) {
                is FirValueParameterSymbol -> CollectorRef.Parameter(symbol)
                is FirVariableSymbol<*> -> CollectorRef.Variable(symbol)
                else -> null
            }?.takeIf { e.resolvedType !is org.jetbrains.kotlin.fir.types.ConeErrorType }
        }
        else -> null
    }
}

internal fun KtSourceElement?.shortText(max: Int = 60): String {
    val t = this?.text?.toString()?.replace(Regex("\\s+"), " ") ?: return "?"
    return if (t.length > max) t.take(max - 1) + "…" else t
}

internal fun FirFunctionSymbol<*>.isSuspendFunction(): Boolean = resolvedStatus.isSuspend

internal fun FirFunctionSymbol<*>.sourceFunction(): FirFunction? =
    if (origin == FirDeclarationOrigin.Source) (fir as? FirFunction)?.takeIf { it.body != null } else null

/** Does [root] (a subtree) contain [target] by identity? Used to match a lambda to the call it's passed to. */
internal fun containsElement(root: FirElement, target: FirElement, depthLimit: Int = 4): Boolean {
    if (root === target) return true
    if (depthLimit == 0) return false
    var found = false
    root.acceptChildren(object : FirVisitorVoid() {
        override fun visitElement(element: FirElement) {
            if (found) return
            if (element === target) { found = true; return }
            if (element is FirAnonymousFunction) return
            if (containsElement(element, target, depthLimit - 1)) found = true
        }
    })
    return found
}

// ---------------------------------------------------------------------------------------------
// Classifying the call a lambda is passed to
// ---------------------------------------------------------------------------------------------

class LambdaClassifier(
    private val session: FirSession,
    private val summaries: InterproceduralSummaries,
    private val options: SafeEmitOptions,
) {

    /** The effect of running [lambda]'s body, given that it's an argument of [call]. */
    fun classify(call: FirFunctionCall, lambda: FirAnonymousFunction): Effect {
        val callee = call.resolvedCallable() ?: return Effect(EffectKind.UNKNOWN, "?")
        val key = callee.fqKey()
        val name = callee.callableId?.callableName?.asString() ?: "?"
        when (key) {
            in options.contextSwitching -> {
                val contextArg = call.arguments.firstOrNull { it.asLambda() == null } ?: call.extensionReceiver
                return if (contextArg != null && isCurrentContext(contextArg)) Effect.SAME
                else if (name == "invoke") Effect(EffectKind.CONTEXT_SWITCH, "${contextArg?.source.shortText() ?: "dispatcher"} { }")
                else Effect(EffectKind.CONTEXT_SWITCH, "$name(${contextArg?.source.shortText() ?: ""})")
            }
            in options.newCoroutine -> return Effect(EffectKind.NEW_COROUTINE, name)
            in options.sameCoroutine -> return Effect.SAME
        }
        if (lambda.inlineStatus == InlineStatus.Inline) return Effect.SAME
        // A non-inline (or crossinline) lambda: look inside the callee if we have its source.
        val calleeFunction = callee as? FirFunctionSymbol<*>
        val parameter = call.resolvedArgumentMapping?.entries
            ?.firstOrNull { (arg, _) -> arg.asLambda() === lambda }?.value?.symbol
        if (calleeFunction != null && parameter != null) {
            summaries.lambdaEffect(calleeFunction, parameter, this)?.let { effect ->
                return if (effect.isViolation) effect.copy(label = "$name → ${effect.label}") else effect
            }
        }
        return Effect(EffectKind.UNKNOWN, name)
    }

    private fun isCurrentContext(arg: FirExpression): Boolean {
        val e = arg.unwrapArg()
        val key = when (e) {
            is FirFunctionCall -> e.resolvedCallable()?.fqKey()
            is FirPropertyAccessExpression -> ((e.calleeReference as? FirResolvedNamedReference)?.resolvedSymbol as? FirCallableSymbol<*>)?.fqKey()
            is FirResolvedQualifier -> e.qualifierSymbol?.classId?.asSingleFqName()?.asString()
            else -> null
        }
        return key != null && key in FlowModel.CURRENT_CONTEXT_EXPRESSIONS
    }
}

// ---------------------------------------------------------------------------------------------
// The checker logic, run for every function call
// ---------------------------------------------------------------------------------------------

class FlowEmissionAnalysis(
    private val session: FirSession,
    private val options: SafeEmitOptions,
    private val summaries: InterproceduralSummaries,
) {
    private val classifier = LambdaClassifier(session, summaries, options)


    fun analyze(call: FirFunctionCall, context: CheckerContext, reporter: DiagnosticReporter) {
        if (!PROFILE) return analyzeInner(call, context, reporter)
        val start = System.nanoTime()
        try { analyzeInner(call, context, reporter) } finally { profileCounter().addAndGet(System.nanoTime() - start) }
    }

    private fun analyzeInner(call: FirFunctionCall, context: CheckerContext, reporter: DiagnosticReporter) {
        if (DEBUG) System.err.println("Kazoo Safe Emit: call ${call.resolvedCallable()?.fqKey()} recv=${call.dispatchReceiver?.resolvedType} ext=${call.extensionReceiver?.resolvedType} dr=${call.dispatchReceiver?.let { it::class.simpleName }} ref=${call.dispatchReceiver?.collectorRef()}")
        var emission = emissionOf(call) ?: return
        if (DEBUG) System.err.println("Kazoo Safe Emit: emission $emission; elements=" + context.containingElements.map { it::class.simpleName })
        val elements = context.containingElements
        val callIndex = elements.indexOfLast { it === call }.let { if (it < 0) elements.size else it }
        val source = call.calleeReference.source ?: call.source

        // A collector read from a variable: stop where that variable is in scope (its declaring function),
        // or at the enclosing named function for properties.
        val variableBoundary = (emission.collector as? CollectorRef.Variable)?.let { ref ->
            val declOffset = ref.variable.source?.startOffset
            (callIndex - 1 downTo 0).firstOrNull { k ->
                val f = elements[k] as? FirFunction ?: return@firstOrNull false
                if (ref.isLocal && declOffset != null) {
                    val src = f.source ?: return@firstOrNull false
                    declOffset in src.startOffset until src.endOffset
                } else f !is FirAnonymousFunction
            } ?: -1
        } ?: -1

        var reportedException = false
        var i = callIndex - 1
        while (i >= 0) {
            val element = elements[i]
            if (i == variableBoundary) break
            if (DEBUG) System.err.println("Kazoo Safe Emit:   [$i] ${element::class.simpleName} isOwner=${(element as? FirFunction)?.symbol == emission.collector.owner}")
            if (element is FirFunction && element.symbol == emission.collector.owner) {
                // Receiver aliasing: `collector.run { emit() }`, `with(collector) { ... }`, `runCatching { }` on an
                // implicit FlowCollector receiver. The lambda's receiver *is* the outer collector, so keep walking.
                val alias = (element as? FirAnonymousFunction)?.takeIf { !Ablation.noLambdas }?.let { aliasOfReceiverLambda(elements, i, it) } ?: break
                emission = emission.copy(collector = alias)
            }
            when (element) {
                is FirAnonymousFunction -> {
                    // If the compiler could not resolve this lambda's receiver, `emit` may have been bound to an
                    // outer collector only as error recovery. Stay silent rather than guess.
                    if (element.receiverParameter?.typeRef?.coneType?.hasErrorDeep() == true) return
                    val ownerCall = findOwningCall(elements, i, element)
                    if (ownerCall != null && (ownerCall.calleeReference !is FirResolvedNamedReference ||
                            ownerCall.resolvedType.hasErrorDeep() ||
                            ownerCall.extensionReceiver?.resolvedType?.hasErrorDeep() == true)) return
                    if (ownerCall == null) {
                        // `val push: suspend (Int) -> Unit = { emit(it) }` and later `withContext(IO) { push(1) }`
                        val stored = if (Ablation.noLambdas) null else storedLambdaEffect(elements, i, element)
                        if (stored != null) {
                            if (stored.kind != EffectKind.SAME) {
                                report(reporter, context, source, emission, stored)
                                if (stored.isViolation || stored.kind == EffectKind.UNKNOWN) return
                            }
                            i--
                            continue
                        }
                    }
                    if (DEBUG) System.err.println("Kazoo Safe Emit:     owner call ${ownerCall?.resolvedCallable()?.fqKey()} effect=${ownerCall?.let { classifier.classify(it, element) }}")
                    if (ownerCall == null) {
                        report(reporter, context, source, emission, Effect(EffectKind.UNKNOWN, "a lambda"))
                        return
                    }
                    val callee = ownerCall.resolvedCallable()
                    if (!Ablation.noExceptions && !reportedException && callee != null && callee.fqKey() in FlowModel.CATCHING_INLINE) {
                        report1(FlowRule.EXCEPTION_TRANSPARENCY, SafeEmitErrors.EXCEPTION_TRANSPARENCY, source,
                            "${callee.callableId?.callableName?.asString()} { }", context, reporter)
                        reportedException = true
                    }
                    val effect = classifier.classify(ownerCall, element)
                    if (effect.kind != EffectKind.SAME) {
                        report(reporter, context, source, emission, effect)
                        if (effect.isViolation || effect.kind == EffectKind.UNKNOWN) return
                    }
                }
                is FirFunction, is FirDeclaration -> return // local function or class: the collector escapes
                is FirTryExpression -> {
                    if (Ablation.noExceptions) { i--; continue }
                    val next = elements.getOrNull(i + 1)
                    if (!reportedException && next === element.tryBlock) {
                        reportedException = checkTry(element, emission, source, context, reporter)
                    } else if (!reportedException && next != null && next === element.finallyBlock &&
                        blockEmitsTo(element.tryBlock, emission.collector)
                    ) {
                        report1(FlowRule.EMIT_AFTER_CAUGHT, SafeEmitErrors.EMIT_AFTER_CAUGHT, source, "this emission in 'finally' runs after an emit() in the try block may have thrown", context, reporter)
                        reportedException = true
                    }
                }
            }
            i--
        }
    }

    private fun report2(rule: FlowRule, pair: Pair<org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory2<String, String>, org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory2<String, String>>,
                        source: KtSourceElement?, a: String, b: String, context: CheckerContext, reporter: DiagnosticReporter) {
        when (options.level(rule)) {
            Level.ERROR -> reporter.reportOn(source, pair.first, a, b, context)
            Level.WARNING -> reporter.reportOn(source, pair.second, a, b, context)
            Level.OFF -> {}
        }
    }

    private fun report1(rule: FlowRule, pair: Pair<org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory1<String>, org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory1<String>>,
                        source: KtSourceElement?, a: String, context: CheckerContext, reporter: DiagnosticReporter) {
        when (options.level(rule)) {
            Level.ERROR -> reporter.reportOn(source, pair.first, a, context)
            Level.WARNING -> reporter.reportOn(source, pair.second, a, context)
            Level.OFF -> {}
        }
    }

    private fun report(reporter: DiagnosticReporter, context: CheckerContext, source: KtSourceElement?, emission: Emission, effect: Effect) {
        if (DEBUG) System.err.println("Kazoo Safe Emit: report ${effect.kind} at ${source?.kind} ${source?.startOffset} reporter=${reporter::class.qualifiedName} suppressedErr=${context.allErrorsSuppressed}")
        when (effect.kind) {
            EffectKind.CONTEXT_SWITCH ->
                report2(FlowRule.CONTEXT_VIOLATION, SafeEmitErrors.CONTEXT_VIOLATION, source, emission.description, effect.label, context, reporter)
            EffectKind.NEW_COROUTINE ->
                report2(FlowRule.OTHER_COROUTINE, SafeEmitErrors.OTHER_COROUTINE, source, emission.description, effect.label, context, reporter)
            EffectKind.UNKNOWN ->
                report2(FlowRule.UNRESOLVED_LAMBDA, SafeEmitErrors.UNRESOLVED_LAMBDA, source, emission.description, effect.label, context, reporter)
            EffectKind.SAME -> {}
        }
    }

    private fun aliasOfReceiverLambda(elements: List<FirElement>, index: Int, lambda: FirAnonymousFunction): CollectorRef? {
        if (lambda.inlineStatus != InlineStatus.Inline) return null
        val receiverType = lambda.receiverParameter?.typeRef?.coneType ?: return null
        if (!receiverType.isFlowCollector(session)) return null
        val ownerCall = findOwningCall(elements, index, lambda) ?: return null
        val candidates = listOfNotNull(ownerCall.extensionReceiver) + ownerCall.arguments.filter { it.asLambda() == null }
        return candidates.firstOrNull { it.resolvedType.isFlowCollector(session) }?.collectorRef()
    }

    /** Returns true when a diagnostic was reported. */
    private fun checkTry(
        tryExpression: FirTryExpression, emission: Emission, source: KtSourceElement?,
        context: CheckerContext, reporter: DiagnosticReporter,
    ): Boolean {
        // Look at every catch clause and report the strongest finding once. An earlier narrow clause (even one that
        // rethrows) doesn't protect a later broad clause: any other downstream exception still reaches it.
        var rank = 0
        var text = ""
        fun consider(r: Int, t: String) { if (r > rank) { rank = r; text = t } }
        for (catch in tryExpression.catches) {
            val typeKey = catch.parameter.returnTypeRef.coneType.classKey(session) ?: continue
            val shortType = typeKey.substringAfterLast('.')
            val broad = typeKey in FlowModel.BROAD_CATCH_TYPES
            // A catch clause that emits again can run after the emit() in the try has thrown. With a broad type
            // (Exception, Throwable, CancellationException, ...) that happens on any downstream failure, cancellation
            // or take()/first(): an error. With a narrow type it needs the collector to throw that type: a warning.
            if (blockEmitsTo(catch.block, emission.collector)) {
                if (broad) consider(3, "the 'catch ($shortType)' clause of this try emits again")
                else consider(2, "a try whose 'catch ($shortType)' clause emits again (it crashes if a downstream collector throws $shortType)")
            } else if (broad && !catchRethrows(catch)) {
                consider(1, "try { } catch ($shortType)")
            }
        }
        when (rank) {
            3 -> report1(FlowRule.EMIT_AFTER_CAUGHT, SafeEmitErrors.EMIT_AFTER_CAUGHT, source, text, context, reporter)
            2, 1 -> report1(FlowRule.EXCEPTION_TRANSPARENCY, SafeEmitErrors.EXCEPTION_TRANSPARENCY, source, text, context, reporter)
            else -> return false
        }
        return true
    }

    private fun blockEmitsTo(block: FirElement, collector: CollectorRef): Boolean {
        var found = false
        block.accept(object : FirVisitorVoid() {
            override fun visitElement(element: FirElement) {
                if (found) return
                if (element is FirFunctionCall && emissionOf(element)?.collector == collector) { found = true; return }
                element.acceptChildren(this)
            }
        })
        return found
    }

    private fun catchRethrows(catch: FirCatch): Boolean {
        var found = false
        catch.block.accept(object : FirVisitorVoid() {
            override fun visitElement(element: FirElement) {
                if (found) return
                if (element is FirThrowExpression) { found = true; return }
                if (element is FirAnonymousFunction && element.inlineStatus != InlineStatus.Inline) return
                element.acceptChildren(this)
            }
        })
        return found
    }

    /** The effect for a lambda stored in a local `val` and invoked later in the same function. */
    private fun storedLambdaEffect(elements: List<FirElement>, index: Int, lambda: FirAnonymousFunction): Effect? {
        val property = elements.getOrNull(index - 1) as? FirProperty ?: return null
        if (property.initializer?.asLambda() !== lambda || !property.isLocal || property.isVar) return null
        val scope = (index - 2 downTo 0).firstNotNullOfOrNull { elements[it] as? FirFunction } ?: return null
        val effect = summaries.localLambdaEffect(scope, property.symbol, classifier) ?: return Effect(EffectKind.UNKNOWN, property.name.asString())
        return if (effect.isViolation) effect.copy(label = "${property.name.asString()} → ${effect.label}") else effect
    }

    /** Find the call whose argument list holds [lambda], searching outward from index [lambdaIndex]. */
    private fun findOwningCall(elements: List<FirElement>, lambdaIndex: Int, lambda: FirAnonymousFunction): FirFunctionCall? {
        for (j in lambdaIndex - 1 downTo maxOf(0, lambdaIndex - 6)) {
            val candidate = elements[j] as? FirFunctionCall ?: continue
            if (candidate.arguments.any { it.asLambda() === lambda || containsElement(it, lambda) }) return candidate
        }
        return null
    }

    private fun emissionOf(call: FirFunctionCall): Emission? = emissionOf(call, session, summaries)

    companion object {
        /** If [call] emits to a tracked collector (directly or via a helper), describe it. */
        fun emissionOf(call: FirFunctionCall, session: FirSession, summaries: InterproceduralSummaries): Emission? {
            val callee = call.resolvedCallable() as? FirFunctionSymbol<*> ?: return null
            val id = callee.callableId ?: return null
            // Direct emission: FlowCollector.emit (member, incl. overrides in subclasses) and emitAll.
            if (id.callableName == FlowModel.EMIT && call.dispatchReceiver?.resolvedType?.isFlowCollector(session) == true) {
                val ref = call.dispatchReceiver?.collectorRef() ?: return null
                return Emission(ref, "emit()")
            }
            if (id == FlowModel.EMIT_ALL) {
                val ref = call.extensionReceiver?.collectorRef() ?: return null
                return Emission(ref, "emitAll()")
            }
            if (!callee.isSuspendFunction()) return null
            // A local suspend function that captures an outer collector and emits to it.
            if (id.isLocal && !Ablation.noLambdas) {
                summaries.capturedEmission(callee)?.let { ref ->
                    return Emission(ref, "${id.callableName.asString()}() (a local function that emits)")
                }
            }
            // Indirect emission: the collector is passed to a suspend helper that (transitively) emits to it.
            val name = id.callableName.asString()
            call.extensionReceiver?.let { receiver ->
                if (receiver.resolvedType.isFlowCollector(session)) {
                    val ref = receiver.collectorRef()
                    if (ref != null && summaries.mayEmitToReceiver(callee)) return Emission(ref, "$name() (which emits to this collector)")
                }
            }
            call.resolvedArgumentMapping?.forEach { (arg, parameter) ->
                if (arg.resolvedType.isFlowCollector(session)) {
                    val ref = arg.collectorRef()
                    if (ref != null && summaries.mayEmitToParameter(callee, parameter.symbol)) {
                        return Emission(ref, "$name() (which emits to this collector)")
                    }
                }
            }
            return null
        }
    }
}

/** True when the type, or any of its type arguments, failed to resolve. Code like that doesn't compile, and the
 *  compiler's error recovery can bind `emit` to the wrong collector, so the checker stays silent on it. */
internal fun org.jetbrains.kotlin.fir.types.ConeKotlinType.hasErrorDeep(depth: Int = 0): Boolean =
    this is org.jetbrains.kotlin.fir.types.ConeErrorType ||
        (depth < 6 && typeArguments.any { it.type?.hasErrorDeep(depth + 1) == true })
