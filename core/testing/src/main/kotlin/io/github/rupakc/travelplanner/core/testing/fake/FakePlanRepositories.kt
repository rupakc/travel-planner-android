package io.github.rupakc.travelplanner.core.testing.fake

import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.common.map
import io.github.rupakc.travelplanner.core.data.plan.CurrentPlanStore
import io.github.rupakc.travelplanner.core.data.repository.ItemPhotosRepository
import io.github.rupakc.travelplanner.core.data.repository.PlanNameRepository
import io.github.rupakc.travelplanner.core.data.repository.PlanWrite
import io.github.rupakc.travelplanner.core.data.repository.PlansRepository
import io.github.rupakc.travelplanner.core.data.repository.SearchRepository
import io.github.rupakc.travelplanner.core.data.search.SearchLauncher
import io.github.rupakc.travelplanner.core.data.search.SearchLauncherImpl
import io.github.rupakc.travelplanner.core.domain.plan.generatePlanName
import io.github.rupakc.travelplanner.core.model.plan.Collaborator
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanCollaborators
import io.github.rupakc.travelplanner.core.model.plan.PlanDraft
import io.github.rupakc.travelplanner.core.model.plan.PlanInvite
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanLiveEvent
import io.github.rupakc.travelplanner.core.model.plan.PlanNameRequest
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.plan.PlanVotes
import io.github.rupakc.travelplanner.core.model.plan.PresenceViewer
import io.github.rupakc.travelplanner.core.model.plan.SetVoteRequest
import io.github.rupakc.travelplanner.core.model.plan.SharedPlan
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.search.searchKey
import io.github.rupakc.travelplanner.core.model.section.ItemImage
import io.github.rupakc.travelplanner.core.model.section.ItemPhotoSubject
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject

/** In-memory plans "server". Ids increment from 1; [failNext] makes the next call fail. */
class FakePlansRepository(initial: List<Plan> = emptyList()) : PlansRepository {
    private val store = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0) + 1
    var failNext: AppError? = null
    var sharedPlans: MutableMap<String, SharedPlan> = mutableMapOf()

    private fun <T> guard(block: () -> T): AppResult<T> {
        failNext?.let {
            failNext = null
            return AppResult.Failure(it)
        }
        return AppResult.Success(block())
    }

    override val plans: Flow<List<Plan>> = store

    override fun plan(id: Long): Flow<Plan?> = store.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun refresh(): AppResult<Unit> = guard { }

    override suspend fun get(id: Long): AppResult<Plan> =
        guard { store.value.firstOrNull { it.id == id } }
            .let { r ->
                if (r is AppResult.Success &&
                    r.value == null
                ) {
                    AppResult.Failure(AppError.NotFound("Plan not found"))
                } else {
                    r.map { it!! }
                }
            }

    override suspend fun create(name: String, searchData: JsonObject, selections: PlanSelections): AppResult<Plan> =
        guard {
            Plan(id = nextId++, username = "alice", name = name, searchData = searchData, selections = selections).also { plan ->
                store.update { listOf(plan) + it }
            }
        }

    override suspend fun update(id: Long, name: String?, selections: PlanSelections?): AppResult<Plan> {
        val existing = store.value.firstOrNull { it.id == id } ?: return AppResult.Failure(AppError.NotFound("Plan not found"))
        return guard {
            existing.copy(name = name ?: existing.name, selections = selections ?: existing.selections).also { updated ->
                store.update { list -> list.map { if (it.id == id) updated else it } }
            }
        }
    }

    override suspend fun delete(id: Long): AppResult<Unit> = guard { store.update { list -> list.filterNot { it.id == id } } }

    override suspend fun share(id: Long): AppResult<String> =
        guard {
            val token = "share-token-$id"
            store.update { list -> list.map { if (it.id == id) it.copy(shareToken = token) else it } }
            token
        }

    override suspend fun unshare(id: Long): AppResult<Unit> =
        guard {
            store.update { list -> list.map { if (it.id == id) it.copy(shareToken = null) else it } }
        }

    override suspend fun shared(token: String): AppResult<SharedPlan> =
        sharedPlans[token]?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.NotFound("Shared plan not found"))

    /** Collaborators per plan id and the owner [collaboratorOwner] they are reported under; [failNext] applies to these calls too. */
    val collaboratorsByPlan: MutableMap<Long, List<Collaborator>> = mutableMapOf()
    var collaboratorOwner: String = "alice"
    val removedCollaborators = mutableListOf<Pair<Long, String>>()

    override suspend fun collaborators(planId: Long): AppResult<PlanCollaborators> =
        guard { PlanCollaborators(collaboratorOwner, collaboratorsByPlan[planId].orEmpty()) }

    /** What the next removal answers: the plan's public link was replaced. */
    var replacesShareLink = false

    private fun role(viewOnly: Boolean) = if (viewOnly) Collaborator.ROLE_VIEWER else Collaborator.ROLE_EDITOR

    override suspend fun addCollaborator(planId: Long, username: String, viewOnly: Boolean): AppResult<Collaborator> =
        guard {
            Collaborator(username.trim(), role(viewOnly), invitedBy = collaboratorOwner).also { added ->
                collaboratorsByPlan[planId] = collaboratorsByPlan[planId].orEmpty() + added
            }
        }

    override suspend fun setCollaboratorRole(planId: Long, username: String, viewOnly: Boolean): AppResult<Collaborator> =
        guard {
            collaboratorsByPlan[planId] =
                collaboratorsByPlan[planId].orEmpty().map { if (it.username == username) it.copy(role = role(viewOnly)) else it }
            collaboratorsByPlan.getValue(planId).first { it.username == username }
        }

    override suspend fun removeCollaborator(planId: Long, username: String): AppResult<Boolean> =
        guard {
            collaboratorsByPlan[planId] = collaboratorsByPlan[planId].orEmpty().filterNot { it.username == username }
            removedCollaborators += planId to username
            replacesShareLink
        }

    /** Waiting invitations and the answers given (plan id to accepted). */
    var waitingInvites: List<PlanInvite> = emptyList()
    val answeredInvites = mutableListOf<Pair<Long, Boolean>>()

    override suspend fun invites(): AppResult<List<PlanInvite>> = guard { waitingInvites }

    override suspend fun answerInvite(planId: Long, accept: Boolean): AppResult<Unit> =
        guard {
            waitingInvites = waitingInvites.filterNot { it.planId == planId }
            answeredInvites += planId to accept
        }

    /** Live events to replay to a [planEvents] collector; votes/presence seeded per test. */
    var liveEvents: Flow<PlanLiveEvent> = emptyFlow()
    var viewers: List<PresenceViewer> = emptyList()
    var planVotes: PlanVotes = PlanVotes()
    val castVotes = mutableListOf<SetVoteRequest>()

    override suspend fun saveSections(
        id: Long,
        name: String?,
        selections: PlanSelections,
        sections: JsonObject,
        baseVersion: Int?,
    ): AppResult<PlanWrite> {
        val existing = store.value.firstOrNull { it.id == id } ?: return AppResult.Failure(AppError.NotFound("Plan not found"))
        return guard {
            existing.copy(name = name ?: existing.name, selections = selections, version = existing.versionOrOne + 1).also { updated ->
                store.update { list -> list.map { if (it.id == id) updated else it } }
            }
        }.map { PlanWrite.Saved(it) }
    }

    override fun planEvents(id: Long): Flow<PlanLiveEvent> = liveEvents

    override suspend fun presence(id: Long, editing: Boolean): AppResult<List<PresenceViewer>> = guard { viewers }

    override suspend fun votes(id: Long): AppResult<PlanVotes> = guard { planVotes }

    override suspend fun setVote(id: Long, itemKind: String, itemKey: String, vote: Int, label: String?): AppResult<PlanVotes> =
        guard {
            castVotes += SetVoteRequest(itemKind, itemKey, vote, label)
            planVotes
        }
}

/** Answers from [photos] by item name and records what was asked. */
class FakeItemPhotosRepository : ItemPhotosRepository {
    val photos = mutableMapOf<String, ItemImage>()
    val asked = mutableListOf<Pair<String, ItemPhotoSubject>>()

    override suspend fun find(section: String, destination: String, subject: ItemPhotoSubject, failedUrls: List<String>): ItemImage? {
        asked += section to subject
        return photos[subject.name]?.takeUnless { it.url in failedUrls }
    }
}

/** In-memory CurrentPlanStore with the real selection rules, saving through [plans]. */
class FakeCurrentPlanStore(private val plans: PlansRepository = FakePlansRepository()) : CurrentPlanStore {
    private val state = MutableStateFlow(PlanDraft())
    override val draft: StateFlow<PlanDraft> = state.asStateFlow()

    override fun toggle(item: PlanItem) =
        state.update {
            it.copy(selections = PlanSelectionRules.toggle(it.selections, item), dirty = true)
        }

    override fun isSelected(item: PlanItem): Boolean = PlanSelectionRules.isSelected(state.value.selections, item)

    override fun setSelections(selections: PlanSelections) = state.update { it.copy(selections = selections, dirty = true) }

    override fun rename(name: String) = state.update { it.copy(name = name, dirty = true) }

    override fun attachSearch(request: TravelSearchRequest, data: JsonObject?) =
        state.update { it.copy(searchRequest = request, searchData = data, searchKey = request.searchKey()) }

    override fun newPlan() {
        state.value = PlanDraft()
    }

    /** Every whole-draft replacement, in order (newPlan/reset are not recorded). */
    val replaced = mutableListOf<PlanDraft>()

    override fun replace(draft: PlanDraft) {
        replaced += draft
        state.value = draft
    }

    override fun load(plan: Plan): PlanDraft =
        PlanDraft(
            planId = plan.id.takeUnless { plan.isViewOnly },
            name = plan.name,
            searchRequest = plan.searchRequest,
            selections = plan.selections,
            searchKey = plan.searchRequest?.searchKey(),
            loadedPlan = true,
        ).also { state.value = it }

    override suspend fun reset() {
        state.value = PlanDraft()
    }

    override suspend fun load(planId: Long): AppResult<PlanDraft> = plans.get(planId).map { load(it) }

    override suspend fun save(name: String?): AppResult<Plan> {
        val d = state.value
        val planName = name ?: d.name ?: PlanDraft.DEFAULT_NAME
        val planId = d.planId
        val result =
            if (planId ==
                null
            ) {
                plans.create(planName, JsonObject(emptyMap()), d.selections)
            } else {
                plans.update(planId, planName, d.selections)
            }
        if (result is AppResult.Success) state.update { it.copy(planId = result.value.id, name = result.value.name, dirty = false) }
        return result
    }

    override fun snapshot(): PlanDraft = state.value

    override fun restore(snapshot: PlanDraft) {
        state.value = snapshot
    }
}

/** Records launches and behaves like the real launcher over the given fakes. */
class FakeSearchLauncher(
    private val plan: CurrentPlanStore = FakeCurrentPlanStore(),
    private val search: SearchRepository = FakeSearchRepository(),
) : SearchLauncher {
    val launched = mutableListOf<Pair<TravelSearchRequest, PlanSelections?>>()
    private val real = SearchLauncherImpl(plan, search)

    override fun startNewSearch(request: TravelSearchRequest, preloadSelections: PlanSelections?) {
        launched += request to preloadSelections
        real.startNewSearch(request, preloadSelections)
    }
}

/**
 * In-memory [PlanNameRepository] (batch-4 #7). By default it mirrors the production
 * local fallback — a catchy, city-based name from [generatePlanName] — so tests see
 * the same auto name whether or not `features.plan_namer` is on. Set [override] to
 * force a specific name (the LLM path), and read [requests] for what was asked.
 */
class FakePlanNameRepository(
    var override: String? = null,
) : PlanNameRepository {
    val requests = mutableListOf<PlanNameRequest>()

    override suspend fun autoName(request: PlanNameRequest, fallbackRandom: Random): String {
        requests += request
        override?.let { return it }
        val city = request.destination?.takeIf(String::isNotBlank) ?: request.destinations?.lastOrNull { it.isNotBlank() }
        return generatePlanName(city, request.interests, request.departureDate, fallbackRandom)
    }
}
