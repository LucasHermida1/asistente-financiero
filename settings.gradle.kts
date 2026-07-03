// settings.gradle.kts — el "punto de entrada" del build de Gradle.
// Acá se declara:
//   1) dónde se bajan los plugins (pluginManagement)
//   2) dónde se bajan las librerías (dependencyResolutionManagement)
//   3) qué módulos componen el proyecto (acá solo "app")
//
// En Android moderno casi todo se baja de Google + Maven Central.

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Prohíbe declarar repos sueltos en cada módulo: todo se centraliza acá.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "AsistenteFinanciero"
include(":app")
