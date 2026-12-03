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
 */
abstract class BuildLanguagePacks : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: DirectoryProperty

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
            // Same input, same bytes: fixed timestamps and file order.
            java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
                dir.walkTopDown().filter { it.isFile && it.name != "release.json" }
                    .sortedBy { it.relativeTo(dir).invariantSeparatorsPath }
                    .forEach { file ->
                        val entry = java.util.zip.ZipEntry(file.relativeTo(dir).invariantSeparatorsPath)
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

tasks.register<BuildLanguagePacks>("buildLanguagePacks") {
    group = "distribution"
    description = "Builds downloadable language packs and their index.json into build/packs."
    sources.set(layout.projectDirectory.dir("packs"))
    baseUrl.set(providers.gradleProperty("packBaseUrl").orElse(""))
    output.set(layout.buildDirectory.dir("packs"))
    // The core tests install every pack, so a broken pack fails the build.
    dependsOn(":core:test")
}
