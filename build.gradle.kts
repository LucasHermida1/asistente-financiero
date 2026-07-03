// build.gradle.kts (RAÍZ) — no construye nada por sí mismo.
// Solo declara qué plugins existirán y con qué versión, pero con
// `apply false`: cada módulo (app) decide cuáles aplica.
//
// Centralizar las versiones acá evita que se desincronicen.

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
