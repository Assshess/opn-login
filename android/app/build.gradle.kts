import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.kover)
}

// Firma de release: lee ~/.config/opn-login/key.properties (fuera del repositorio) o key.properties local.
val keyProps = Properties().apply {
    listOf(
        File(System.getProperty("user.home"), ".config/opn-login/key.properties"),
        rootProject.file("key.properties"),
    ).firstOrNull { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "io.github.assshess.opnlogin"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.assshess.opnlogin"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
    }

    signingConfigs {
        if (keyProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        // NewApi ya es error por defecto y NUNCA entra en la baseline: con minSdk 26, una llamada nueva cierra la app
        // en móviles viejos (readNBytes rompía el login en Android 8–12). La baseline solo guarda avisos heredados.
        baseline = file("lint-baseline.xml")
        warningsAsErrors = true
        abortOnError = true
        // Dependen de la fecha y no del código: harían fallar el CI sin cambiar nada.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }
}

dependencies {
    testImplementation(libs.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.mockwebserver)
}

// ------------------------------------------------------------------ detekt (CLI, configuración aislada)
val detektCli: Configuration = configurations.create("detektCli")

dependencies { detektCli(libs.detekt.cli) }

val detektArgs = listOf(
    "--input", "src/main/java,src/test/java",
    "--config", rootProject.file("config/detekt/detekt.yml").path,
    "--build-upon-default-config",
    "--baseline", file("detekt-baseline.xml").path,
)

tasks.register<JavaExec>("detekt") {
    group = "verification"
    description = "Análisis estático de Kotlin con detekt (falla con problemas nuevos fuera de la baseline)."
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    classpath = detektCli
    inputs.files(fileTree("src") { include("**/*.kt") }, rootProject.file("config/detekt/detekt.yml"), file("detekt-baseline.xml"))
    outputs.file(layout.buildDirectory.file("reports/detekt/detekt.sarif"))
    args(detektArgs + listOf("--report", "sarif:${layout.buildDirectory.get()}/reports/detekt/detekt.sarif",
        "--report", "html:${layout.buildDirectory.get()}/reports/detekt/detekt.html"))
}

tasks.register<JavaExec>("detektBaseline") {
    group = "verification"
    description = "Regenera detekt-baseline.xml (solo con aprobación: esconde problemas)."
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    classpath = detektCli
    args(detektArgs + "--create-baseline")
}

roborazzi {
    // Las capturas de referencia se versionan junto al código que las genera.
    outputDir.set(file("src/test/screenshots"))
}
