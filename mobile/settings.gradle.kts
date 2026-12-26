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
    }
}

rootProject.name = "holoskirmish-mobile"

include(
    ":core:ports",
    ":core:protocol",
    ":core:domain",
    ":core:data",
    ":android-app",
)
