import java.util.Properties

plugins {
    id("com.android.application")
}

// No dependencies on purpose: framework Views only, to keep RAM and APK size minimal.
android {
    namespace = "dev.plume"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.plume"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "1.8"
        testInstrumentationRunner = "dev.plume.ActivityTest"
        // What's new: only this version's section of CHANGELOG.md ships, one entry per line, ** marks kept for bold.
        // A ### heading ships as a line that starts with #. A fix release (1.7.1) ships its x.y section after its own,
        // so people who update from 1.6 still see what 1.7 brought.
        val changelog = rootProject.file("CHANGELOG.md").readText().replace("\r", "")
        val section = { v: String -> changelog.substringAfter("\n## $v\n", "").substringBefore("\n## ") }
        val minor = versionName!!.split('.').take(2).joinToString(".")
        val notes = (section(versionName!!) + if (minor != versionName) "\n" + section(minor) else "")
            .lines().filter { it.startsWith("- ") || it.startsWith("### ") }
            .map { if (it.startsWith("### ")) "#" + it.removePrefix("### ") else it.removePrefix("- ") }
        require(notes.isNotEmpty()) { "CHANGELOG.md has no entries under \"## $versionName\"" }
        resValue("string", "whats_new", notes.joinToString("\\n") { it.replace("'", "\\'").replace("\"", "\\\"") })
    }

    // The theme package builder of the JVM and device tests.
    sourceSets.matching { it.name == "test" || it.name == "androidTest" }.configureEach { kotlin.directories.add("src/sharedTest/java") }

    buildFeatures {
        resValues = true
        buildConfig = true
    }

    // CI fails on new lint errors only; the ones already here are listed in lint-baseline.xml
    // (./gradlew updateLintBaseline rewrites it). Translations have their own check, so lag there isn't an error.
    lint {
        baseline = file("lint-baseline.xml")
        disable += setOf("MissingTranslation", "ExtraTranslation")
    }

    // Release key lives outside the repo; keystore.properties (git-ignored) points at it. Without that file
    // (a fresh clone) release builds fall back to the debug key, so anyone can still build and sideload.
    val keys = rootProject.file("keystore.properties").takeIf { it.exists() }
        ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }
    signingConfigs {
        if (keys != null) create("release") {
            storeFile = file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }

    // Kotlin's own metadata files (reflection and tooling data) aren't used at run time.
    packaging {
        resources {
            excludes += setOf("kotlin/**", "**/*.kotlin_builtins", "META-INF/*.kotlin_module", "META-INF/*.version", "DebugProbesKt.bin")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        debug {
            val url = providers.gradleProperty("premiumUrl").orNull ?: "http://10.0.2.2:8787"
            val keys = providers.gradleProperty("premiumKeys").orNull ?: ""
            buildConfigField("String", "PREMIUM_URL", "\"${url.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
            buildConfigField("String", "PREMIUM_KEYS", "\"${keys.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
            buildConfigField("boolean", "PREMIUM", url.isNotEmpty().toString())
        }
        release {
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            val url = providers.gradleProperty("premiumUrl").orNull ?: ""
            val keys = providers.gradleProperty("premiumKeys").orNull ?: ""
            buildConfigField("String", "PREMIUM_URL", "\"${url.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
            buildConfigField("String", "PREMIUM_KEYS", "\"${keys.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
            buildConfigField("boolean", "PREMIUM", url.isNotEmpty().toString())
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub on the JVM, so the parser tests use the Maven artifact instead. It is
    // stricter than Android's fork in one place: it refuses duplicate keys, where Android keeps the last.
    testImplementation("org.json:json:20240303")
}
