package io.github.rajumark.kazoo.safeemit.repro

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File

/** Extends IllegalArgumentException so narrow `catch (e: IllegalArgumentException)` blocks catch it too. */
class DownstreamException : IllegalArgumentException("downstream collector failed")

/** What happened when a flow was collected in one way. */
fun outcome(block: suspend () -> Unit): String = try {
    runBlocking { withTimeout(10_000) { block() } }
    "ok"
} catch (e: DownstreamException) {
    "downstream exception propagated"
} catch (e: Throwable) {
    val msg = (e.message ?: "").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2).joinToString(" ")
    "CRASH ${e::class.simpleName}: ${msg.take(150)}"
}

fun main(args: Array<String>) {
    val testData = File(args[0])
    val reportDir = File(args[1]).apply { mkdirs() }
    val md = StringBuilder("| case | collect { } | first() | collector throws | slow collector |\n|---|---|---|---|---|\n")
    val files = testData.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()
    for (file in files) {
        val kind = file.parentFile.name
        val pkg = file.name.substringBefore('_')
        val facade = "cases.$kind.$pkg." + file.nameWithoutExtension.replaceFirstChar { it.uppercase() } + "Kt"
        @Suppress("UNCHECKED_CAST")
        val flow = Class.forName(facade).getMethod("case").invoke(null) as Flow<Any?>
        val a = outcome { flow.collect { } }
        val b = outcome { flow.first() }
        val c = outcome { flow.collect { throw DownstreamException() } }
            .let { if (it == "ok") "SILENT: downstream exception swallowed" else it }
        val d = outcome { flow.collect { kotlinx.coroutines.delay(200) } }
        val name = "$kind/${file.nameWithoutExtension}"
        println("$name\n    collect: $a\n    first:   $b\n    throws:  $c\n    slow:    $d")
        md.append("| $name | $a | $b | $c | $d |\n")
    }
    File(reportDir, "runtime-outcomes.md").writeText(md.toString())
    kotlin.system.exitProcess(0)
}
