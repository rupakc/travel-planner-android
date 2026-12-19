package io.github.rupakc.travelplanner.feedback

import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.fake.FakeFeedbackRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeFeedbackRepository()

    private fun vm() = FeedbackViewModel(repo)

    @Test
    fun `cannot send without a rating`() =
        runTest {
            val vm = vm()
            assertFalse(vm.state.value.canSend)
            vm.submit("results")
            assertTrue(repo.feedback.isEmpty())
            assertFalse(vm.state.value.done)
        }

    @Test
    fun `submit sends the rating, category and trimmed message, then marks done`() =
        runTest {
            val vm = vm()
            vm.setRating(4)
            vm.setCategory("bug")
            vm.setMessage("  it crashed  ")
            assertTrue(vm.state.value.canSend)
            vm.submit("results")
            val sent = repo.feedback.single()
            assertEquals(4, sent.rating)
            assertEquals("bug", sent.category)
            assertEquals("results", sent.page)
            assertEquals("it crashed", sent.message)
            assertTrue(vm.state.value.done)
            assertFalse(vm.state.value.submitting)
        }

    @Test
    fun `a blank message is sent as null`() =
        runTest {
            val vm = vm()
            vm.setRating(5)
            vm.setMessage("   ")
            vm.submit("home")
            assertNull(repo.feedback.single().message)
        }

    @Test
    fun `the message is capped at the max length`() =
        runTest {
            val vm = vm()
            vm.setMessage("x".repeat(FeedbackUiState.MAX_MESSAGE + 50))
            assertEquals(FeedbackUiState.MAX_MESSAGE, vm.state.value.message.length)
        }

    @Test
    fun `reset clears the state`() =
        runTest {
            val vm = vm()
            vm.setRating(3)
            vm.setCategory("praise")
            vm.setMessage("nice")
            vm.reset()
            assertEquals(FeedbackUiState(), vm.state.value)
        }
}
