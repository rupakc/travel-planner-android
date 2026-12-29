package io.github.rupakc.travelplanner.core.data.impl

import io.github.rupakc.travelplanner.core.common.AppDispatchers
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.common.map
import io.github.rupakc.travelplanner.core.common.onFailure
import io.github.rupakc.travelplanner.core.common.onSuccess
import io.github.rupakc.travelplanner.core.data.di.ApplicationScope
import io.github.rupakc.travelplanner.core.data.repository.PlanWrite
import io.github.rupakc.travelplanner.core.data.repository.PlansRepository
import io.github.rupakc.travelplanner.core.database.CachedPlanEntity
import io.github.rupakc.travelplanner.core.database.PlanDao
import io.github.rupakc.travelplanner.core.datastore.SessionStore
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.AddCollaboratorRequest
import io.github.rupakc.travelplanner.core.model.plan.Collaborator
import io.github.rupakc.travelplanner.core.model.plan.CollaboratorRoleRequest
import io.github.rupakc.travelplanner.core.model.plan.CreatePlanRequest
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanCollaborators
import io.github.rupakc.travelplanner.core.model.plan.PlanInvite
import io.github.rupakc.travelplanner.core.model.plan.PlanLiveEvent
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.plan.PlanVotes
import io.github.rupakc.travelplanner.core.model.plan.PresenceRequest
import io.github.rupakc.travelplanner.core.model.plan.PresenceViewer
import io.github.rupakc.travelplanner.core.model.plan.SetVoteRequest
import io.github.rupakc.travelplanner.core.model.plan.SharedPlan
import io.github.rupakc.travelplanner.core.model.plan.UpdatePlanRequest
import io.github.rupakc.travelplanner.core.network.api.PlansApi
import io.github.rupakc.travelplanner.core.network.apiCall
import io.github.rupakc.travelplanner.core.network.sse.PlanEventsStreamClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.serialization.json.JsonObject

/**
 * Offline-first: reads come from Room; every successful network call writes through. Rows are read and
 * decoded on the IO dispatcher (never on a collector's Main thread), unchanged rows are not decoded again,
 * and every collector shares one decoded [plans] flow (performance review I4).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PlansRepositoryImpl
    @Inject
    constructor(
        private val api: PlansApi,
        private val dao: PlanDao,
        private val sessionStore: SessionStore,
        private val dispatchers: AppDispatchers,
        private val planEvents: PlanEventsStreamClient,
        @param:ApplicationScope private val scope: CoroutineScope,
    ) : PlansRepository {
        override val plans: Flow<List<Plan>> =
            sessionStore.session
                .map { it?.user?.username }
                .distinctUntilChanged()
                .flatMapLatest { username ->
                    if (username == null) {
                        flowOf(emptyList())
                    } else {
                        dao.observeAll(username).distinctUntilChanged().map { rows -> rows.mapNotNull { it.toPlan() } }
                    }
                }.flowOn(dispatchers.io)
                // Replay is dropped when the last collector leaves, so a later subscriber never sees a stale list first.
                .shareIn(scope, SharingStarted.WhileSubscribed(SHARE_STOP_MILLIS, 0), replay = 1)

        override fun plan(id: Long): Flow<Plan?> =
            sessionStore.session
                .flatMapLatest { session ->
                    if (session == null) flowOf(null) else dao.observeFor(id, session.user.username).distinctUntilChanged().map { it?.toPlan() }
                }.flowOn(dispatchers.io)

        /** Rewrites the cache only when the server's list differs from it, so observers don't decode every plan again. */
        override suspend fun refresh(): AppResult<Unit> =
            apiCall { api.list() }
                .onSuccess { list ->
                    val username = sessionStore.current()?.user?.username ?: return@onSuccess
                    val fresh = list.map { it.toEntity(username) }
                    val cached = dao.observeAll(username).first()
                    if (fresh.associateBy { it.id } != cached.associateBy { it.id }) dao.replaceAll(username, fresh)
                }
                .map { }

        /** A 404 means the plan is gone (deleted elsewhere or not this user's): its cached copy is evicted. */
        override suspend fun get(id: Long): AppResult<Plan> =
            apiCall { api.get(id) }
                .onSuccess { cache(it) }
                .onFailure { if (it is AppError.NotFound) dao.delete(id) }

        override suspend fun create(name: String, searchData: JsonObject, selections: PlanSelections): AppResult<Plan> =
            apiCall { api.create(CreatePlanRequest(name, searchData, selections)) }.onSuccess { cache(it) }

        override suspend fun update(id: Long, name: String?, selections: PlanSelections?): AppResult<Plan> =
            apiCall { api.update(id, UpdatePlanRequest(name, selections)) }.onSuccess { cache(it) }

        override suspend fun delete(id: Long): AppResult<Unit> = apiCall { api.delete(id) }.onSuccess { dao.delete(id) }.map { }

        override suspend fun share(id: Long): AppResult<String> =
            apiCall { api.share(id) }
                .map { it.shareToken }
                .onSuccess { token -> dao.get(id)?.toPlan()?.let { cache(it.copy(shareToken = token)) } }

        override suspend fun unshare(id: Long): AppResult<Unit> =
            apiCall { api.unshare(id) }
                .onSuccess { dao.get(id)?.toPlan()?.let { cache(it.copy(shareToken = null)) } }
                .map { }

        override suspend fun shared(token: String): AppResult<SharedPlan> = apiCall { api.shared(token) }

        override suspend fun collaborators(planId: Long): AppResult<PlanCollaborators> = apiCall { api.collaborators(planId) }

        override suspend fun addCollaborator(planId: Long, username: String, viewOnly: Boolean): AppResult<Collaborator> =
            apiCall { api.addCollaborator(planId, AddCollaboratorRequest(username.trim(), roleOf(viewOnly))) }

        override suspend fun setCollaboratorRole(planId: Long, username: String, viewOnly: Boolean): AppResult<Collaborator> =
            apiCall { api.setCollaboratorRole(planId, username, CollaboratorRoleRequest(roleOf(viewOnly))) }

        /** A replaced public link is read again, so the cached copy doesn't offer the old one offline. */
        override suspend fun removeCollaborator(planId: Long, username: String): AppResult<Boolean> =
            apiCall { api.removeCollaborator(planId, username) }
                .map { it.shareLinkReplaced }
                .onSuccess { replaced -> if (replaced) get(planId) }

        private fun roleOf(viewOnly: Boolean) = if (viewOnly) Collaborator.ROLE_VIEWER else Collaborator.ROLE_EDITOR

        override suspend fun invites(): AppResult<List<PlanInvite>> = apiCall { api.invites() }.map { it.invites }

        override suspend fun answerInvite(planId: Long, accept: Boolean): AppResult<Unit> =
            apiCall { if (accept) api.acceptInvite(planId) else api.declineInvite(planId) }.map { }.also { result ->
                if (accept && result is AppResult.Success) refresh()
            }

        override suspend fun saveSections(
            id: Long,
            name: String?,
            selections: PlanSelections,
            sections: JsonObject,
            baseVersion: Int?,
        ): AppResult<PlanWrite> {
            val result =
                apiCall {
                    api.update(id, UpdatePlanRequest(name = name, selections = selections, sections = sections, baseVersion = baseVersion))
                }
            return when (result) {
                is AppResult.Success -> {
                    cache(result.value)
                    AppResult.Success(PlanWrite.Saved(result.value))
                }

                is AppResult.Failure -> {
                    val err = result.error
                    // A 409 with code "conflict" means someone saved first; fetch the server's current plan to rebase onto.
                    // Other 409s (plan_limit, plan_storage_full) and every other error propagate unchanged.
                    if (err is AppError.Client && err.code == CONFLICT_CODE) {
                        get(id).map { PlanWrite.Conflict(it) }
                    } else {
                        AppResult.Failure(err)
                    }
                }
            }
        }

        override fun planEvents(id: Long): Flow<PlanLiveEvent> = planEvents.stream(id)

        override suspend fun presence(id: Long, editing: Boolean): AppResult<List<PresenceViewer>> =
            apiCall { api.presence(id, PresenceRequest(editing)) }.map { it.viewers }

        override suspend fun votes(id: Long): AppResult<PlanVotes> = apiCall { api.votes(id) }

        override suspend fun setVote(id: Long, itemKind: String, itemKey: String, vote: Int, label: String?): AppResult<PlanVotes> =
            apiCall { api.setVote(id, SetVoteRequest(itemKind, itemKey, vote, label)) }

        /** Cached under the signed-in user: a plan shared with them is owned by someone else but is theirs to read and edit. */
        private suspend fun cache(plan: Plan) {
            val username = sessionStore.current()?.user?.username ?: plan.username ?: return
            dao.upsert(plan.toEntity(username))
        }

        private fun Plan.toEntity(username: String) =
            CachedPlanEntity(
                id = id,
                username = username,
                name = name,
                json = TravelJson.encodeToString(Plan.serializer(), this),
                updatedAt = updatedAt.orEmpty(),
            )

        private fun CachedPlanEntity.toPlan(): Plan? = runCatching { TravelJson.decodeFromString(Plan.serializer(), json) }.getOrNull()

        private companion object {
            const val SHARE_STOP_MILLIS = 5_000L

            /** The `detail.code` the backend returns on an optimistic-version conflict (not plan_limit/storage_full). */
            const val CONFLICT_CODE = "conflict"
        }
    }
