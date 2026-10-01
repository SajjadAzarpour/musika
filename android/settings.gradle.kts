pluginManagement {
    repositories {
        if (providers.gradleProperty("musika.depsMirror").getOrElse("false").toBoolean()) {
            // Local retry-cache proxy (tools/maven_proxy.py) for networks whose
            // middlebox fakes intermittent 404s on Google Maven.
            maven { url = uri("http://127.0.0.1:8899/portal/") }
            maven { url = uri("http://127.0.0.1:8899/google/") }
            maven { url = uri("http://127.0.0.1:8899/central/") }
        }
        google(); mavenCentral(); gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (providers.gradleProperty("musika.depsMirror").getOrElse("false").toBoolean()) {
            maven { url = uri("http://127.0.0.1:8899/google/") }
            maven { url = uri("http://127.0.0.1:8899/central/") }
        }
        google(); mavenCentral()
        maven {
            url = uri("https://jitpack.io")
            content { includeGroup("com.github.cafebazaar.Poolakey") }
        }
    }
}
rootProject.name = "Musika"
include(":app", ":engine")
