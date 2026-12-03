import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin/JVM module: layout models, parsing, validation and input logic.
// Nothing here depends on Android, so it is tested on the plain JVM.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test.junit)
}

// The bundled layout and theme files live in the app's assets. BundledLayoutsTest and
// BundledThemesTest validate every one of them, and the app's preBuild depends on this test task,
// so a broken data file fails the build (FR-14, NFR-60).
val bundledAssetsDir = rootProject.layout.projectDirectory.dir("app/src/main/assets")
tasks.test {
    systemProperty("bundledAssetsDir", bundledAssetsDir.asFile.absolutePath)
    inputs.dir(bundledAssetsDir.dir("layouts"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("bundledLayouts")
    inputs.dir(bundledAssetsDir.dir("themes"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("bundledThemes")
    inputs.dir(bundledAssetsDir.dir("emoji"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("bundledEmoji")
    inputs.dir(bundledAssetsDir.dir("languages"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("bundledLanguages")
    // Suggestion data is text in app/src/main/suggest/; the app's build compiles it into assets.
    val suggestSources = rootProject.layout.projectDirectory.dir("app/src/main/suggest")
    systemProperty("suggestSourcesDir", suggestSources.asFile.absolutePath)
    inputs.dir(suggestSources)
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("suggestionData")
    // Downloadable language packs (FR-12) are checked like bundled ones.
    val packSources = rootProject.layout.projectDirectory.dir("packs")
    systemProperty("packSourcesDir", packSources.asFile.absolutePath)
    // Bangla is a pack too; many tests use its Avro rules and word data.
    systemProperty("banglaPackDir", packSources.dir("bn").asFile.absolutePath)
    inputs.dir(packSources)
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("packSources")
    // The website's typing guides are checked against the real conversions (LanguageGuidesTest).
    val website = rootProject.layout.projectDirectory.dir("website")
    systemProperty("websiteDir", website.asFile.absolutePath)
    inputs.dir(website.dir("languages"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("languageGuides")
    // The first Bangla suggester, a port of Avro's, kept as the evaluation's baseline.
    systemProperty("avroPortDir", layout.projectDirectory.dir("src/test/resources/avro-port").asFile.absolutePath)
    testLogging.showStandardStreams = true
}

// Phase 4 validation: suggestion quality on held-out text (docs/suggestions.md). The ordinary
// test run checks a small sample against minimum scores; this task measures the full sample and
// writes build/reports/suggestions.md. Not part of `check`, because it takes a minute or two.
val evaluateSuggestions by tasks.registering(Test::class) {
    description = "Measures suggestion accuracy and keystroke savings on held-out text."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*SuggestionEvaluationTest") }
    systemProperty("bundledAssetsDir", bundledAssetsDir.asFile.absolutePath)
    systemProperty("evaluationSentences", "2000")
    systemProperty("banglaPackDir", rootProject.layout.projectDirectory.dir("packs/bn").asFile.absolutePath)
    systemProperty("suggestSourcesDir", rootProject.layout.projectDirectory.dir("app/src/main/suggest").asFile.absolutePath)
    systemProperty("avroPortDir", layout.projectDirectory.dir("src/test/resources/avro-port").asFile.absolutePath)
    systemProperty("evaluationReport", layout.buildDirectory.file("reports/suggestions.md").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
    // The first Bangla suggester, a port of Avro's, kept as the evaluation's baseline.
    systemProperty("avroPortDir", layout.projectDirectory.dir("src/test/resources/avro-port").asFile.absolutePath)
    testLogging.showStandardStreams = true
}
