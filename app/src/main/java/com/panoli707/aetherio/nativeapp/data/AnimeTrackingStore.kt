package com.panoli707.aetherio.nativeapp.data

import android.content.Context
import com.panoli707.aetherio.nativeapp.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal class AnimeTrackingStore(context: Context, private val api: AnimeTrackingApi = AnimeTrackingApi(), storageName: String = "aetherio_anime_accounts") {
    private val secrets = PrivateStore(context, storageName)
    private val pendingPreferences = context.applicationContext.getSharedPreferences("aetherio_pending_anime_progress", Context.MODE_PRIVATE)
    private val pendingMutex = Mutex()
    private val locks = AnimeService.entries.associateWith { Mutex() }
    private val mutableState = MutableStateFlow(AnimeTrackingState())
    val state = mutableState.asStateFlow()
    private fun change(service: AnimeService, block: (AnimeConnection) -> AnimeConnection) {
        mutableState.update { current -> current.copy(connections = current.connections + (service to block(current.connections.getValue(service)))) }
    }
    private fun clientId(service: AnimeService) = if (service == AnimeService.ANILIST) BuildConfig.ANILIST_CLIENT_ID else BuildConfig.MAL_CLIENT_ID
    suspend fun restore() = withContext(Dispatchers.IO) {
        AnimeService.entries.forEach { service -> locks.getValue(service).withLock {
            try {
                val raw = secrets.read("list_${service.name}")
                val session = secrets.read("token_${service.name}")?.let(OAuthSession::decode)
                if (raw != null && session != null) change(service) { AnimeAccountCodec.decode(raw).copy(
                    authorizationRequired = service == AnimeService.ANILIST && System.currentTimeMillis() >= session.expiresAt) }
            } catch (_: Exception) { change(service) { it.copy(error = "No se pudo abrir la conexión guardada. Puedes desconectarla y volver a vincularla.") } }
        } }
    }
    suspend fun begin(service: AnimeService): String = withContext(Dispatchers.IO) { locks.getValue(service).withLock {
        val pending = AnimeOAuth.pending(service, System.currentTimeMillis())
        secrets.write("pending_${service.name}", pending.encode())
        change(service) { it.copy(error = null) }
        try {
            if (service == AnimeService.ANILIST) api.aniListAuthorization(clientId(service), pending)
            else AnimeOAuth.authorize(clientId(service), pending)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            secrets.write("pending_${service.name}", null)
            change(service) { it.copy(error = "No se pudo iniciar la autorización segura. Comprueba la conexión y vuelve a intentarlo; tu cuenta anterior se conserva.") }
            error("AUTH_START")
        }
    } }
    suspend fun finish(raw: String) {
        val service = AnimeOAuth.service(raw) ?: return
        operation(service) {
            val pending = secrets.read("pending_${service.name}")?.let(OAuthPending::decode) ?: error("AUTH_STATE")
            val params = AnimeOAuth.callback(raw, pending, System.currentTimeMillis())
            secrets.write("pending_${service.name}", null) // Consume before exchanging credentials; a callback cannot be replayed.
            val session = if (service == AnimeService.ANILIST) {
                OAuthSession(params.getValue("access_token"), expiresAt = System.currentTimeMillis() + params.getValue("expires_in").toLong() * 1000)
            } else api.malToken(clientId(service), pending, params.getValue("code"))
            val account = api.account(service, session.access)
            secrets.write("token_${service.name}", session.encode())
            val connected = AnimeConnection(account, busy = true)
            secrets.write("list_${service.name}", AnimeAccountCodec.encode(connected))
            change(service) { connected }
            load(service, session.access)
        }
    }
    suspend fun disconnect(service: AnimeService) = withContext(Dispatchers.IO) { locks.getValue(service).withLock {
        try {
            listOf("token", "pending", "list").forEach { secrets.write("${it}_${service.name}", null) }
            change(service) { AnimeConnection() }
            mutableState.update { if (it.draft?.service == service) it.copy(draft = null) else it }
        } catch (_: Exception) { change(service) { it.copy(error = "No se pudo borrar la conexión. Vuelve a intentarlo.") } }
    } }
    private suspend fun access(service: AnimeService, forceRefresh: Boolean = false): String {
        val session = secrets.read("token_${service.name}")?.let(OAuthSession::decode) ?: error("AUTH_REQUIRED")
        if (!forceRefresh && System.currentTimeMillis() + 60_000 < session.expiresAt) return session.access
        if (service == AnimeService.ANILIST || session.refresh.isEmpty()) error("AUTH_REQUIRED")
        val refreshed = try { api.malToken(clientId(service), null, session.refresh) }
            catch (e: AnimeApiException) { if (e.status in listOf(400, 401)) error("AUTH_REQUIRED") else throw e }
        secrets.write("token_${service.name}", refreshed.encode()) // Persist rotation before using the new access token.
        return refreshed.access
    }
    private suspend fun <T> authenticated(service: AnimeService, block: suspend (String) -> T): T {
        return try { block(access(service)) }
        catch (e: AnimeApiException) {
            if (e.status != 401 || service != AnimeService.MAL) throw e
            block(access(service, forceRefresh = true)) // At most one refresh; never loop on authorization failure.
        }
    }
    private suspend fun load(service: AnimeService, token: String) {
        val account = api.account(service, token)
        val entries = api.list(service, account, token)
        val connected = AnimeConnection(account, entries, updatedAt = System.currentTimeMillis())
        secrets.write("list_${service.name}", AnimeAccountCodec.encode(connected))
        change(service) { connected }
    }
    suspend fun refresh(service: AnimeService) = operation(service) { authenticated(service) { load(service, it) } }
    suspend fun saveState(service: AnimeService, aniListId: Int, value: MediaListState) = operation(service) {
        val entry = api.catalog(service, aniListId)
        val progress = value.progress.coerceAtMost(entry.episodes.takeIf { it > 0 } ?: value.progress)
        val saved = authenticated(service) { api.update(service, it, entry, value.status, progress, value.score) }
        val current = state.value.connections.getValue(service)
        val changed = current.copy(entries = listOf(saved) + current.entries.filterNot { it.id == saved.id }, updatedAt = System.currentTimeMillis())
        secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
        change(service) { changed }
    }
    suspend fun remove(service: AnimeService, entry: AnimeEntry) = operation(service) {
        val current = state.value.connections.getValue(service)
        require(current.account != null)
        authenticated(service) { api.remove(service, it, entry) }
        val changed = current.copy(entries = current.entries.filterNot { it.id == entry.id }, updatedAt = System.currentTimeMillis())
        secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
        change(service) { changed }
    }
    suspend fun removeConfirmed(service: AnimeService, entry: AnimeEntry): Boolean = withContext(Dispatchers.IO) {
        locks.getValue(service).withLock {
            change(service) { it.copy(busy = true, error = null) }
            try {
                val current = state.value.connections.getValue(service)
                require(current.account != null) { "AUTH_REQUIRED" }
                authenticated(service) { api.remove(service, it, entry) }
                val changed = current.copy(entries = current.entries.filterNot { it.id == entry.id }, updatedAt = System.currentTimeMillis())
                secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
                change(service) { changed }
                true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                change(service) { it.copy(authorizationRequired = it.authorizationRequired ||
                    e is AnimeApiException && e.status == 401 || e.message == "AUTH_REQUIRED") }
                false
            } finally { change(service) { it.copy(busy = false) }
            }
        }
    }
    suspend fun restoreDeletedEntry(service: AnimeService, entry: AnimeEntry): Boolean = withContext(Dispatchers.IO) {
        locks.getValue(service).withLock {
            change(service) { it.copy(busy = true) }
            try {
                val current = state.value.connections.getValue(service)
                val restored = authenticated(service) { api.update(service, it, entry,
                    entry.status ?: AnimeStatus.PLANNED, entry.progress, entry.score) }
                val changed = current.copy(entries = listOf(restored) + current.entries.filterNot { it.id == restored.id },
                    updatedAt = System.currentTimeMillis())
                secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
                change(service) { changed }
                true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                change(service) { it.copy(authorizationRequired = it.authorizationRequired ||
                    e is AnimeApiException && e.status == 401 || e.message == "AUTH_REQUIRED") }
                false
            } finally { change(service) { it.copy(busy = false) }
            }
        }
    }
    suspend fun add(service: AnimeService, aniListId: Int, progress: Int) = operation(service) {
        val connection = state.value.connections.getValue(service)
        require(connection.account != null)
        val entry = api.catalog(service, aniListId)
        val actual = authenticated(service) { api.current(service, it, entry) }
        // Never replace an existing remote status/progress: after its first creation,
        // edits belong to AniList or MAL and are read-only from Aetherio's side.
        if (actual.status != null) return@operation
        val boundedProgress = progress.coerceAtMost(entry.episodes.takeIf { it > 0 } ?: progress)
        val status = AnimeSyncRules.initialStatus(entry, boundedProgress)
        val saved = authenticated(service) { api.update(service, it, actual, status, boundedProgress, 0.0) }
        val changed = connection.copy(entries = listOf(saved) + connection.entries.filterNot { it.id == saved.id }, updatedAt = System.currentTimeMillis())
        secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
        change(service) { changed }
    }
    suspend fun edit(service: AnimeService, aniListId: Int) = operation(service) {
        require(state.value.connections.getValue(service).account != null)
        val entry = api.catalog(service, aniListId)
        val actual = authenticated(service) { api.current(service, it, entry) }
        mutableState.update { it.copy(draft = AnimeDraft(service, actual)) }
    }
    fun dismissDraft() { mutableState.update { it.copy(draft = null) } }
    suspend fun update(service: AnimeService, entry: AnimeEntry, status: AnimeStatus, progress: Int, score: Double) = operation(service) {
        val current = state.value.connections.getValue(service)
        require(current.account != null && entry.id > 0)
        val actual = authenticated(service) { api.current(service, it, entry) }
        if (actual.status != entry.status || actual.progress != entry.progress || actual.score != entry.score) {
            val corrected = current.copy(entries = current.entries.map { if (it.id == entry.id) actual else it })
            secrets.write("list_${service.name}", AnimeAccountCodec.encode(corrected))
            change(service) { corrected }
            error("REMOTE_CHANGED")
        }
        // Read-before-write catches external edits; the services do not expose a conditional-write API.
        val saved = authenticated(service) { api.update(service, it, actual, status, progress, score) }
        val changed = current.copy(entries = listOf(saved) + current.entries.filterNot { it.id == entry.id }, updatedAt = System.currentTimeMillis())
        secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
        change(service) { changed }
    }
    /** Called only after a local episode has completed. Never decreases remote progress or overwrites a concurrent edit. */
    suspend fun syncPlaybackProgress(target: WatchTarget, history: List<WatchProgress>, enabled: Set<AnimeService>): ProgressSyncResult {
        val external = AnimeSyncRules.episode(target, SeriesIdentity.index) ?: return ProgressSyncResult.UNSUPPORTED
        if (history.none { it.watched && AnimeSyncRules.episode(it.target, SeriesIdentity.index) == external })
            return ProgressSyncResult.UNCHANGED
        // Playback can finish before the profile screen has restored its encrypted account snapshot.
        restore()
        var connected = false
        var wrote = false
        var conflict = false
        AnimeService.entries.filter { it in enabled }.forEach { service ->
            var serviceConflict = false
            operation(service) {
            val connection = state.value.connections.getValue(service)
            if (connection.account == null) return@operation
            connected = true
            val listed = connection.entries.firstOrNull { entry ->
                if (service == AnimeService.ANILIST) entry.id == external.first else entry.aniListId == external.first
            }
            val progress = external.second
            if (progress <= 0) return@operation
            val catalog = listed ?: authenticated(service) { api.catalog(service, external.first) }
            val actual = authenticated(service) { api.current(service, it, catalog) }
            if (listed == null && actual.status != null) {
                // The entry was added elsewhere after the local list snapshot. Refresh it, but don't write over it.
                val corrected = connection.copy(entries = listOf(actual) + connection.entries.filterNot { it.id == actual.id }, updatedAt = System.currentTimeMillis())
                secrets.write("list_${service.name}", AnimeAccountCodec.encode(corrected))
                change(service) { corrected }
                return@operation
            }
            if (listed != null && (actual.status != listed.status || actual.progress != listed.progress || actual.score != listed.score)) {
                val corrected = connection.copy(entries = connection.entries.map { if (it.id == listed.id) actual else it }, updatedAt = System.currentTimeMillis())
                secrets.write("list_${service.name}", AnimeAccountCodec.encode(corrected))
                change(service) { corrected }
                conflict = true
                serviceConflict = true
                error("REMOTE_CHANGED")
            }
            val bounded = progress.coerceAtMost(actual.episodes.takeIf { it > 0 } ?: progress)
            if (bounded <= actual.progress) return@operation
            val nextStatus = AnimeSyncRules.playbackStatus(actual, bounded)
            val statusUpdate = nextStatus.takeIf { it != actual.status }
            val saved = if (actual.status == null) {
                authenticated(service) { api.update(service, it, actual, nextStatus, bounded, actual.score) }
            } else authenticated(service) { api.updateProgress(service, it, actual, bounded, statusUpdate) }
            val changed = connection.copy(entries = listOf(saved) + connection.entries.filterNot { it.id == saved.id }, updatedAt = System.currentTimeMillis())
            secrets.write("list_${service.name}", AnimeAccountCodec.encode(changed))
            change(service) { changed }
            wrote = true
        }
            val connection = state.value.connections.getValue(service)
            if (connection.account != null && connection.error != null && !serviceConflict) enqueuePending(target, service)
            else removePending(target, service)
        }
        return when {
            conflict -> ProgressSyncResult.CONFLICT
            hasPending(target) -> ProgressSyncResult.PENDING
            wrote -> ProgressSyncResult.SYNCED
            !connected -> ProgressSyncResult.NOT_CONNECTED
            else -> ProgressSyncResult.UNCHANGED
        }
    }
    suspend fun retryPendingPlaybackProgress(history: List<WatchProgress>, enabled: Set<AnimeService>) {
        val pending = pendingMutex.withLock { decodePending() }
        for ((target, services) in pending) {
            val retry = services.intersect(enabled)
            if (retry.isNotEmpty()) syncPlaybackProgress(target, history, retry)
        }
    }
    suspend fun hasPending(target: WatchTarget): Boolean = pendingMutex.withLock { decodePending().any { it.first.key == target.key } }
    private fun decodePending(): List<Pair<WatchTarget, Set<AnimeService>>> = runCatching {
        val raw = pendingPreferences.getString("queue_v1", "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until minOf(array.length(), 500)).mapNotNull { index -> runCatching {
            val row = array.getJSONObject(index)
            val target = WatchProgressCodec.decodeTarget(row.getString("target")) ?: return@runCatching null
            val owners = row.optJSONObject("owners") ?: return@runCatching null
            val services = row.getJSONArray("services").let { values -> (0 until values.length()).mapNotNull { i ->
                runCatching { AnimeService.valueOf(values.getString(i)) }.getOrNull()
            }.filter { service -> AnimeSyncRules.pendingOwnerMatches(owners.optInt(service.name, -1),
                state.value.connections[service]?.account?.id) }.toSet() }
            target to services
        }.getOrNull() }.filter { it.second.isNotEmpty() }
    }.getOrDefault(emptyList())
    private suspend fun enqueuePending(target: WatchTarget, service: AnimeService) = pendingMutex.withLock {
        val values = decodePending().associate { it.first.key to (it.first to it.second) }.toMutableMap()
        val prior = values[target.key]
        values[target.key] = target to (prior?.second.orEmpty() + service)
        val encoded = JSONArray().apply { values.values.forEach { (item, services) ->
            put(pendingRow(item, services))
        } }.toString()
        check(pendingPreferences.edit().putString("queue_v1", encoded).commit())
    }
    private suspend fun removePending(target: WatchTarget, service: AnimeService) = pendingMutex.withLock {
        val values = decodePending().mapNotNull { (item, services) ->
            val remaining = if (item.key == target.key) services - service else services
            (item to remaining).takeIf { remaining.isNotEmpty() }
        }
        val encoded = JSONArray().apply { values.forEach { (item, services) ->
            put(pendingRow(item, services))
        } }.toString()
        check(pendingPreferences.edit().putString("queue_v1", encoded).commit())
    }
    private fun pendingRow(target: WatchTarget, services: Set<AnimeService>) = JSONObject()
        .put("target", WatchProgressCodec.encodeTarget(target))
        .put("services", JSONArray().apply { services.forEach { put(it.name) } })
        .put("owners", JSONObject().apply { services.forEach { put(it.name, state.value.connections[it]?.account?.id) } })
    private suspend fun operation(service: AnimeService, block: suspend () -> Unit) = withContext(Dispatchers.IO) {
        locks.getValue(service).withLock {
            change(service) { it.copy(busy = true, error = null) }
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = errorMessage(e)
                change(service) { it.copy(error = message, authorizationRequired = it.authorizationRequired || e is AnimeApiException && e.status == 401 || e.message == "AUTH_REQUIRED") }
            } finally { change(service) { it.copy(busy = false) } }
        }
    }

    private fun errorMessage(e: Exception): String = when {
        e is AnimeApiException && e.status == 429 -> "El servicio ha limitado las consultas. Reintenta dentro de ${e.retrySeconds.coerceAtLeast(60)} segundos."
        e is AnimeApiException && e.status in listOf(401, 403) || e.message == "AUTH_REQUIRED" -> "La autorización ha caducado o no es válida. Vuelve a conectar tu cuenta."
        e.message == "AUTH_DENIED" -> "Has cancelado la autorización. No se ha vinculado ninguna cuenta nueva."
        e.message == "REMOTE_CHANGED" -> "La lista remota cambió desde la última lectura. No se ha sobrescrito: revisa los nuevos datos y confirma otra vez."
        e.message == "NO_MAL_ID" -> "Esta entrega no tiene una equivalencia MyAnimeList confirmada. No se enviará a otro título."
        e.message == "NOT_IN_ANILIST" -> "No se encontró el anime en la lista remota. No se ha borrado de Aetherio."
        e is IllegalArgumentException || e.message == "AUTH_STATE" -> "No se pudo validar el retorno de autorización. Inicia la conexión otra vez y comprueba el URI registrado."
        else -> "No se pudo completar la operación. Los datos anteriores se conservan; comprueba la red y vuelve a intentarlo."
    }
}

internal object AnimeAccountCodec {
    fun encode(connection: AnimeConnection): String {
        val account = requireNotNull(connection.account)
        return JSONObject().put("schema", 1).put("id", account.id).put("name", account.name).put("avatar", account.avatar)
            .put("banner", account.banner).put("updated", connection.updatedAt).put("entries", JSONArray().apply {
                connection.entries.forEach { entry -> put(JSONObject().put("id", entry.id).put("al", entry.aniListId).put("mal", entry.malId)
                    .put("title", entry.title).put("poster", entry.poster).put("banner", entry.banner).put("movie", entry.movie)
                    .put("episodes", entry.episodes).put("progress", entry.progress).put("score", entry.score)
                    .put("status", entry.status?.name).put("favorite", entry.favorite).put("airingFinished", entry.airingFinished)) }
            }).toString()
    }
    fun decode(raw: String): AnimeConnection {
        val json = JSONObject(raw)
        require(json.getInt("schema") == 1)
        val array = json.getJSONArray("entries")
        require(array.length() <= 30_000)
        return AnimeConnection(AnimeAccount(json.getInt("id"), json.getString("name"), CatalogJson.image(json.optString("avatar")), CatalogJson.image(json.optString("banner"))),
            (0 until array.length()).map { i -> array.getJSONObject(i).let {
                AnimeEntry(it.getInt("id"), it.optInt("al").takeIf { id -> id > 0 }, it.optInt("mal").takeIf { id -> id > 0 },
                    it.getString("title"), CatalogJson.image(it.optString("poster")), CatalogJson.image(it.optString("banner")), it.optBoolean("movie"),
                    it.getInt("episodes"), it.getInt("progress"), it.getDouble("score"),
                    it.optString("status").takeIf(String::isNotEmpty)?.let(AnimeStatus::valueOf), it.optBoolean("favorite"),
                    airingFinished = it.optBoolean("airingFinished"))
            } }, updatedAt = json.getLong("updated"))
    }
}
