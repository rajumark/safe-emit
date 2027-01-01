# Mutation study

`mutate.py` plants one Flow contract violation at every statement-level `emit(...)` call in the
28-project corpus, one operator at a time, by rewriting that line:

| Operator | Rewrite | Expected rule |
|---|---|---|
| context | `withContext(Dispatchers.IO) { emit(x) }` | `FLOW_EMIT_CONTEXT_VIOLATION` |
| coroutine | `runBlocking { emit(x) }` | `FLOW_EMIT_FROM_OTHER_COROUTINE` |
| transparency | `try { emit(x) } catch (e: Exception) { emit(x) }` | `FLOW_EMIT_AFTER_CAUGHT_EMISSION` |

The script found 292 such lines in 21 projects (`sites.tsv`). Each mutated corpus was compiled once
with the plugin in default mode (`scanCorpus -Pruns=1`), and `score.py` counts a planted violation
as found when the expected rule is reported at the planted line.

| Operator | Planted | Not a Flow emission | Valid | Found | Missed |
|---|---|---|---|---|---|
| context | 292 | 42 | 250 | 245 | 5 |
| coroutine | 292 | 42 | 250 | 245 | 5 |
| transparency | 292 | 42 | 250 | 248 | 2 |
| **total** | 876 | 126 | 750 | 738 (98.4%) | 12 |

No run reported anything at a line other than a planted one.

**Not a Flow emission (42 lines per operator).** The script matches the text `emit(`, so it also
rewrote calls that have no Flow contract: 33 calls to functions the project itself names `emit`
(DuckDuckGo, Horologist, Ktor), six `emit` calls on `MutableSharedFlow`/`MutableStateFlow` or
`LiveDataScope`, and one `emit` inside a block comment. These planted "violations" are not
violations, and Safe Emit correctly stays silent on them.

**Real misses (`missed-classified.tsv`).**
- 2 lines (Thunderbird `CreateArchiveFolder.kt`): the collector's `emit` is passed to a helper as a
  function value (`emit = ::emit`) and called there. All three operators miss these.
- 3 lines (DuckDuckGo `NewChatDetector.kt`, Mihon `Downloader.kt`): the dispatcher checks stay
  silent, most likely because the surrounding code only partly resolves in the corpus build, which
  lacks the Android dependencies. We did not confirm the cause line by line. The exception-transparency check does not depend on those types and finds all three.
