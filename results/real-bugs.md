# Real bug fixes: before and after

Nine public pull requests that fix a Kotlin Flow contract violation. For each fix, the changed flows were copied
from the versions before and after the fix, with small stubs for types outside the flow bodies, and:

1. run **without** the plugin (plain collection, `first()`, a throwing collector, a slow collector) to reproduce the failure;
2. compiled **with** the plugin in default and strict mode, with `-Xreport-all-warnings`.

The extracted sources are not included here because they belong to their projects.

| Pull request | Pattern | Run-time failure before the fix | Reports before (default) | Reports after (default) | Verdict on the reports after the fix |
|---|---|---|---|---|---|
| [C2CWL/CLmA#73](https://github.com/C2CWL/CLmA/pull/73) | lambda that a helper runs inside `launch` | transparency ISE caused by "Emission from another coroutine is detected" | 4 (1 other-coroutine, 1 context, 1 emit-after-catch, 1 transparency) | 0 | — |
| [Cuering/LanXin-Android#74](https://github.com/Cuering/LanXin-Android/pull/74) | broad `catch` emits a terminal event | "Flow exception transparency is violated" | 2 emit-after-catch | 0 | fix incomplete: the failure still reproduces; strict mode points at the remaining emits |
| [HenTovar/SportPro#43](https://github.com/HenTovar/SportPro/pull/43) | `catch (Exception)` emits an error state | transparency ISE on `first()` | 7 emit-after-catch | 4 | real remaining violations (confirmed at run time) |
| [ProdigyV21/ARVIO#667](https://github.com/ProdigyV21/ARVIO/pull/667) | emit inside `withTimeoutOrNull` | transparency ISE with a slow collector | 1 transparency (warning) | 0 | — |
| [adinunzio10/rd-watch#45](https://github.com/adinunzio10/rd-watch/pull/45) | emit from `launch` | "Emission from another coroutine is detected" | 4 other-coroutine + 6 emit-after-catch | 6 | real violations in code the fix did not touch (confirmed at run time) |
| [eigger/hassble-android#77](https://github.com/eigger/hassble-android/pull/77) | retry loop swallows the collector's exception | swallowed failure, later emits fail silently | 3 transparency (warnings) | 3 | **false alarms**: the fix rethrows from a helper, which the plugin does not model |
| [larrybwosi/workspace#454](https://github.com/larrybwosi/workspace/pull/454) | `catch (Exception)` emits an error state | transparency ISE | 6 emit-after-catch | 0 | — |
| [leorod/vidrierapp#22](https://github.com/leorod/vidrierapp/pull/22) | `catch (Exception)` emits a fallback | transparency ISE | 1 emit-after-catch | 0 | — |
| [theabhishekchandra/ZeroDroid#37](https://github.com/theabhishekchandra/ZeroDroid/pull/37) | `catch (Exception)` emits | transparency ISE on `first()` | 2 emit-after-catch | 1 | real remaining violation (confirmed at run time) |

Plugin version: this repository at the commit that added this file (Kotlin 2.5.0, kotlinx-coroutines 1.11.0).
