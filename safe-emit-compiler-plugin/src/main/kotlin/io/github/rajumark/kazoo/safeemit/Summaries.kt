@file:OptIn(org.jetbrains.kotlin.fir.symbols.SymbolInternals::class)

package io.github.rajumark.kazoo.safeemit

import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirAnonymousFunction
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.fir.expressions.arguments
import org.jetbrains.kotlin.fir.expressions.resolvedArgumentMapping
import org.jetbrains.kotlin.fir.references.FirResolvedNamedReference
import org.jetbrains.kotlin.fir.symbols.impl.FirFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirValueParameterSymbol
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import java.util.concurrent.ConcurrentHashMap

/**
 * Function summaries, computed lazily and cached per session:
 *  - may-emit: does a suspend function emit (transitively) to the FlowCollector passed as its receiver / parameter?
 *  - lambda effect: in which context does a function run the lambda passed as a given parameter?
 * Source functions are analysed; library functions get conservative defaults.
 */
class InterproceduralSummaries(private val session: FirSession) {
    private val receiverEmits = ConcurrentHashMap<FirFunctionSymbol<*>, Boolean>()
    private val parameterEmits = ConcurrentHashMap<FirValueParameterSymbol, Boolean>()
    private val lambdaEffects = ConcurrentHashMap<FirValueParameterSymbol, Effect>()
    private val inProgress: MutableSet<Any> = ConcurrentHashMap.newKeySet()

    fun mayEmitToReceiver(function: FirFunctionSymbol<*>): Boolean {
        receiverEmits[function]?.let { return it }
        val body = function.sourceFunction()
            ?: return true // library suspend extension on FlowCollector: assume it emits (conservative)
        if (!inProgress.add(function)) return false // recursion: no new information
        val result = try { bodyEmitsTo(body, CollectorRef.Receiver(function)) } finally { inProgress.remove(function) }
        receiverEmits[function] = result
        return result
    }

    fun mayEmitToParameter(function: FirFunctionSymbol<*>, parameter: FirValueParameterSymbol): Boolean {
        parameterEmits[parameter]?.let { return it }
        val body = function.sourceFunction() ?: return true
        if (!inProgress.add(parameter)) return false
        val result = try { bodyEmitsTo(body, CollectorRef.Parameter(parameter)) } finally { inProgress.remove(parameter) }
        parameterEmits[parameter] = result
        return result
    }

    private val captured = ConcurrentHashMap<FirFunctionSymbol<*>, java.util.Optional<CollectorRef>>()

    /** For a local function: the outer collector it emits to, if any. */
    fun capturedEmission(function: FirFunctionSymbol<*>): CollectorRef? {
        captured[function]?.let { return it.orElse(null) }
        val body = function.sourceFunction()?.body ?: return null
        if (!inProgress.add(function)) return null
        var result: CollectorRef? = null
        try {
            body.accept(object : FirVisitorVoid() {
                override fun visitElement(element: FirElement) {
                    if (result != null) return
                    if (element is FirFunctionCall) {
                        val ref = FlowEmissionAnalysis.emissionOf(element, session, this@InterproceduralSummaries)?.collector
                        val ownedHere = ref?.owner == function ||
                            (ref is CollectorRef.Parameter && ref.parameter.containingDeclarationSymbol == function)
                        if (ref != null && !ownedHere) { result = ref; return }
                    }
                    element.acceptChildren(this)
                }
            })
        } finally { inProgress.remove(function) }
        captured[function] = java.util.Optional.ofNullable(result)
        return result
    }

    private fun bodyEmitsTo(root: FirElement, collector: CollectorRef): Boolean {
        var found = false
        root.accept(object : FirVisitorVoid() {
            override fun visitElement(element: FirElement) {
                if (found) return
                if (element is FirFunctionCall &&
                    FlowEmissionAnalysis.emissionOf(element, session, this@InterproceduralSummaries)?.collector == collector
                ) { found = true; return }
                element.acceptChildren(this)
            }
        })
        return found
    }

    /**
     * The worst context effect under which [function] invokes its lambda [parameter], or null if unknown
     * (library function, or the lambda escapes into something we can't follow).
     */
    fun lambdaEffect(function: FirFunctionSymbol<*>, parameter: FirValueParameterSymbol, classifier: LambdaClassifier): Effect? {
        lambdaEffects[parameter]?.let { return it }
        val body = function.sourceFunction()?.body ?: return null
        if (!inProgress.add(parameter)) return Effect.SAME
        try {
            val visitor = LambdaUseVisitor(parameter, classifier)
            body.accept(visitor)
            val result = if (visitor.escapes) null else visitor.worst
            if (result != null) lambdaEffects[parameter] = result
            return result
        } finally {
            inProgress.remove(parameter)
        }
    }

    /** Like [lambdaEffect], for a lambda held in a local val of [scope]; not cached (it's local). */
    fun localLambdaEffect(scope: org.jetbrains.kotlin.fir.declarations.FirFunction, variable: org.jetbrains.kotlin.fir.symbols.FirBasedSymbol<*>, classifier: LambdaClassifier): Effect? {
        val visitor = LambdaUseVisitor(variable, classifier)
        scope.body?.accept(visitor) ?: return null
        return if (visitor.escapes) null else visitor.worst
    }

    private inner class LambdaUseVisitor(
        private val parameter: org.jetbrains.kotlin.fir.symbols.FirBasedSymbol<*>,
        private val classifier: LambdaClassifier,
    ) : FirVisitorVoid() {
        var worst: Effect = Effect.SAME
        var escapes = false
        private val stack = ArrayDeque<Effect>()

        private fun current(): Effect = stack.fold(Effect.SAME) { acc, e -> Effect.worst(acc, e) }

        private fun refersToParameter(e: FirExpression?): Boolean {
            val q = e?.unwrapArg() as? FirQualifiedAccessExpression ?: return false
            return (q.calleeReference as? FirResolvedNamedReference)?.resolvedSymbol == parameter
        }

        override fun visitElement(element: FirElement) {
            if (element is FirFunctionCall) { visitCall(element); return }
            if (element is FirQualifiedAccessExpression && refersToParameter(element)) {
                escapes = true // used as a value in a way we don't model (stored, returned, ...)
                return
            }
            element.acceptChildren(this)
        }

        private fun visitCall(call: FirFunctionCall) {
            val calleeName = call.resolvedCallable()?.callableId?.callableName
            // block() / block.invoke(): the lambda runs here.
            if (calleeName == FlowModel.INVOKE && (refersToParameter(call.dispatchReceiver) || refersToParameter(call.explicitReceiver))) {
                worst = Effect.worst(worst, current())
                call.arguments.forEach { it.accept(this) }
                return
            }
            call.explicitReceiver?.accept(this)
            val mapping = call.resolvedArgumentMapping
            for (arg in call.arguments) {
                val lambda = arg.asLambda()
                when {
                    lambda != null -> {
                        stack.addLast(classifier.classify(call, lambda))
                        lambda.body?.accept(this)
                        stack.removeLast()
                    }
                    refersToParameter(arg) -> {
                        // The lambda is forwarded to another function: follow it if that's a source function.
                        val callee = call.resolvedCallable() as? FirFunctionSymbol<*>
                        val target = mapping?.get(arg)?.symbol
                        val inner = if (callee != null && target != null) lambdaEffect(callee, target, classifier) else null
                        if (inner == null) escapes = true
                        else worst = Effect.worst(worst, Effect.worst(current(), inner))
                    }
                    else -> arg.accept(this)
                }
            }
        }
    }
}
