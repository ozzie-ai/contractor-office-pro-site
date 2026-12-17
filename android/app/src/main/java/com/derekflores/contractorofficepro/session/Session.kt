package com.derekflores.contractorofficepro.session

import android.content.Context
import com.derekflores.contractorofficepro.BuildConfig
import com.derekflores.contractorofficepro.api.BackendClient
import com.derekflores.contractorofficepro.api.EstimateService
import com.derekflores.contractorofficepro.data.LocalStore
import com.derekflores.contractorofficepro.data.Repository
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.Member
import com.derekflores.contractorofficepro.model.Organization
import com.derekflores.contractorofficepro.model.newId
import com.derekflores.contractorofficepro.sync.SupabaseTransport
import com.derekflores.contractorofficepro.sync.SyncEngine
import com.derekflores.contractorofficepro.util.AppJson
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

/** The ready business: local data, sync and the AI backend. */
class Workspace(val repo: Repository, val sync: SyncEngine, val estimates: EstimateService?)

/**
 * Account + business state. Dev mode (ADR 0004): signs in anonymously, no login screen, like the iPhone app.
 * First run asks for the business name, then registers it with device-generated ids.
 */
class Session(context: Context) {
    sealed interface State {
        data object Loading : State
        data object NotConfigured : State
        /** First launch with no connection: anonymous sign-in needs the network once. */
        data object Offline : State
        data class NeedsBusiness(val userId: String) : State
        data class Ready(val workspace: Workspace) : State
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val store = LocalStore(File(appContext.filesDir, "db"))
    val photos = PhotoStore(File(appContext.filesDir, "media"))
    private val prefs = appContext.getSharedPreferences("cop", Context.MODE_PRIVATE)
    private val supabase: SupabaseClient? =
        if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) null
        else createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            install(Auth)
            install(Postgrest)
        }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state

    suspend fun start() {
        val client = supabase ?: run { _state.value = State.NotConfigured; return }
        runCatching { client.auth.awaitInitialization() }
        val userId = client.auth.currentUserOrNull()?.id ?: runCatching {
            client.auth.signInAnonymously()
            client.auth.currentUserOrNull()?.id
        }.getOrNull()
        if (userId == null) {
            // Already set up on this phone: work offline with local data.
            val member = store.members.live.firstOrNull()
            _state.value = if (member != null) ready(member.orgId, member.id) else State.Offline
            return
        }
        resolve(userId)
    }

    suspend fun createBusiness(name: String, ownerName: String, language: AppLanguage): Boolean {
        val needs = _state.value as? State.NeedsBusiness ?: return false
        val client = supabase ?: return false
        val orgId = newId()
        val memberId = newId()
        return runCatching {
            val serverOrgId = client.postgrest.rpc("create_org_for_user", buildJsonObject {
                put("p_org_id", orgId); put("p_member_id", memberId); put("p_org_name", name.trim())
                put("p_display_name", ownerName.trim()); put("p_language", language.code)
            }).data.trim('"')
            if (serverOrgId == orgId) {
                store.organizations.put(Organization(id = orgId, name = name.trim(), defaultLanguage = language.code, needsSync = false))
                store.members.put(Member(id = memberId, orgId = orgId, userId = needs.userId, displayName = ownerName.trim(),
                                         preferredLanguage = language.code))
                _state.value = ready(orgId, memberId)
                true
            } else {
                downloadMembership(needs.userId)
            }
        }.getOrDefault(false)
    }

    private suspend fun resolve(userId: String) {
        val local = store.members.live.firstOrNull { it.userId == userId }
        _state.value = when {
            local != null -> ready(local.orgId, local.id)
            runCatching { downloadMembership(userId) }.getOrDefault(false) -> return
            else -> State.NeedsBusiness(userId)
        }
    }

    /** An existing account on a reinstalled phone: pull its business and owner row. */
    private suspend fun downloadMembership(userId: String): Boolean {
        val client = supabase ?: return false
        val member = client.from("members").select {
            filter { eq("user_id", userId); exact("deleted_at", null) }
            limit(1)
        }.decodeList<JsonObject>().firstOrNull() ?: return false
        val orgId = member["org_id"]?.jsonPrimitive?.content ?: return false
        val org = client.from("organizations").select { filter { eq("id", orgId) }; limit(1) }
            .decodeList<JsonObject>().firstOrNull() ?: return false
        store.organizations.put(AppJson.decodeFromJsonElement(Organization.serializer(), org).copy(needsSync = false))
        val owner = AppJson.decodeFromJsonElement(Member.serializer(), member)
        store.members.put(owner)
        _state.value = ready(orgId, owner.id)
        return true
    }

    private fun ready(orgId: String, memberId: String): State.Ready {
        val client = supabase!!
        lateinit var sync: SyncEngine
        val repo = Repository(orgId, memberId, store, photos) { sync.syncSoon() }
        sync = SyncEngine(store, SupabaseTransport(client), orgId, com.derekflores.contractorofficepro.sync.PrefsCursorStore(prefs), scope)
        val backend = BuildConfig.BACKEND_URL.takeIf { it.isNotBlank() }?.let { url ->
            BackendClient(url) { client.auth.currentAccessTokenOrNull() ?: error("signed out") }
        }
        return State.Ready(Workspace(repo, sync, backend))
    }
}
