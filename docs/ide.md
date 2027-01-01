---
title: IDE highlighting
---
# IDE highlighting

Safe Emit reports ordinary K2 (FIR) diagnostics. In K2 mode, IntelliJ IDEA and Android Studio run compiler
plugins while you edit, so its findings appear as you type: a red underline for errors and a yellow one for
warnings, on the `emit` call itself, with the full message on hover and the usual "Suppress" quick fix.

## Setup

1. Make sure the IDE is in **K2 mode** (the default in recent IntelliJ IDEA and Android Studio versions; check under
   Settings → Languages & Frameworks → Kotlin).
2. Apply the Gradle plugin ([Getting started](getting-started.md)) and sync the project.
3. Allow compiler plugins that don't ship with the IDE. Open Help → Find Action, type **Registry**, find
   `kotlin.k2.only.bundled.compiler.plugins.enabled` and turn it **off**. Restart the IDE.
4. Open a file with a violation. The underline appears after the file is analysed.

## Version matching

The IDE analyses code with its own copy of the Kotlin compiler, not the one in your build. A compiler plugin is tied
to the compiler's internal API, so the IDE's Kotlin version must match the version this plugin was built for
(2.5.x). If they differ, the IDE may skip the plugin and write the error to its log (Help → Show Log). The build
still runs the checks either way.

## If nothing shows

- Build from the command line: if the build reports the diagnostic, the plugin works and only the IDE side is off.
- Check the registry key from step 3 and restart the IDE.
- Check the Kotlin version the IDE uses (Settings → Languages & Frameworks → Kotlin).
