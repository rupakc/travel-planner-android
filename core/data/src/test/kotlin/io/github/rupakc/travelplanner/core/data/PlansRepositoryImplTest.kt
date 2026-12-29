package io.github.rupakc.travelplanner.core.data

import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.impl.PlansRepositoryImpl
import io.github.rupakc.travelplanner.core.database.CachedPlanEntity
import io.github.rupakc.travelplanner.core.database.PlanDao
import io.github.rupakc.travelplanner.core.model.settings.Session
import io.github.rupakc.travelplanner.core.network.sse.PlanEventsStreamClient
import io.github.rupakc.travelplanner.core.network.sse.SseClient
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.TestNetwork
import io.github.rupakc.travelplanner.core.testing.fake.FakeSessionStore
import io.github.rupakc.travelplanner.core.testing.fake.TestUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Cached plan lookups are per user, and a 404 evicts the cached copy. */
class PlansRepositoryImplTest {
    /** In-memory [PlanDao] with the same query semantics. */
    private class MemoryPlanDao : PlanDao {
        val rows = MutableStateFlow(mapOf<Long, CachedPlanEntity>())

        @Volatile var observedOn: Thread? = null

        override fun observeAll(username: String): Flow<List<CachedPlanEntity>> =
            rows.map { m ->
                observedOn = Thread.currentThread()
                m.values.filter { it.username == username }.sortedByDescending { it.updatedAt }
            }

        override fun observe(id: Long): Flow<CachedPlanEntity?> = rows.map { it[id] }

        override fun observeFor(id: Long, username: String): Flow<CachedPlanEntity?> = rows.map { m -> m[id]?.takeIf { it.username == username } }

        override suspend fun get(id: Long): CachedPlanEntity? = rows.value[id]

        override suspend fun upsert(plan: CachedPlanEntity) = rows.update { it + (plan.id to plan) }

        override suspend fun delete(id: Long) = rows.update { it - id }

        override suspend fun deleteAllFor(username: String) = rows.update { m -> m.filterValues { it.username != username } }

        var replaceCalls = 0

        override suspend fun replaceAll(username: String, plans: List<CachedPlanEntity>) {
            replaceCalls++
            rows.update { m -> m.filterValues { it.username != username } + plans.associateBy { it.id } }
        }

        override suspend fun clear() = rows.update { emptyMap() }
    }

    private val server = MockWebServer()
    private val dao = MemoryPlanDao()
    private val sessions = FakeSessionStore(Session("token", TestUser))

    @Before fun setUp() = server.start()

    @After fun tearDown() = server.close()

    private fun TestScope.repository(): PlansRepositoryImpl {
        val dispatchers = TestAppDispatchers(Dispatchers.IO)
        val net = TestNetwork(server.url("/").toString(), sessions, dispatchers)
        val planEvents = PlanEventsStreamClient(SseClient(net.client, dispatchers), dispatchers)
        return PlansRepositoryImpl(net.api(), dao, sessions, dispatchers, planEvents, backgroundScope)
    }

    private fun cached(id: Long, username: String) =
        CachedPlanEntity(id, username, "P$id", """{"id":$id,"username":"$username","name":"P$id"}""", "2026-11-01 00:00:00")

    @Test
    fun `another account's cached plan is not visible`() =
        runTest {
            dao.upsert(cached(1, "bob"))
            dao.upsert(cached(2, TestUser.username))
            val repo = repository()
            assertNull(repo.plan(1).first())
            assertEquals("P2", repo.plan(2).first()?.name)
            sessions.state.value = null
            assertNull(repo.plan(2).first())
        }

    @Test
    fun `a 404 evicts the cached plan`() =
        runTest {
            dao.upsert(cached(2, TestUser.username))
            server.enqueue(MockResponse.Builder().code(404).body("""{"detail":"Plan not found"}""").build())
            val result = repository().get(2)
            assertTrue((result as AppResult.Failure).error is AppError.NotFound)
            assertNull(dao.get(2))
        }

    @Test
    fun `a network failure keeps the cached plan`() =
        runTest {
            dao.upsert(cached(2, TestUser.username))
            server.enqueue(MockResponse.Builder().code(500).body("""{"detail":"boom"}""").build())
            repository().get(2)
            assertEquals("P2", dao.get(2)?.name)
        }

    private val listBody =
        """[{"id":2,"username":"alice","name":"Lisbon","updated_at":"2026-11-02 00:00:00"},""" +
            """{"id":3,"username":"alice","name":"Rome","updated_at":"2026-11-01 00:00:00"}]"""

    @Test
    fun `refresh skips the cache rewrite when the server list is unchanged`() =
        runTest {
            repeat(2) { server.enqueue(MockResponse.Builder().code(200).body(listBody).build()) }
            val repo = repository()
            repo.refresh()
            assertEquals(1, dao.replaceCalls)
            assertEquals(listOf("Lisbon", "Rome"), repo.plans.first().map { it.name })
            repo.refresh()
            assertEquals(1, dao.replaceCalls)
            server.enqueue(MockResponse.Builder().code(200).body(listBody.replace("Rome", "Roma")).build())
            repo.refresh()
            assertEquals(2, dao.replaceCalls)
        }

    @Test
    fun `plans are read and decoded off the collector's thread`() =
        runTest {
            dao.upsert(cached(2, TestUser.username))
            assertEquals("P2", repository().plans.first().single().name)
            assertTrue(dao.observedOn != null && dao.observedOn != Thread.currentThread())
        }

    @Test
    fun `collaborators are listed with the owner`() =
        runTest {
            server.enqueue(
                MockResponse.Builder().code(200)
                    .body("""{"owner":"alice","collaborators":[{"username":"bob","role":"editor","invited_by":"alice"}]}""").build(),
            )
            val result = (repository().collaborators(7) as AppResult.Success).value
            assertEquals("alice", result.owner)
            assertEquals("bob", result.collaborators.single().username)
            assertEquals("/api/plans/7/collaborators", server.takeRequest().target)
        }

    @Test
    fun `an invite posts the trimmed username and returns the new collaborator`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(200).body("""{"username":"bob","role":"editor","invited_by":"alice"}""").build())
            val added = (repository().addCollaborator(7, "  bob ") as AppResult.Success).value
            assertEquals("bob", added.username)
            val req = server.takeRequest()
            assertEquals("POST", req.method)
            assertEquals("/api/plans/7/collaborators", req.target)
            assertEquals("""{"username":"bob","role":"editor"}""", req.body!!.utf8())
        }

    @Test
    fun `a collaborator can be invited to view, and changed later`() =
        runTest {
            repeat(2) { server.enqueue(MockResponse.Builder().code(200).body("""{"username":"bob","role":"viewer"}""").build()) }
            assertTrue((repository().addCollaborator(7, "bob", viewOnly = true) as AppResult.Success).value.isViewer)
            assertEquals("""{"username":"bob","role":"viewer"}""", server.takeRequest().body!!.utf8())
            assertTrue(repository().setCollaboratorRole(7, "bob", viewOnly = false) is AppResult.Success)
            val req = server.takeRequest()
            assertEquals("PUT /api/plans/7/collaborators/bob", "${req.method} ${req.target}")
            assertEquals("""{"role":"editor"}""", req.body!!.utf8())
        }

    @Test
    fun `a replaced public link is read again`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(200).body("""{"success":true,"share_link_replaced":true}""").build())
            server.enqueue(MockResponse.Builder().code(200).body("""{"id":7,"name":"Rome","share_token":"new"}""").build())
            val repo = repository()
            assertEquals(true, (repo.removeCollaborator(7, "bob") as AppResult.Success).value)
            assertEquals("new", repo.plan(7).first()?.shareToken)
        }

    @Test
    fun `a rejected invite keeps the backend message`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(404).body("""{"detail":"No active user with that username"}""").build())
            val error = (repository().addCollaborator(7, "nobody") as AppResult.Failure).error
            assertTrue(error is AppError.NotFound)
            assertEquals("No active user with that username", error.message)
        }

    @Test
    fun `removing and leaving call the same delete and 404 reads as an older backend`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(200).body("""{"success":true}""").build())
            assertTrue(repository().removeCollaborator(7, "bob") is AppResult.Success)
            val req = server.takeRequest()
            assertEquals("DELETE", req.method)
            assertEquals("/api/plans/7/collaborators/bob", req.target)
            server.enqueue(MockResponse.Builder().code(404).body("""{"detail":"Not Found"}""").build())
            assertTrue((repository().collaborators(7) as AppResult.Failure).error is AppError.NotFound)
        }

    @Test
    fun `a plan shared with the user is cached under the user, not the owner`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(200).body("""{"id":9,"username":"carol","name":"Shared","updated_at":"2026-12-16 00:00:00"}""").build())
            val repo = repository()
            repo.get(9)
            assertEquals("Shared", repo.plan(9).first()?.name)
            assertEquals(TestUser.username, dao.get(9)?.username)
        }

    @Test
    fun `accepting an invitation posts and refreshes the plans, a withdrawn one is a 404`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(200).body("""{"success":true}""").build())
            server.enqueue(MockResponse.Builder().code(200).body("[]").build())
            assertTrue(repository().answerInvite(7, accept = true) is AppResult.Success)
            assertEquals("POST /api/plan-invites/7/accept", server.takeRequest().let { "${it.method} ${it.target}" })
            assertEquals("GET /api/plans", server.takeRequest().let { "${it.method} ${it.target}" })
            server.enqueue(MockResponse.Builder().code(404).body("""{"detail":"No invitation"}""").build())
            assertTrue((repository().answerInvite(7, accept = false) as AppResult.Failure).error is AppError.NotFound)
            assertEquals("DELETE /api/plan-invites/7", server.takeRequest().let { "${it.method} ${it.target}" })
        }
}
