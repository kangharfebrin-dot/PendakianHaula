import java.security.MessageDigest

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("com.google.devtools.ksp")
}

val hostUi = providers.gradleProperty("hostUi").orNull == "true"

val packCatalogue by tasks.registering(Exec::class) {
    val tool = rootProject.file("scripts/catalog.mjs")
    val source = file("src/main/assets")
    val dest = layout.buildDirectory.dir("generated/haulaCatalogue/assets")
    inputs.files(tool, rootProject.file("scripts/overview.mjs"), source.resolve("overview.dat"), source.resolve("peaks.tsv"), source.resolve("spots.tsv"))
    outputs.dir(dest)
    commandLine("node",tool.absolutePath,source.absolutePath,dest.get().asFile.absolutePath)
}

// Only the release overlays these PCM resources. A byte-for-byte round trip
// is checked before any generated cue can be packaged.
val packVoice by tasks.registering(Exec::class) {
    val source = rootProject.layout.projectDirectory.file("scripts/PackVoice.java")
    val wav = layout.projectDirectory.dir("src/main/res/raw")
    val built = layout.buildDirectory.dir("generated/haulaVoice/res")
    inputs.file(source)
    inputs.dir(wav)
    outputs.dir(built)
    val java = File(System.getProperty("java.home"), "bin/java")
    commandLine(java.absolutePath, source.asFile.absolutePath, wav.asFile.absolutePath,
        built.get().dir("raw").asFile.absolutePath)
}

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
        versionCode = 17
        versionName = "4.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    }
    buildTypes {
        debug {
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // The old release assets directory can contain a hard link to the source map.
    // Never include it alongside the compact national archive.
    sourceSets.getByName("release").assets.setSrcDirs(listOf("src/compact/assets"))
    sourceSets.getByName("release").res.srcDir(packVoice)
    sourceSets.getByName("release").assets.srcDir(packCatalogue)
    if (providers.gradleProperty("fullMapTest").orNull == "true") {
        sourceSets.getByName("debug").assets.setSrcDirs(listOf("src/compact/assets"))
        sourceSets.getByName("test").java.srcDir("src/fullMapTest/java")
        tasks.withType<Test>().configureEach { inputs.files(packCatalogue) }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources { localeFilters += listOf("id", "en"); noCompress += listOf("map", "bin", "flac") }
    // The APK is distributed directly. Keep map/DEM random access and WAV file
    // descriptors, but let AGP compress the managed code inside the installer.
    packaging.dex.useLegacyPackaging = true
    packaging.resources.excludes += setOf("META-INF/DEPENDENCIES","META-INF/INDEX.LIST")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", file("schemas").absolutePath) }

if (providers.gradleProperty("fullMapTest").orNull == "true") {
    tasks.withType<Test>().configureEach {
        inputs.files("src/main/assets/earth.bin", "../scripts/earth-scenes.json", "../mapdata/skadi", "../scripts/skadi.sha256", "src/main/assets/corridors.bin", "src/compact/assets/indonesia.map", "src/main/assets/terrain.bin", "../mapdata/indonesia.map", "../mapdata/terrain-v1.bin", "../mapdata/trail-terrain.bin", "../mapdata/trail-mask.bin", "../scripts/detail.tsv")
    }
}

if (hostUi) {
    tasks.withType<Test>().configureEach {
        // --offline also covers the Android image loaded inside the host test JVM.
        if (gradle.startParameter.isOffline) {
            val image = "14-robolectric-10818077-i7"
            val local = File(System.getProperty("user.home"), ".m2/repository/org/robolectric/android-all-instrumented/$image")
            systemProperty("robolectric.offline", "true")
            systemProperty("robolectric.dependency.dir", local.absolutePath)
        }
        providers.gradleProperty("screenOutput").orNull?.let {
            systemProperty("haula.screens", rootProject.file(it).absolutePath)
        }
    }
}

// A partial map is useful for fast debug builds, but must never be distributed.
val verifyOfflineAssets by tasks.registering {
    val nationalMap = layout.projectDirectory.file("src/compact/assets/indonesia.map").asFile
    val common = layout.projectDirectory.dir("src/main/assets").asFile
    val hashFile = rootProject.layout.projectDirectory.file("scripts/trail.sha256").asFile
    inputs.files(nationalMap, hashFile)
    inputs.dir(common)
    doLast {
        val message = "Aset offline tidak lengkap. Jalankan scripts/Prepare.ps1 terlebih dahulu."
        val expected = hashFile.readLines().associate {
            val (digest, name) = it.trim().split("  ")
            name to digest
        }
        val terrain = common.resolve("terrain.bin")
        val corridors = common.resolve("corridors.bin")
        check(nationalMap.length() + terrain.length() + corridors.length() < 94_000_000L) {
            "Peta dan medan terlalu besar untuk APK 100 MB."
        }
        val atlas = common.resolve("earth.bin")
        check(atlas.length() in 1_000_000L..2_500_000L) { "Atlas Bumi tidak lengkap atau melebihi anggaran ukuran." }
        for (file in listOf(nationalMap, terrain, corridors, atlas)) {
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n == -1) break
                    sha.update(buffer, 0, n)
                }
            }
            check(sha.digest().joinToString("") { "%02x".format(it) } == expected[file.name]) {
                "Checksum ${file.name} tidak cocok dengan data nasional yang diuji."
            }
        }
        listOf("peaks.tsv", "spots.tsv", "overview.dat").forEach {
            check(common.resolve(it).length() > 1000) { message }
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyOfflineAssets,packVoice,packCatalogue) }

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
