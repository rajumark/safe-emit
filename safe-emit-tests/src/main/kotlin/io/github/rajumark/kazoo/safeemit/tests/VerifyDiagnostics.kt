package io.github.rajumark.kazoo.safeemit.tests

import org.jetbrains.kotlin.cli.common.arguments.K2JVMCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.parseCommandLineArguments
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.jetbrains.kotlin.config.Services
import java.io.File
import kotlin.system.exitProcess

data class Diagnostic(val file: String, val line: Int, val column: Int, val severity: String, val id: String, val message: String)

class CollectingMessageCollector : MessageCollector {
    val diagnostics = mutableListOf<Diagnostic>()
    val other = mutableListOf<String>()
    private var errors = false
    private val idPattern = Regex("^\\[([A-Z_]+)] ")

    override fun clear() { diagnostics.clear() }
    override fun hasErrors() = errors
    override fun report(severity: CompilerMessageSeverity, message: String, location: CompilerMessageSourceLocation?) {
        if (severity.isError) errors = true
        if (location == null) { if (severity.isError || severity == CompilerMessageSeverity.WARNING) other += "$severity: $message"; return }
        val id = idPattern.find(message)?.groupValues?.get(1) ?: "?"
        diagnostics += Diagnostic(location.path, location.line, location.column, severity.presentableName, id, message.replace(idPattern, ""))
    }
}

/** Compile [sources] with the Kotlin K2 compiler, optionally with Kazoo Safe Emit, and return what it reported. */
fun compile(sources: List<File>, classpath: String, plugin: File?, outDir: File, extra: List<String> = emptyList()): Pair<CollectingMessageCollector, Long> {
    val args = buildList {
        addAll(sources.map { it.absolutePath })
        add("-d"); add(outDir.absolutePath)
        add("-classpath"); add(classpath)
        add("-no-stdlib"); add("-no-reflect")
        add("-jvm-target"); add("17")
        add("-Xrender-internal-diagnostic-names")
        if (plugin != null) add("-Xplugin=${plugin.absolutePath}")
        addAll(extra)
    }
    val collector = CollectingMessageCollector()
    val start = System.nanoTime()
    K2JVMCompiler().exec(collector, Services.EMPTY, parseCommandLineArguments<K2JVMCompilerArguments>(args))
    return collector to (System.nanoTime() - start)
}

private val FLOW_SAFE_IDS = setOf(
    "FLOW_EMIT_CONTEXT_VIOLATION", "FLOW_EMIT_FROM_OTHER_COROUTINE", "FLOW_EMIT_AFTER_CAUGHT_EMISSION",
    "FLOW_EXCEPTION_TRANSPARENCY", "FLOW_EMIT_IN_UNRESOLVED_LAMBDA",
)

fun main(argv: Array<String>) {
    val opts = argv.toList().chunked(2).associate { it[0].removePrefix("--") to it[1] }
    val plugin = File(opts.getValue("plugin"))
    val classpath = opts.getValue("classpath")
    val testData = File(opts.getValue("testData"))
    val reportDir = File(opts.getValue("report")).apply { mkdirs() }
    val strict = opts["strict"]?.toBoolean() ?: false

    val files = testData.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }
        .filter { f -> opts["filter"]?.let { f.path.contains(it) } ?: true }.toList()
    val report = StringBuilder("| case | expected | reported | result |\n|---|---|---|---|\n")
    val transcript = StringBuilder()
    var failures = 0
    var totalKnownMisses = 0
    var expectedBugs = 0
    var caughtBugs = 0
    var falseAlarms = 0
    for (file in files) {
        val expected = file.readLines().mapIndexedNotNull { i, line ->
            Regex(if (strict) "// expect(?:-strict)?: ([A-Z_]+)" else "// expect: ([A-Z_]+)").find(line)?.let { (i + 1) to it.groupValues[1] }
        }.toSet()
        val knownMisses = file.readLines().count { it.contains("// known-miss:") }
        totalKnownMisses += knownMisses
        val out = File(reportDir, "classes/${file.nameWithoutExtension}").apply { deleteRecursively(); mkdirs() }
        val extra = if (strict) listOf("-P", "plugin:io.github.rajumark.kazoo.safe-emit:strict=true") else emptyList()
        val (collector, _) = compile(listOf(file), classpath, plugin, out, extra)
        val ours = collector.diagnostics.filter { it.id in FLOW_SAFE_IDS }
        val others = collector.diagnostics.filter { it.id !in FLOW_SAFE_IDS && it.severity == "error" }
        val actual = ours.map { it.line to it.id }.toSet()
        val ok = actual == expected && others.isEmpty() && collector.other.isEmpty()
        val errorIds = setOf("FLOW_EMIT_CONTEXT_VIOLATION", "FLOW_EMIT_FROM_OTHER_COROUTINE", "FLOW_EMIT_AFTER_CAUGHT_EMISSION", "FLOW_EXCEPTION_TRANSPARENCY")
        expectedBugs += expected.count { it.second in errorIds }
        caughtBugs += (expected intersect actual).count { it.second in errorIds }
        falseAlarms += (actual - expected).size
        if (!ok) failures++
        val rel = file.relativeTo(testData).path
        report.append("| $rel | ${expected.joinToString { "${it.second}@${it.first}" }.ifEmpty { "none" }} | ${actual.joinToString { "${it.second}@${it.first}" }.ifEmpty { "none" }} | ${if (ok) "PASS" else "FAIL"} |\n")
        transcript.append("=== $rel\n")
        (ours + others).forEach { transcript.append("${file.name}:${it.line}:${it.column}: ${it.severity}: [${it.id}] ${it.message}\n") }
        collector.other.forEach { transcript.append("$it\n") }
        println("${if (ok) "PASS" else "FAIL"}  $rel  expected=${expected.size} reported=${actual.size}${if (others.isNotEmpty()) " compile-errors=" + others.map { it.id + "@" + it.line } else ""}")
        if (!ok) collector.other.forEach { println("      other: " + it.take(300)) }
        if (!ok && System.getenv("SAFE_EMIT_DEBUG") != null) collector.diagnostics.forEach { println("      raw: $it") }
        if (!ok) (ours + others).forEach { println("      ${it.line}:${it.column} ${it.severity} [${it.id}] ${it.message.take(140)}") }
    }
    File(reportDir, if (strict) "diagnostics-strict.md" else "diagnostics.md").writeText(report.toString())
    File(reportDir, if (strict) "compiler-output-strict.txt" else "compiler-output.txt").writeText(transcript.toString())
    val summary = "bugs expected=$expectedBugs caught=$caughtBugs knownMisses=$totalKnownMisses unexpectedReports=$falseAlarms " +
        "recall=${"%.1f".format(100.0 * caughtBugs / (expectedBugs + totalKnownMisses).coerceAtLeast(1))}%"
    File(reportDir, if (strict) "summary-strict.txt" else "summary.txt").writeText(summary + "\n")
    println("\n${files.size - failures}/${files.size} cases pass; $summary")
    if (failures > 0) exitProcess(1)
}
