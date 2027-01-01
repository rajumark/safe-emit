package io.github.rajumark.kazoo.safeemit.gradle

import org.gradle.api.Project
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerPluginSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.SubpluginArtifact
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption

abstract class KazooSafeEmitExtension {
    /**
     * "lenient": every rule is a warning. "default": run-time crashes are errors, swallowed exceptions are warnings.
     * "strict": every rule is an error, and emissions in lambdas Kazoo Safe Emit can't prove safe get a warning.
     */
    abstract val mode: Property<String>

    /** Per-rule overrides, e.g. severities.put("exception-transparency", "error") or put("context", "off"). */
    abstract val severities: MapProperty<String, String>

    /** Extra library functions whose lambda runs in another context, e.g. "io.ktor.client.statement.HttpStatement.execute". */
    abstract val contextSwitching: ListProperty<String>

    /** Extra library functions whose lambda runs in a new coroutine. */
    abstract val newCoroutine: ListProperty<String>

    /** Extra library functions whose lambda runs in the caller's coroutine and context. */
    abstract val sameCoroutine: ListProperty<String>

    /** Shorthand for mode = "strict". */
    abstract val strict: Property<Boolean>
    /** Turn the checks off without removing the plugin (used for overhead measurements). Default: true. */
    abstract val enabled: Property<Boolean>
}

class KazooSafeEmitGradlePlugin : KotlinCompilerPluginSupportPlugin {
    override fun apply(target: Project) {
        target.extensions.create("kazooSafeEmit", KazooSafeEmitExtension::class.java).apply {
            strict.convention(false)
            mode.convention("default")
            severities.convention(emptyMap())
            contextSwitching.convention(emptyList())
            newCoroutine.convention(emptyList())
            sameCoroutine.convention(emptyList())
            enabled.convention(true)
        }
    }

    override fun isApplicable(kotlinCompilation: KotlinCompilation<*>): Boolean = true

    override fun getCompilerPluginId(): String = "io.github.rajumark.kazoo.safe-emit"

    override fun getPluginArtifact(): SubpluginArtifact =
        SubpluginArtifact(groupId = "io.github.rajumark.kazoo", artifactId = "safe-emit", version = SAFE_EMIT_VERSION)

    override fun applyToCompilation(kotlinCompilation: KotlinCompilation<*>): Provider<List<SubpluginOption>> {
        val project = kotlinCompilation.target.project
        val extension = project.extensions.getByType(KazooSafeEmitExtension::class.java)
        return project.provider {
            val mode = if (extension.strict.get()) "strict" else extension.mode.get()
            listOf(
                SubpluginOption("mode", mode),
                SubpluginOption("enabled", extension.enabled.get().toString()),
            ) + extension.severities.get().map { (rule, level) -> SubpluginOption("severity", "$rule:$level") } +
                extension.contextSwitching.get().map { SubpluginOption("contextSwitching", it) } +
                extension.newCoroutine.get().map { SubpluginOption("newCoroutine", it) } +
                extension.sameCoroutine.get().map { SubpluginOption("sameCoroutine", it) }
        }
    }
}
