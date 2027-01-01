pluginManagement {
    repositories { maven("https://repo1.maven.org/maven2"); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { maven("https://repo1.maven.org/maven2") }
}
rootProject.name = "safe-emit"
include(
    ":safe-emit-compiler-plugin",
    ":safe-emit-gradle-plugin",
    ":safe-emit-tests",
    ":runtime-repro",
)
