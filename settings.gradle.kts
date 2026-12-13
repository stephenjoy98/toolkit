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

rootProject.name = "Toolkit"
include(":app")

// Shared code of every app by @stephenjoy98 (theme, settings tiles, About parts, apps list, icons): the
// app-common git submodule, built from source with the app. See app-common/README.md.
include(":common")
project(":common").projectDir = file("app-common/common")
