package app.kurozora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.test.LeakedWorkDispatcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.Closeable

/** Tests for the shared test tools in `app.kurozora.test`. */
class TestSupportToolsTest {

    private class RecordingViewModel : ViewModel() {
        var cleared = false
        var mainRanDuringClear = false
        var closeableClosed = false
        val work: Job = viewModelScope.launch { awaitCancellation() }

        init {
            addCloseable(Closeable { closeableClosed = true })
        }

        override fun onCleared() {
            cleared = true
            // Main must still be the test's dispatcher here, not the leaked-work one.
            CoroutineScope(Dispatchers.Main).launch { mainRanDuringClear = true }
        }
    }

    private fun MainDispatcherRule.runTest(body: MainDispatcherRule.() -> Unit) {
        apply(
            object : Statement() {
                override fun evaluate() = body()
            },
            Description.createTestDescription(TestSupportToolsTest::class.java, "inner"),
        ).evaluate()
    }

    @Test
    fun trackedViewModelIsClearedLikeOnADeviceWhenTheTestFinishes() {
        val rule = MainDispatcherRule()
        lateinit var vm: RecordingViewModel
        rule.runTest {
            vm = track(RecordingViewModel())
            assertFalse(vm.cleared)
            assertTrue(vm.work.isActive)
        }
        assertTrue(vm.cleared)
        assertTrue(vm.closeableClosed)
        assertTrue(vm.work.isCancelled)
        assertTrue("onCleared must run before Main is swapped out", vm.mainRanDuringClear)
    }

    @Test
    fun trackReturnsTheSameInstanceAndClearsEveryTrackedViewModel() {
        val rule = MainDispatcherRule()
        val vms = mutableListOf<RecordingViewModel>()
        rule.runTest {
            repeat(3) {
                val vm = RecordingViewModel()
                assertSame(vm, track(vm))
                vms += vm
            }
        }
        assertEquals(listOf(true, true, true), vms.map { it.cleared })
    }

    @Test
    fun eachTestStartsWithAFreshStore() {
        val rule = MainDispatcherRule()
        lateinit var first: RecordingViewModel
        rule.runTest { first = track(RecordingViewModel()) }
        lateinit var second: RecordingViewModel
        rule.runTest {
            second = track(RecordingViewModel())
            assertTrue(second.work.isActive)
        }
        assertTrue(first.cleared)
        assertTrue(second.cleared)
    }

    @Test
    fun liveWorkReachingMainAfterATestIsReportedWithThatTestsName() {
        val failOnLeak = LeakedWorkDispatcher.failOnLeak
        LeakedWorkDispatcher.failOnLeak = true
        try {
            val leakyScope = CoroutineScope(Job() + Dispatchers.Main)
            MainDispatcherRule().runTest { }
            // After the test: Main is the leaked-work dispatcher, so this is dropped and recorded.
            var ran = false
            leakyScope.launch { ran = true }
            assertFalse(ran)

            val error = runCatching { MainDispatcherRule().runTest { } }.exceptionOrNull()
            assertTrue(error is AssertionError)
            assertTrue(error!!.message!!.contains("inner(app.kurozora.TestSupportToolsTest) (1x)"))
            leakyScope.cancel()
        } finally {
            LeakedWorkDispatcher.failOnLeak = failOnLeak
            LeakedWorkDispatcher.reportLeaksQuietly()
        }
    }

    @Test
    fun workOfACancelledCoroutineIsNotALeak() {
        val failOnLeak = LeakedWorkDispatcher.failOnLeak
        LeakedWorkDispatcher.failOnLeak = true
        try {
            MainDispatcherRule().runTest { }
            val cancelledScope = CoroutineScope(Job() + Dispatchers.Main).apply { cancel() }
            cancelledScope.launch { }
            MainDispatcherRule().runTest { } // must not fail
        } finally {
            LeakedWorkDispatcher.failOnLeak = failOnLeak
            LeakedWorkDispatcher.reportLeaksQuietly()
        }
    }

    @Test
    fun awaitUntilReturnsOnceTheConditionHolds() = runBlocking {
        var checks = 0
        awaitUntil(timeoutMs = 1_000L, pollMs = 1L) { ++checks >= 3 }
        assertEquals(3, checks)
    }

    @Test
    fun awaitUntilFailsWithWhatItWaitedFor() = runBlocking {
        val error = runCatching {
            awaitUntil(timeoutMs = 50L, pollMs = 5L, description = "library to load") { false }
        }.exceptionOrNull()
        assertTrue(error is AssertionError)
        assertEquals("Timed out after 50ms waiting for library to load", error?.message)
    }
}
