package io.github.rajumark.kazoo.safeemit

import org.jetbrains.kotlin.compiler.plugin.AbstractCliOption
import org.jetbrains.kotlin.compiler.plugin.CliOption
import org.jetbrains.kotlin.compiler.plugin.CommandLineProcessor
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.CompilerConfigurationKey
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrarAdapter

const val SAFE_EMIT_PLUGIN_ID = "io.github.rajumark.kazoo.safe-emit"

object SafeEmitConfigurationKeys {
    val STRICT: CompilerConfigurationKey<Boolean> = CompilerConfigurationKey.create("safe-emit strict mode")
    val MODE: CompilerConfigurationKey<String> = CompilerConfigurationKey.create("Kazoo Safe Emit mode")
    val SEVERITIES: CompilerConfigurationKey<List<String>> = CompilerConfigurationKey.create("Kazoo Safe Emit per-rule severities")
    val CONTEXT_SWITCHING: CompilerConfigurationKey<List<String>> = CompilerConfigurationKey.create("Kazoo Safe Emit extra context-switching functions")
    val NEW_COROUTINE: CompilerConfigurationKey<List<String>> = CompilerConfigurationKey.create("Kazoo Safe Emit extra coroutine builders")
    val SAME_COROUTINE: CompilerConfigurationKey<List<String>> = CompilerConfigurationKey.create("Kazoo Safe Emit extra same-coroutine functions")
    val ENABLED: CompilerConfigurationKey<Boolean> = CompilerConfigurationKey.create("Kazoo Safe Emit enabled")
}

class SafeEmitCommandLineProcessor : CommandLineProcessor {
    override val pluginId: String = SAFE_EMIT_PLUGIN_ID
    override val pluginOptions: Collection<AbstractCliOption> = listOf(
        CliOption("strict", "<true|false>", "Same as mode=strict", required = false),
        CliOption("mode", "<lenient|default|strict>", "lenient: every rule is a warning. default: crashes are errors, swallowed exceptions are warnings. strict: every rule is an error, and unprovable lambdas are warned about", required = false),
        CliOption("severity", "<RULE>:<error|warning|off>", "Per-rule override, e.g. exception-transparency:error. Repeatable.", required = false, allowMultipleOccurrences = true),
        CliOption("contextSwitching", "<fq.name>", "A library function whose lambda runs in another context (e.g. io.ktor.client.statement.HttpStatement.execute). Repeatable.", required = false, allowMultipleOccurrences = true),
        CliOption("newCoroutine", "<fq.name>", "A library function whose lambda runs in a new coroutine. Repeatable.", required = false, allowMultipleOccurrences = true),
        CliOption("sameCoroutine", "<fq.name>", "A library function whose lambda runs in the caller's coroutine and context. Repeatable.", required = false, allowMultipleOccurrences = true),
        CliOption("enabled", "<true|false>", "Turn the checks on or off (used for overhead benchmarks)", required = false),
    )

    override fun processOption(option: AbstractCliOption, value: String, configuration: CompilerConfiguration) {
        when (option.optionName) {
            "strict" -> configuration.put(SafeEmitConfigurationKeys.STRICT, value.toBoolean())
            "mode" -> configuration.put(SafeEmitConfigurationKeys.MODE, value)
            "severity" -> configuration.appendList(SafeEmitConfigurationKeys.SEVERITIES, value.split(',').map { it.trim() }.filter { it.isNotEmpty() })
            "contextSwitching" -> configuration.appendList(SafeEmitConfigurationKeys.CONTEXT_SWITCHING, value.trim())
            "newCoroutine" -> configuration.appendList(SafeEmitConfigurationKeys.NEW_COROUTINE, value.trim())
            "sameCoroutine" -> configuration.appendList(SafeEmitConfigurationKeys.SAME_COROUTINE, value.trim())
            "enabled" -> configuration.put(SafeEmitConfigurationKeys.ENABLED, value.toBoolean())
        }
    }
}

class SafeEmitCompilerPluginRegistrar : CompilerPluginRegistrar() {
    override val pluginId: String = SAFE_EMIT_PLUGIN_ID
    override val supportsK2: Boolean = true

    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        if (configuration.get(SafeEmitConfigurationKeys.ENABLED) == false) return
        val mode = configuration.get(SafeEmitConfigurationKeys.MODE)
            ?: if (configuration.get(SafeEmitConfigurationKeys.STRICT) == true) "strict" else "default"
        val options = SafeEmitOptions.from(mode, configuration.get(SafeEmitConfigurationKeys.SEVERITIES).orEmpty()).copy(
            contextSwitching = FlowModel.CONTEXT_SWITCHING + configuration.get(SafeEmitConfigurationKeys.CONTEXT_SWITCHING).orEmpty(),
            newCoroutine = FlowModel.NEW_COROUTINE + configuration.get(SafeEmitConfigurationKeys.NEW_COROUTINE).orEmpty(),
            sameCoroutine = FlowModel.SAME_COROUTINE + configuration.get(SafeEmitConfigurationKeys.SAME_COROUTINE).orEmpty(),
        )
        FirExtensionRegistrarAdapter.registerExtension(SafeEmitFirRegistrar(options))
    }
}

data class SafeEmitOptions(
    val levels: Map<FlowRule, Level>,
    val contextSwitching: Set<String> = FlowModel.CONTEXT_SWITCHING,
    val newCoroutine: Set<String> = FlowModel.NEW_COROUTINE,
    val sameCoroutine: Set<String> = FlowModel.SAME_COROUTINE,
) {
    fun level(rule: FlowRule): Level = levels[rule] ?: Level.OFF

    companion object {
        fun modeDefaults(mode: String): Map<FlowRule, Level> = when (mode.lowercase()) {
            "lenient" -> FlowRule.entries.associateWith { if (it == FlowRule.UNRESOLVED_LAMBDA) Level.OFF else Level.WARNING }
            "strict" -> FlowRule.entries.associateWith { if (it == FlowRule.UNRESOLVED_LAMBDA) Level.WARNING else Level.ERROR }
            "default" -> mapOf(
                FlowRule.CONTEXT_VIOLATION to Level.ERROR,
                FlowRule.OTHER_COROUTINE to Level.ERROR,
                FlowRule.EMIT_AFTER_CAUGHT to Level.ERROR,
                FlowRule.EXCEPTION_TRANSPARENCY to Level.WARNING,
                FlowRule.UNRESOLVED_LAMBDA to Level.OFF,
            )
            else -> throw org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException("Kazoo Safe Emit: unknown mode '$mode' (use lenient, default or strict)")
        }

        fun from(mode: String, overrides: List<String>): SafeEmitOptions {
            val levels = modeDefaults(mode).toMutableMap()
            for (entry in overrides) {
                val (name, value) = entry.split(':', '=').map { it.trim() }.takeIf { it.size == 2 }
                    ?: throw org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException("Kazoo Safe Emit: severity must look like RULE:level, got '$entry'")
                val rule = FlowRule.parse(name)
                    ?: throw org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException("Kazoo Safe Emit: unknown rule '$name'")
                levels[rule] = when (value.lowercase()) {
                    "error" -> Level.ERROR; "warning", "warn" -> Level.WARNING; "off", "none", "ignore" -> Level.OFF
                    else -> throw org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException("Kazoo Safe Emit: unknown level '$value'")
                }
            }
            return SafeEmitOptions(levels)
        }
    }
}

class SafeEmitFirRegistrar(private val options: SafeEmitOptions) : FirExtensionRegistrar() {
    override fun ExtensionRegistrarContext.configurePlugin() {
        registerDiagnosticContainers(SafeEmitErrors)
        +{ session: org.jetbrains.kotlin.fir.FirSession -> SafeEmitCheckersExtension(session, options) }
    }
}
