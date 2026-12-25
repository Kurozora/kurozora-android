package app.kurozora.test

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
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
    private var viewModelStore = ViewModelStore()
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
        viewModelStore = ViewModelStore()
        trackedCount = 0
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        try {
            viewModelStore.clear()
        } finally {
            Dispatchers.setMain(LeakedWorkDispatcher)
        }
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
