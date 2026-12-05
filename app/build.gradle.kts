import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val packIndexUrl: String = providers.gradleProperty("packIndexUrl").orElse("").get()

fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// Release signing key (docs/releasing.md). Read from the environment so the key and its password
// never live in the repository. Without them, release builds are unsigned.
val releaseKeystore: String? = providers.environmentVariable("QUIL_KEYSTORE").orNull
val releaseKeystorePassword: String? = providers.environmentVariable("QUIL_KEYSTORE_PASSWORD").orNull

android {
    namespace = "com.masud.keyboard"
    // Current AndroidX requires API 37.1+ to compile against; targetSdk stays at 37.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.masud.keyboard"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.2.2"
        // Where the downloadable language packs are listed (FR-12): `-PpackIndexUrl=https://...`
        // or `packIndexUrl=` in gradle.properties. Empty means this build offers no downloads.
        buildConfigField("String", "PACK_INDEX_URL", quoted(packIndexUrl))
    }

    signingConfigs {
        if (releaseKeystore != null && releaseKeystorePassword != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = releaseKeystorePassword
                keyAlias = "quil"
                keyPassword = releaseKeystorePassword
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "PERF_LOGGING", "true")
            // gradle.properties sets the published address. Override it with
            // `-PpackIndexUrl=http://127.0.0.1:8765/index.json` to test packs served from this
            // computer through `adb reverse` (see docs/language-packs.md); if it is ever emptied,
            // debug builds fall back to that local server.
            buildConfigField("String", "PACK_INDEX_URL", quoted(packIndexUrl.ifEmpty { "http://127.0.0.1:8765/index.json" }))
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "PERF_LOGGING", "false")
            signingConfig = signingConfigs.findByName("release")
        }
        // Optimised like release, signed with the debug key, with timing logs on: use this to
        // measure the performance baseline (docs/performance-baseline.md).
        create("profile") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            buildConfigField("boolean", "PERF_LOGGING", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Robolectric renders the keyboard on the JVM in KeyboardRenderTest.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.androidx.datastore)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

// A bundled layout file that fails schema validation fails the app build (FR-14, NFR-60).
tasks.named("preBuild") { dependsOn(":core:test") }

// Suggestion data (docs/suggestions.md) is kept as text in src/main/suggest/ and compiled into
// assets/suggest/ at build time, by core's own parser. The keyboard extracts the compiled files
// once and memory-maps them instead of parsing text.
val suggestionCompiler: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME)) }
}
dependencies { suggestionCompiler(project(":core")) }

abstract class CompileSuggestionData @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: DirectoryProperty

    @get:Classpath
    abstract val compiler: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun compile() {
        val out = output.get().asFile
        out.deleteRecursively()
        exec.javaexec {
            classpath = compiler
            mainClass.set("com.masud.keyboard.core.suggest.SuggestionCompiler")
            args(sources.get().asFile.absolutePath, File(out, "suggest").absolutePath)
        }
    }
}

val compileSuggestionData = tasks.register<CompileSuggestionData>("compileSuggestionData") {
    sources.set(layout.projectDirectory.dir("src/main/suggest"))
    compiler.from(suggestionCompiler)
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(compileSuggestionData, CompileSuggestionData::output)
    }
}
