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
        // NewPipeExtractor (audio stream URLs for downloads) is published only on JitPack.
        maven("https://jitpack.io") {
            content { includeGroup("com.github.teamnewpipe"); includeGroup("com.github.TeamNewPipe") }
        }
    }
}

rootProject.name = "Muteify"
include(":app")
include(":baselineprofile")
