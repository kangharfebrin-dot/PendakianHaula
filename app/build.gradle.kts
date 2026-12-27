import java.security.MessageDigest

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("com.google.devtools.ksp")
}

val hostUi = providers.gradleProperty("hostUi").orNull == "true"

android {
    if (hostUi) {
        testOptions.unitTests.isIncludeAndroidResources = true
        sourceSets.getByName("test").java.srcDir("src/hostUi/java")
    }
    namespace = "id.haula.trail"
    compileSdk = 36
    defaultConfig {
        applicationId = "id.haula.trail"
        minSdk = 28
        targetSdk = 36
        versionCode = 4
        versionName = "2.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    }
    buildTypes {
        debug {
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    if (providers.gradleProperty("fullMapTest").orNull == "true") {
        sourceSets.getByName("debug").assets.setSrcDirs(listOf("src/release/assets"))
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources { localeFilters += listOf("id", "en"); noCompress += listOf("map", "bin", "ttf") }
    packaging.resources.excludes += setOf("META-INF/DEPENDENCIES","META-INF/INDEX.LIST")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", file("schemas").absolutePath) }

// A partial map is useful for fast debug builds, but must never be distributed.
val verifyOfflineAssets by tasks.registering {
    val nationalMap = layout.projectDirectory.file("src/release/assets/indonesia.map").asFile
    val common = layout.projectDirectory.dir("src/main/assets").asFile
    val hashFile = rootProject.layout.projectDirectory.file("scripts/indonesia.sha256").asFile
    inputs.files(nationalMap, hashFile)
    inputs.dir(common)
    doLast {
        val message = "Aset offline tidak lengkap. Jalankan scripts/Prepare.ps1 terlebih dahulu."
        check(nationalMap.length() == 1_852_193_034L) { message }
        val sha = MessageDigest.getInstance("SHA-256")
        nationalMap.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                sha.update(buffer, 0, count)
            }
        }
        check(sha.digest().joinToString("") { "%02x".format(it) }.equals(hashFile.readText().trim(), true)) {
            "Checksum indonesia.map berbeda dari versi yang diperiksa."
        }
        listOf("peaks.tsv", "spots.tsv", "overview.dat", "terrain.bin").forEach {
            check(common.resolve(it).length() > 1000) { message }
        }
        check(common.resolve("terrain.bin").length() > 78_000_000) { message }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyOfflineAssets) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.mapsforge:mapsforge-map-android:0.25.0")
    implementation("org.mapsforge:mapsforge-map-reader:0.25.0")
    implementation("org.mapsforge:mapsforge-themes:0.25.0")
    implementation("com.caverock:androidsvg:1.4")
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    if (hostUi) {
        testImplementation("org.robolectric:robolectric:4.16.1")
        testImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
        testImplementation("androidx.compose.ui:ui-test-junit4")
        testImplementation("androidx.test.ext:junit:1.3.0")
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
