package app.kurozora.test

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.coroutines.CoroutineContext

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
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.setMain(LeakedWorkDispatcher)
    }
}

/**
 * Main dispatcher between tests: work still dispatched to Main by an earlier test's leaked
 * coroutines is dropped, so it can neither crash nor touch the next test's state. The next
 * test using [MainDispatcherRule] installs its own dispatcher. Not a `TestDispatcher`, so
 * `runTest` never shares its scheduler.
 */
object LeakedWorkDispatcher : CoroutineDispatcher() {
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = true

    override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
}
