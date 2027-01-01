package io.github.rajumark.kazoo.safeemit.tests

import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Runs Kazoo Safe Emit over the main (non-test) Kotlin sources of each repository, compiled together with the K2 compiler
 * against kotlinx-coroutines. Dependencies other than coroutines are not on the classpath, so unrelated code has
 * unresolved references; Flow code that only needs kotlinx-coroutines still resolves fully.
 *
 * For each repository it records every Kazoo Safe Emit diagnostic (with surrounding code for manual review) and the
 * compile time with and without the plugin, plus the time spent inside the checker itself.
 */
private val EXCLUDED_DIR = Regex("(^|/)(build|buildSrc|build-logic|\\.git|test|tests|testing|testFixtures|test-?utils?|test-fixtures|[A-Za-z]+Test|benchmarks?)(/|$)")

fun mainSources(repo: File): List<File> = repo.walkTopDown()
    .onEnter { dir -> !EXCLUDED_DIR.containsMatchIn(dir.relativeTo(repo).path.replace('\\', '/') + "/") || dir == repo }
    .filter { it.isFile && it.extension == "kt" }
    .toList()

fun median(xs: List<Long>) = xs.sorted()[xs.size / 2]

fun main(argv: Array<String>) {
    val opts = argv.toList().chunked(2).associate { it[0].removePrefix("--") to it[1] }
    val plugin = File(opts.getValue("plugin"))
    val classpath = opts.getValue("classpath")
    val corpus = File(opts.getValue("corpus"))
    val reportDir = File(opts.getValue("report")).apply { mkdirs() }
    val runs = opts["runs"]?.toInt() ?: 3
    val only = opts["only"]?.split(",")?.toSet()
    System.setProperty("kazoo.safeemit.profile", "true")

    val csv = StringBuilder("repo,commit,files,loc,emit_calls,flow_builders,diagnostics,errors,warnings,ms_without,ms_with,overhead_pct,checker_ms\n")
    val findings = StringBuilder()
    val repos = corpus.listFiles()!!.filter { it.isDirectory && (only == null || it.name in only) }.sortedBy { it.name }
    for (repo in repos) {
        val files = mainSources(repo)
        if (files.isEmpty()) continue
        val texts = files.associateWith { it.readText() }
        val loc = texts.values.sumOf { t -> t.lines().count { it.isNotBlank() } }
        val emits = texts.values.sumOf { Regex("\\bemit(All)?\\s*\\(").findAll(it).count() }
        val builders = texts.values.sumOf { Regex("\\b(flow|channelFlow|callbackFlow|transform|onStart|onCompletion|catch)\\s*(<[^>]*>)?\\s*\\{").findAll(it).count() }
        val commit = runCatching { ProcessBuilder("git", "-C", repo.path, "rev-parse", "--short", "HEAD").start().inputStream.bufferedReader().readText().trim() }.getOrDefault("?")
        val out = File(reportDir, "classes-${repo.name}")

        // Warm-up (discarded), then alternate without/with.
        compile(files, classpath, null, out.apply { deleteRecursively() })
        val (warm, _) = compile(files, classpath, plugin, out.apply { deleteRecursively() })
        val withoutTimes = mutableListOf<Long>(); val withTimes = mutableListOf<Long>(); val checkerTimes = mutableListOf<Long>()
        var diags = warm.diagnostics.filter { it.id.startsWith("FLOW_") }
        repeat(runs) {
            withoutTimes += compile(files, classpath, null, out.apply { deleteRecursively() }).second
            val counter = System.getProperties().computeIfAbsent("kazoo.safeemit.nanos") { AtomicLong() } as AtomicLong
            counter.set(0)
            val (c, t) = compile(files, classpath, plugin, out.apply { deleteRecursively() })
            withTimes += t; checkerTimes += counter.get()
            diags = c.diagnostics.filter { it.id.startsWith("FLOW_") }
        }
        out.deleteRecursively()
        val msWithout = median(withoutTimes) / 1_000_000; val msWith = median(withTimes) / 1_000_000
        val errors = diags.count { it.severity == "error" }; val warnings = diags.size - errors
        val overhead = 100.0 * (msWith - msWithout) / msWithout
        csv.append("${repo.name},$commit,${files.size},$loc,$emits,$builders,${diags.size},$errors,$warnings,$msWithout,$msWith,${"%.1f".format(overhead)},${median(checkerTimes) / 1_000_000}\n")
        println("${repo.name}: files=${files.size} loc=$loc emits=$emits diagnostics=${diags.size} without=${msWithout}ms with=${msWith}ms checker=${median(checkerTimes) / 1_000_000}ms")
        for (d in diags) {
            val lines = File(d.file).readLines()
            val from = (d.line - 8).coerceAtLeast(1); val to = (d.line + 3).coerceAtMost(lines.size)
            findings.append("### ${repo.name} — ${File(d.file).relativeTo(repo).path}:${d.line} [${d.id}]\n${d.message}\n```kotlin\n")
            for (n in from..to) findings.append("${if (n == d.line) ">" else " "}${n.toString().padStart(5)}  ${lines[n - 1]}\n")
            findings.append("```\n\n")
        }
    }
    val suffix = opts["suffix"] ?: ""
    File(reportDir, "corpus$suffix.csv").writeText(csv.toString())
    File(reportDir, "corpus-findings$suffix.md").writeText(findings.toString())
}
