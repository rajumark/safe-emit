pluginManagement {
    repositories { mavenLocal(); maven("https://repo1.maven.org/maven2"); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { mavenLocal(); maven("https://repo1.maven.org/maven2") }
}
rootProject.name = "safe-emit-consumer-sample"
