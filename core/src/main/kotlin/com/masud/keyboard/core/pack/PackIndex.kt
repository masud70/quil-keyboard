package com.masud.keyboard.core.pack

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URISyntaxException

const val PACK_INDEX_SCHEMA_VERSION = 1

/** Largest pack archive the keyboard will download (FR-12). */
const val MAX_PACK_SIZE: Long = 64L * 1024 * 1024

/**
 * The list of downloadable language packs (FR-12), published as `index.json` next to the pack
 * archives (for example as GitHub Release assets). Every pack lists its size and SHA-256, so a
 * download is checked before anything is unpacked.
 */
@Serializable
data class PackIndex(
    val schemaVersion: Int,
    val packs: List<PackEntry>,
)

@Serializable
data class PackEntry(
    /** The language ID; the archive must contain `languages/<id>.json`. */
    val id: String,
    val name: String,
    val nativeName: String,
    /** Increases with every release of the pack; a higher version is offered as an update. */
    val version: Int,
    /** Archive URL, absolute or relative to the index. */
    val url: String,
    /** Archive size in bytes. */
    val size: Long,
    /** Lower-case hex SHA-256 of the archive. */
    val sha256: String,
    /** SPDX ID of the pack's licence (NFR-50). */
    val licence: String,
    /** `phonetic` or `direct`, as in the pack's language file, so lists can mark phonetic packs. */
    val input: String = "direct",
) {
    val isPhonetic: Boolean get() = input == "phonetic"
}

class PackException(message: String, cause: Throwable? = null) : Exception(message, cause)

object PackIndexLoader {
    private val json = Json { ignoreUnknownKeys = true }
    private val ID = Regex("[a-z][a-z0-9_]*")
    private val SHA256 = Regex("[0-9a-f]{64}")

    /**
     * Parses an index downloaded from [indexUrl] and resolves every pack URL against it.
     * Unknown properties are ignored so older apps can read newer indexes; packs with problems
     * are dropped, and their problems listed in [Result.problems].
     */
    fun load(text: String, indexUrl: String, allowInsecure: (URI) -> Boolean = { false }): Result {
        val index = try {
            json.decodeFromString(PackIndex.serializer(), text)
        } catch (e: SerializationException) {
            throw PackException("Invalid pack index: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw PackException("Invalid pack index: ${e.message}", e)
        }
        if (index.schemaVersion != PACK_INDEX_SCHEMA_VERSION) {
            throw PackException("Pack index schemaVersion ${index.schemaVersion} is not supported; update the app")
        }
        val base = parse(indexUrl) ?: throw PackException("Invalid index URL '$indexUrl'")
        val problems = ArrayList<String>()
        val seen = HashSet<String>()
        val packs = index.packs.mapNotNull { entry ->
            val issues = validate(entry)
            val resolved = parse(entry.url)?.let { runCatching { base.resolve(it) }.getOrNull() }
            when {
                resolved == null -> issues += "url '${entry.url}' is not a valid URL"
                !isAllowed(resolved, allowInsecure) -> issues += "url '$resolved' must use https"
            }
            if (!seen.add(entry.id)) issues += "id '${entry.id}' is listed twice"
            if (issues.isEmpty()) entry.copy(url = resolved.toString()) else {
                problems += issues.map { "${entry.id}: $it" }
                null
            }
        }
        return Result(packs, problems)
    }

    data class Result(val packs: List<PackEntry>, val problems: List<String>)

    fun validate(entry: PackEntry): MutableList<String> = buildList {
        if (!ID.matches(entry.id)) add("id must be lower_snake_case")
        if (entry.name.isBlank() || entry.nativeName.isBlank()) add("name and nativeName must not be blank")
        if (entry.version < 1) add("version must be 1 or more")
        if (entry.size !in 1..MAX_PACK_SIZE) add("size ${entry.size} is outside 1..$MAX_PACK_SIZE bytes")
        if (!SHA256.matches(entry.sha256)) add("sha256 must be 64 lower-case hex digits")
        if (entry.licence.isBlank()) add("licence must not be blank")
    }.toMutableList()

    /** Only https, except where [allowInsecure] says otherwise (a local test server). */
    fun isAllowed(uri: URI, allowInsecure: (URI) -> Boolean = { false }): Boolean =
        uri.isAbsolute && uri.host != null && (uri.scheme == "https" || (uri.scheme == "http" && allowInsecure(uri)))

    private fun parse(url: String): URI? = try {
        URI(url)
    } catch (_: URISyntaxException) {
        null
    }
}
