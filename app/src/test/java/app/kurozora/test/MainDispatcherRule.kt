package app.kurozora.test

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass

/**
 * Replaces [Dispatchers.Main] with an [UnconfinedTestDispatcher] during JVM unit tests
 * (matching `kurozora-android`'s `MainDispatcherRule`).
 *
 * Most tests create ViewModels and never clear them, so their `viewModelScope` work (often
 * waiting on mock network calls on IO threads) outlives the test. After `resetMain()` such a
 * coroutine resuming on Main crashed with "Dispatchers.Main was accessed when the platform
 * dispatcher was absent", and kotlinx-coroutines-test reported that crash in whichever test
 * ran next (`UncaughtExceptionsBeforeTest`), making unrelated tests fail at random.
 * When a test finishes, Main therefore becomes [LeakedWorkDispatcher], which drops that work.
 *
 * Pass every ViewModel a test creates through [track]: when the test finishes it is cleared
 * as on a device (`onCleared`, its closeables and `viewModelScope` cancelled) while Main is
 * still the test's dispatcher, so its work stops instead of leaking.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    private val viewModelStore = ViewModelStore()
    private var trackedCount = 0

    /** Returns [viewModel], cleared when the test finishes. */
    fun <T : ViewModel> track(viewModel: T): T {
        val factory = object : ViewModelProvider.Factory {
            override fun <V : ViewModel> create(modelClass: KClass<V>, extras: CreationExtras): V {
                @Suppress("UNCHECKED_CAST")
                return viewModel as V
            }
        }
        val provider = ViewModelProvider.create(viewModelStore, factory)
        val tracked = provider["tracked_${trackedCount++}", viewModel::class]
        check(tracked === viewModel) { "ViewModel store returned another instance" }
        return viewModel
    }

    override fun starting(description: Description) {
        LeakedWorkDispatcher.reportLeaks()
        setMainRetrying(dispatcher)
    }

    override fun finished(description: Description) {
        try {
            viewModelStore.clear()
        } finally {
            LeakedWorkDispatcher.lastFinishedTest = description.displayName
            setMainRetrying(LeakedWorkDispatcher)
        }
    }

    /**
     * `setMain` fails if another thread reads Main at that moment, e.g. a cancelled request
     * returning on an IO thread just as the test ends. That read is brief, so try again.
     */
    private fun setMainRetrying(main: CoroutineDispatcher) {
        repeat(SET_MAIN_ATTEMPTS - 1) {
            try {
                Dispatchers.setMain(main)
                return
            } catch (e: IllegalStateException) {
                if (e.message?.contains("concurrently") != true) throw e
                Thread.sleep(1L)
            }
        }
        Dispatchers.setMain(main)
    }

    private companion object {
        const val SET_MAIN_ATTEMPTS = 50
    }
}

/**
 * Main dispatcher between tests: work still dispatched to Main by an earlier test's leaked
 * coroutines is dropped, so it can neither crash nor touch the next test's state. The next
 * test using [MainDispatcherRule] installs its own dispatcher. Not a `TestDispatcher`, so
 * `runTest` never shares its scheduler.
 *
 * Live work that arrives here is recorded with the test that finished last, and the next
 * test using the rule reports it ([reportLeaks]). Work of an already cancelled coroutine,
 * such as a cleared ViewModel's request coming back, is only its cancellation and is not
 * counted.
 */
object LeakedWorkDispatcher : CoroutineDispatcher() {
    /**
     * When true, leaked work fails the next test using the rule, naming the test that leaked it;
     * when false it is only printed. Work leaked after the last such test goes unreported.
     */
    var failOnLeak = true

    @Volatile
    internal var lastFinishedTest: String? = null

    private val leaks = ConcurrentLinkedQueue<String>()

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = true

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (context[Job]?.isCancelled == true) return
        leaks.add(lastFinishedTest ?: "an unknown test")
    }

    /** Forgets recorded leaks without reporting them; for the rule's own tests. */
    internal fun reportLeaksQuietly() {
        leaks.clear()
    }

    /** Reports, and forgets, work that reached Main after a test finished. */
    fun reportLeaks() {
        val leakedBy = generateSequence { leaks.poll() }.toList()
        if (leakedBy.isEmpty()) return
        val message = "Work reached Dispatchers.Main after these tests finished; clear or cancel " +
            "its scope before the test ends: " +
            leakedBy.groupingBy { it }.eachCount().entries.joinToString { "${it.key} (${it.value}x)" }
        if (failOnLeak) throw AssertionError(message)
        System.err.println("LEAKED_MAIN_WORK $message")
    }
}
