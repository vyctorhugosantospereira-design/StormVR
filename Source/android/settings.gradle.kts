// maven-central.storage-download.googleapis.com = espelho oficial do Maven Central (o Central as vezes recusa com 429 "Too Many Requests")
pluginManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
}
rootProject.name = "StormVR"
include(":app")
// Nucleo de streaming do Moonlight/Artemis (usado pela tela "Moonlight" do app)
include(":moonlightcore")
