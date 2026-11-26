package app.kurozora.di

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.context.GlobalContext

/**
 * Resolves a [ViewModel] from Koin when the Koin context is active (normal app runtime),
 * falling back to Compose's default [viewModel] factory in isolated Compose Previews or tests.
 */
@Composable
inline fun <reified T : ViewModel> kurozoraViewModel(key: String? = null): T {
    return if (GlobalContext.getOrNull() != null) {
        koinViewModel(key = key)
    } else {
        viewModel(key = key)
    }
}
