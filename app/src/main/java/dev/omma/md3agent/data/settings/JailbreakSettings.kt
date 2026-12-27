package dev.omma.md3agent.data.settings

import kotlinx.serialization.Serializable

@Serializable
data class JailbreakPreset(
    val id: String,
    val name: String,
    val prompt: String,
    val description: String = "",
    val tags: Set<String> = emptySet(),
    val builtIn: Boolean = false,
)

/**
 * One user-managed preset repository (a GitHub repo, one prompt per file).
 * Only the file index is cached, never prompt texts. The built-in source is
 * "All My Jailbreaks": it can be disabled or refreshed but never deleted.
 */
@Serializable
data class PresetSource(
    val id: String,
    val url: String,
    val name: String = "",
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val cache: List<RemotePresetRef> = emptyList(),
    val cacheAt: Long = 0,
) {
    /** Repository identity for dedup; unparseable legacy URLs fall back to the raw string. */
    val key: String
        get() = PresetRepo.parse(url)?.let(PresetRepo::sourceKey) ?: "url:${url.trim().lowercase()}"

    val displayName: String
        get() = name.ifBlank {
            PresetRepo.parse(url)?.let { "${it.owner}/${it.repo}" } ?: url
        }

    companion object {
        const val BUILT_IN_ID = "builtin-all-my-jailbreaks"
        const val BUILT_IN_NAME = "All My Jailbreaks"

        fun builtIn(
            enabled: Boolean = true,
            cache: List<RemotePresetRef> = emptyList(),
            cacheAt: Long = 0,
        ): PresetSource = PresetSource(
            id = BUILT_IN_ID,
            url = PresetRepo.DEFAULT_URL,
            name = BUILT_IN_NAME,
            enabled = enabled,
            builtIn = true,
            cache = cache,
            cacheAt = cacheAt,
        )
    }
}

/** A not-yet-imported preset file together with the source it came from. */
data class RemotePresetEntry(val source: PresetSource, val ref: RemotePresetRef)

@Serializable
data class JailbreakSettings(
    val custom: List<JailbreakPreset> = emptyList(),
    val sessionPresets: Map<String, String> = emptyMap(),
    /** Preset applied to every chat/model unless the chat picked its own (or explicitly none). */
    val globalPresetId: String? = null,
    val hiddenBuiltIns: Set<String> = emptySet(),
    /**
     * Legacy single-repository fields, kept for migration and mirrored from
     * the built-in source on every source change so a downgrade still sees
     * it. New code reads [sources] instead.
     */
    val presetRepoUrl: String = PresetRepo.DEFAULT_URL,
    val presetRepoCache: List<RemotePresetRef> = emptyList(),
    val presetRepoCacheAt: Long = 0,
    /** All preset sources; empty until the first source change materializes the migration. */
    val presetSources: List<PresetSource> = emptyList(),
) {
    /**
     * Built-ins plus custom presets, with custom entries winning on id clashes.
     *
     * Editing a built-in used to store a second preset with the same id (and
     * `builtIn = true`) in [custom], so this list contained the id twice and
     * the LazyColumn keyed by preset id crashed with "Key was already used"
     * both right after saving and on every later visit to the tab. Deduping
     * here also heals data already stored in that broken shape.
     */
    fun available(): List<JailbreakPreset> {
        val overrides = custom.distinctByLast { it.id }
        val overriddenIds = overrides.mapTo(mutableSetOf()) { it.id }
        val builtIns = JailbreakCatalog.all.distinctBy { it.id }.filterNot { it.id in hiddenBuiltIns || it.id in overriddenIds }
        return builtIns + overrides
    }

    fun find(id: String?): JailbreakPreset? = id?.let { key -> available().firstOrNull { it.id == key } }

    fun forSession(chatId: String?): JailbreakPreset? {
        // A chat entry wins; the empty string is an explicit "no preset"
        // that also overrides the global one. No entry -> global default.
        val chosen = chatId?.let { sessionPresets[it] }
        return when {
            chosen == null -> find(globalPresetId)
            chosen.isEmpty() -> null
            else -> find(chosen)
        }
    }

    fun isGlobal(id: String): Boolean = globalPresetId == id

    fun applyGlobal(presetId: String?): JailbreakSettings = copy(globalPresetId = presetId)

    fun upsert(preset: JailbreakPreset): JailbreakSettings {
        // A saved preset is always the user's own copy; when it reuses a
        // built-in id it overrides (hides) the catalog entry instead of
        // duplicating it.
        val stored = preset.copy(builtIn = false)
        return copy(
            custom = if (custom.any { it.id == stored.id }) {
                custom.map { if (it.id == stored.id) stored else it }
            } else {
                custom + stored
            },
            hiddenBuiltIns = if (JailbreakCatalog.contains(stored.id)) {
                hiddenBuiltIns + stored.id
            } else {
                hiddenBuiltIns - stored.id
            },
        )
    }

    fun remove(id: String): JailbreakSettings {
        val wasCustom = custom.any { it.id == id }
        val inCatalog = JailbreakCatalog.contains(id)
        return copy(
            custom = custom.filterNot { it.id == id },
            // Deleting a custom override brings the built-in back, so chats
            // pointing at the id keep working; deleting a plain built-in
            // hides it and clears those chats.
            sessionPresets = if (inCatalog && wasCustom) sessionPresets else sessionPresets.filterValues { it != id },
            globalPresetId = if (inCatalog && wasCustom) globalPresetId else globalPresetId?.takeIf { it != id },
            hiddenBuiltIns = when {
                inCatalog && wasCustom -> hiddenBuiltIns - id
                inCatalog -> hiddenBuiltIns + id
                else -> hiddenBuiltIns
            },
        )
    }

    fun applyToSession(chatId: String, presetId: String?): JailbreakSettings = copy(
        // Explicit none is stored as "" so it can override the global preset.
        sessionPresets = sessionPresets + (chatId to (presetId ?: "")),
    )

    /**
     * Effective source list: the built-in "All My Jailbreaks" first, then the
     * user's sources, deduplicated by id and by repository identity so list
     * keys in the UI can never collide. Before the first source change the
     * list is synthesized from the legacy single-repository fields: a legacy
     * custom repository becomes a user source next to the built-in one, with
     * its cached index carried over.
     */
    fun sources(): List<PresetSource> {
        if (presetSources.isEmpty()) {
            val legacy = presetRepoUrl.trim()
            return when {
                legacy.isEmpty() || PresetRepo.isDefaultRepo(legacy) ->
                    listOf(PresetSource.builtIn(cache = presetRepoCache, cacheAt = presetRepoCacheAt))
                else -> listOf(
                    PresetSource.builtIn(),
                    legacySource(legacy),
                )
            }
        }
        val storedBuiltIn = presetSources.firstOrNull {
            it.id == PresetSource.BUILT_IN_ID || it.key == PresetRepo.defaultSourceKey
        }
        val builtIn = PresetSource.builtIn(
            enabled = storedBuiltIn?.enabled ?: true,
            cache = storedBuiltIn?.cache.orEmpty().distinctBy { it.path },
            cacheAt = storedBuiltIn?.cacheAt ?: 0,
        )
        val userSources = presetSources
            .filterNot { it.id == PresetSource.BUILT_IN_ID || it.key == PresetRepo.defaultSourceKey }
            .map { it.copy(builtIn = false, cache = it.cache.distinctBy { entry -> entry.path }) }
            .distinctBy { it.id }
            .distinctBy { it.key }
        return listOf(builtIn) + userSources
    }

    private fun legacySource(url: String): PresetSource {
        val ref = PresetRepo.parse(url)
        return if (ref != null) {
            PresetSource(
                id = PresetRepo.sourceId(ref),
                url = PresetRepo.canonicalUrl(ref),
                name = "${ref.owner}/${ref.repo}",
                cache = presetRepoCache,
                cacheAt = presetRepoCacheAt,
            )
        } else {
            // Unparseable legacy value: keep it visible so the user can
            // delete it instead of silently losing the setting.
            PresetSource(
                id = "src-legacy-${url.lowercase().hashCode().toUInt().toString(16)}",
                url = url,
                cache = presetRepoCache,
                cacheAt = presetRepoCacheAt,
            )
        }
    }

    /** Stores [list] and mirrors the built-in source into the legacy fields. */
    private fun withSources(list: List<PresetSource>): JailbreakSettings {
        val normalized = list.distinctBy { it.id }
        val builtIn = normalized.firstOrNull { it.id == PresetSource.BUILT_IN_ID }
        return copy(
            presetSources = normalized,
            presetRepoUrl = builtIn?.url ?: PresetRepo.DEFAULT_URL,
            presetRepoCache = builtIn?.cache ?: emptyList(),
            presetRepoCacheAt = builtIn?.cacheAt ?: 0,
        )
    }

    /**
     * The source [url] refers to: the existing one when that repository is
     * already added (including the built-in), otherwise a fresh enabled
     * source ready to store. Null when [url] is not a GitHub repository.
     */
    fun sourceFor(url: String): PresetSource? {
        val ref = PresetRepo.parse(url) ?: return null
        val key = PresetRepo.sourceKey(ref)
        return sources().firstOrNull { it.key == key } ?: PresetSource(
            id = PresetRepo.sourceId(ref),
            url = PresetRepo.canonicalUrl(ref),
            name = "${ref.owner}/${ref.repo}",
        )
    }

    /** Adds a source; adding an already-known repository just re-enables it. */
    fun addSource(url: String): JailbreakSettings {
        val source = sourceFor(url) ?: return this
        val current = sources()
        return if (current.any { it.id == source.id }) {
            withSources(current.map { if (it.id == source.id) it.copy(enabled = true) else it })
        } else {
            withSources(current + source)
        }
    }

    /** Deletes a user source. The built-in source cannot be deleted, only disabled. */
    fun removeSource(id: String): JailbreakSettings {
        if (id == PresetSource.BUILT_IN_ID) return this
        return withSources(sources().filterNot { it.id == id })
    }

    fun setSourceEnabled(id: String, enabled: Boolean): JailbreakSettings =
        withSources(sources().map { if (it.id == id) it.copy(enabled = enabled) else it })

    fun updateSourceCache(id: String, entries: List<RemotePresetRef>, at: Long): JailbreakSettings =
        withSources(
            sources().map {
                if (it.id == id) it.copy(cache = entries.distinctBy { entry -> entry.path }, cacheAt = at) else it
            },
        )

    /**
     * Importable files from all enabled sources, grouped by source in source
     * order. Keys (source id + path) are unique, so the UI list cannot hit
     * the duplicate-key crash even if a stored cache repeats a path.
     */
    fun remoteEntries(): List<RemotePresetEntry> = sources()
        .filter { it.enabled }
        .flatMap { source -> source.cache.map { RemotePresetEntry(source, it) } }
        .distinctBy { it.source.id to it.ref.path }

    /**
     * Id an import of [entry] from [source] will land on. A preset imported
     * before multi-source support carries the legacy (path-only) id; reusing
     * it updates that preset in place instead of creating a duplicate. The
     * description checks avoid hijacking a same-path preset that came from a
     * different repository: new imports record the source name in the
     * description, and only a description in the exact pre-multi-source
     * format ("provider / path", no source) is treated as a legacy import
     * from this source.
     */
    fun remotePresetId(source: PresetSource, entry: RemotePresetRef): String {
        val legacyId = PresetRepo.presetId(entry)
        if (source.builtIn) return legacyId
        val legacy = custom.firstOrNull { it.id == legacyId } ?: return PresetRepo.presetId(source.key, entry)
        val legacyDescription = listOf(entry.provider, entry.path)
            .filter { it.isNotBlank() }.joinToString(" / ")
        return if (source.displayName in legacy.description || legacy.description == legacyDescription) {
            legacyId
        } else {
            PresetRepo.presetId(source.key, entry)
        }
    }

    fun isImported(source: PresetSource, entry: RemotePresetRef): Boolean =
        custom.any { it.id == remotePresetId(source, entry) }

    /** Imports (or updates) one remote preset into the user's own presets. */
    fun importRemote(source: PresetSource, entry: RemotePresetRef, markdown: String): JailbreakSettings {
        val preset = PresetRepo.toPreset(entry, markdown, sourceName = source.displayName, sourceKey = source.key)
        return upsert(preset.copy(id = remotePresetId(source, entry)))
    }
}

/** Every whitespace-separated word of [query] must appear in some field (case-insensitive). */
internal fun matchesSearchQuery(query: String, fields: List<String>): Boolean {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return true
    val haystack = fields.joinToString("\n").lowercase()
    return tokens.all { it in haystack }
}

fun JailbreakPreset.matchesQuery(query: String): Boolean =
    matchesSearchQuery(query, listOf(name, description, tags.joinToString(" "), prompt))

fun RemotePresetEntry.matchesQuery(query: String): Boolean =
    matchesSearchQuery(query, listOf(ref.name, ref.provider, ref.path, source.displayName))

/** Like [distinctBy] but keeps the last occurrence of each key, in first-seen key order. */
private fun <T, K> List<T>.distinctByLast(key: (T) -> K): List<T> {
    val byKey = LinkedHashMap<K, T>()
    for (item in this) byKey[key(item)] = item
    return byKey.values.toList()
}
