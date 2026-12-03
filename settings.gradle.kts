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
rootProject.name = "NenkinCortex"
include(":app")
include(":protocol", ":hub-sdk", ":sample-ui", ":apps:sample-writer", ":apps:sample-reader", ":apps:unauthorized")
