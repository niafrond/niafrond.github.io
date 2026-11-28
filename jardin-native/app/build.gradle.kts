plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
}

android {
    namespace = "fr.jardin.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "fr.jardin.natif"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // faux positif : `value` est bien affecté dans le producteur (affectation suivie d'un appel)
    lint { disable += "ProduceStateDoesNotAssignValue" }
}

// Vue 3D web, éditeur web embarqué (editor-host.html) et QR (qr-host.html) : les fichiers de `jardin/` (jamais dupliqués dans git) sont copiés au build dans les assets générés de l'app.
val jardinWebDir = layout.projectDirectory.dir("../../jardin")
val generatedAssets = layout.buildDirectory.dir("generated/jardin-web-assets")
val syncWebAssets = tasks.register<Sync>("syncWebAssets") {
    description = "Copie le moteur web de jardin/ (3D, rendu, PDF) dans les assets générés de l'APK"
    into(generatedAssets)
    from(jardinWebDir) {
        include("*.js", "*.css", "ui/**", "data/**", "vendor/three/**", "vendor/qrcode.js")
        exclude("tests/**", "**/*.md", "sw.js", "ui/*.md")
    }
}
android.sourceSets.getByName("main").assets.srcDir(generatedAssets)
tasks.configureEach {
    // toute tâche qui lit les assets (fusion, lint, vérifications) attend la copie
    if (name != "syncWebAssets" && (name.contains("Assets", ignoreCase = true) || name.contains("lint", ignoreCase = true))) dependsOn(syncWebAssets)
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
    implementation(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.core:core-ktx:1.13.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
