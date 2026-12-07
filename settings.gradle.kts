pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Dépôt officiel du SDK SumUp (lecteurs Solo / Solo Lite / Air)
        maven { url = uri("https://maven.sumup.com/releases") }
    }
}
rootProject.name = "StandStock"
include(":app")
