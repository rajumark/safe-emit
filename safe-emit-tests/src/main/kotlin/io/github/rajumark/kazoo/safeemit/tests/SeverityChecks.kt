package io.github.rajumark.kazoo.safeemit.tests

import java.io.File
import kotlin.system.exitProcess

/** Checks that modes and per-rule overrides change severity (and only severity). */
fun main(argv: Array<String>) {
    val opts = argv.toList().chunked(2).associate { it[0].removePrefix("--") to it[1] }
    val plugin = File(opts.getValue("plugin")); val cp = opts.getValue("classpath"); val data = File(opts.getValue("testData"))
    val out = File(opts.getValue("report"), "severity-classes").apply { mkdirs() }
    fun run(file: String, vararg pluginOpts: String): List<Pair<String, String>> {
        val source = File(file).takeIf { it.isAbsolute } ?: File(data, file)
        val extra = pluginOpts.flatMap { listOf("-P", "plugin:io.github.rajumark.kazoo.safe-emit:$it") }
        val (c, _) = compile(listOf(source), cp, plugin, out, extra)
        return c.diagnostics.filter { it.id.startsWith("FLOW_") }.map { it.id to it.severity }
    }
    val suppressed = File(out, "Suppressed.kt").apply {
        writeText(File(data, "unsafe/u01_withcontext_io.kt").readText()
            .replace("package cases.unsafe.u01", "@file:Suppress(\"FLOW_EMIT_CONTEXT_VIOLATION\")\npackage cases.suppressed"))
    }
    val checks = listOf(
        Triple("@Suppress silences a rule", run(suppressed.absolutePath), emptyList()),
        Triple("default: context is an error", run("unsafe/u01_withcontext_io.kt"), listOf("FLOW_EMIT_CONTEXT_VIOLATION" to "error")),
        Triple("lenient: context is a warning", run("unsafe/u01_withcontext_io.kt", "mode=lenient"), listOf("FLOW_EMIT_CONTEXT_VIOLATION" to "warning")),
        Triple("override: context off", run("unsafe/u01_withcontext_io.kt", "severity=context:off"), emptyList()),
        Triple("default: swallow is a warning", run("unsafe/u17_catch_swallow.kt"), listOf("FLOW_EXCEPTION_TRANSPARENCY" to "warning")),
        Triple("strict: swallow is an error", run("unsafe/u17_catch_swallow.kt", "mode=strict"), listOf("FLOW_EXCEPTION_TRANSPARENCY" to "error")),
        Triple("override by full id", run("unsafe/u17_catch_swallow.kt", "severity=FLOW_EXCEPTION_TRANSPARENCY:error"), listOf("FLOW_EXCEPTION_TRANSPARENCY" to "error")),
        Triple("strict: unresolved lambda warns", run("safe/s23_crossinline_library_operator.kt", "mode=strict"), listOf("FLOW_EMIT_IN_UNRESOLVED_LAMBDA" to "warning")),
        Triple("strict + override to error", run("safe/s23_crossinline_library_operator.kt", "mode=strict", "severity=unresolved-lambda:error"), listOf("FLOW_EMIT_IN_UNRESOLVED_LAMBDA" to "error")),
        Triple("legacy strict=true still works", run("safe/s23_crossinline_library_operator.kt", "strict=true"), listOf("FLOW_EMIT_IN_UNRESOLVED_LAMBDA" to "warning")),
    )
    var failed = 0
    for ((name, actual, expected) in checks) {
        val ok = actual == expected
        if (!ok) failed++
        println("${if (ok) "PASS" else "FAIL"}  $name  got=$actual")
    }
    println("${checks.size - failed}/${checks.size} severity checks pass")
    if (failed > 0) exitProcess(1)
}
