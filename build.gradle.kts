import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application) apply false
    // Applying the Kotlin JVM plugin here also pins the Kotlin version used by AGP's built-in Kotlin support.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

/**
 * Builds the downloadable language packs in `packs/` (FR-12) into `build/packs/`: one
 * `<id>-<version>.zip` per pack plus `index.json` with each archive's size and SHA-256. Upload
 * the folder's files as assets of a GitHub Release (see docs/language-packs.md).
 * `-PpackBaseUrl=https://...` makes the archive URLs absolute; by default they are relative to
 * the index.
 *
 * A pack's suggestion data (`suggest/`) is kept as text, like the app's, and compiled here by
 * core's own SuggestionCompiler: the zip holds `words.bin` and `next.bin`, which the phone
 * memory-maps, instead of the text.
 */
abstract class BuildLanguagePacks @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: DirectoryProperty

    @get:Classpath
    abstract val compiler: ConfigurableFileCollection

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:Input
    abstract val baseUrl: Property<String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun build() {
        val out = output.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        val slurper = groovy.json.JsonSlurper()
        val packs = sources.get().asFile.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }.map { dir ->
            val id = dir.name
            @Suppress("UNCHECKED_CAST")
            val release = slurper.parse(File(dir, "release.json")) as Map<String, Any>
            @Suppress("UNCHECKED_CAST")
            val language = slurper.parse(File(dir, "languages/$id.json")) as Map<String, Any>
            val version = (release["version"] as Number).toInt()
            val archive = File(out, "$id-$version.zip")
            // Pack path -> file: the pack's own files, with suggest/ replaced by its compiled form.
            val files = sortedMapOf<String, File>()
            dir.walkTopDown().filter { it.isFile && it.name != "release.json" }.forEach { files[it.relativeTo(dir).invariantSeparatorsPath] = it }
            val suggest = File(dir, "suggest")
            if (suggest.isDirectory) {
                files.keys.removeAll { it.startsWith("suggest/") }
                val compiled = File(workDir.get().asFile, "$id/suggest")
                compiled.deleteRecursively()
                exec.javaexec {
                    classpath = compiler
                    mainClass.set("com.masud.keyboard.core.suggest.SuggestionCompiler")
                    args(suggest.absolutePath, compiled.absolutePath)
                }
                compiled.walkTopDown().filter { it.isFile }.forEach { files["suggest/" + it.relativeTo(compiled).invariantSeparatorsPath] = it }
            }
            // Same input, same bytes: fixed timestamps and file order.
            java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
                files.forEach { (path, file) ->
                        val entry = java.util.zip.ZipEntry(path)
                        entry.setTimeLocal(java.time.LocalDateTime.of(1980, 1, 1, 0, 0))
                        zip.putNextEntry(entry)
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
            val sha = java.security.MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
                .joinToString("") { "%02x".format(it) }
            linkedMapOf(
                "id" to id,
                "name" to language["name"],
                "nativeName" to language["nativeName"],
                "input" to (language["input"] ?: "direct"),
                "version" to version,
                "url" to baseUrl.get() + archive.name,
                "size" to archive.length(),
                "sha256" to sha,
                "licence" to release["licence"],
            )
        }
        val index = linkedMapOf("schemaVersion" to 1, "packs" to packs)
        File(out, "index.json").writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(index)) + "\n")
        logger.lifecycle("Built ${packs.size} language packs in $out")
    }
}

// Core's SuggestionCompiler, run by buildLanguagePacks.
val suggestionCompiler: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME)) }
}
dependencies { suggestionCompiler(project(":core")) }

tasks.register<BuildLanguagePacks>("buildLanguagePacks") {
    group = "distribution"
    description = "Builds downloadable language packs and their index.json into build/packs."
    sources.set(layout.projectDirectory.dir("packs"))
    compiler.from(suggestionCompiler)
    workDir.set(layout.buildDirectory.dir("pack-suggest"))
    baseUrl.set(providers.gradleProperty("packBaseUrl").orElse(""))
    output.set(layout.buildDirectory.dir("packs"))
    // The core tests install every pack, so a broken pack fails the build.
    dependsOn(":core:test")
}
