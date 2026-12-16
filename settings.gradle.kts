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
rootProject.name = "kraken"
include(":app")
// The TV page (com.zepinto.tvscreen), shared with the other pass-the-phone games: a git submodule in tvscreen/.
include(":tvscreen")
project(":tvscreen").projectDir = file("tvscreen/tvscreen")
