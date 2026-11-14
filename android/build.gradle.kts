plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 trae Kotlin integrado; declararlo aquí solo fija la versión del compilador (2.4.x en vez de la que trae AGP).
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.kover) apply false
}
