pluginManagement {
    val user = listOf("ARTIFACTORY_CONSUME_USER", "ARTIFACTORY_USER", "TAK_USERNAME")
        .firstNotNullOfOrNull { System.getenv(it)?.takeIf(String::isNotBlank) }
    val password = listOf("ARTIFACTORY_CONSUME_PASSWORD", "ARTIFACTORY_PASSWORD", "TAK_PASSWORD")
        .firstNotNullOfOrNull { System.getenv(it)?.takeIf(String::isNotBlank) }
    repositories {
        if (user != null && password != null) {
            maven {
                url = uri("https://artifacts.tak.gov/artifactory/maven-release")
                credentials {
                    username = user
                    this.password = password
                }
            }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

val takUser = listOf("ARTIFACTORY_CONSUME_USER", "ARTIFACTORY_USER", "TAK_USERNAME")
    .firstNotNullOfOrNull { System.getenv(it)?.takeIf(String::isNotBlank) }
val takPassword = listOf("ARTIFACTORY_CONSUME_PASSWORD", "ARTIFACTORY_PASSWORD", "TAK_PASSWORD")
    .firstNotNullOfOrNull { System.getenv(it)?.takeIf(String::isNotBlank) }
val takUrl = "https://artifacts.tak.gov/artifactory/maven-release"
if (takUser != null && takPassword != null) {
    gradle.extra["takArtifactoryUrl"] = takUrl
    gradle.extra["takArtifactoryUser"] = takUser
    gradle.extra["takArtifactoryPassword"] = takPassword
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (takUser != null && takPassword != null) {
            maven {
                url = uri(takUrl)
                credentials {
                    username = takUser
                    password = takPassword
                }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "weartak-plugin-iridium-go"
include(":app", ":sdk")
