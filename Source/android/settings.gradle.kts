pluginManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/")   // espelho oficial do Maven Central (o Central as vezes recusa com 429); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/")   // espelho oficial do Maven Central (o Central as vezes recusa com 429); mavenCentral() }
}
rootProject.name = "StormVR"
include(":app")
// Nucleo de streaming do Moonlight/Artemis (usado pela tela "Moonlight" do app)
include(":moonlightcore")
