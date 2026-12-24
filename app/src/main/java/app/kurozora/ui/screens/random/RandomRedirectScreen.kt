package app.kurozora.ui.screens.random

import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.Result
import org.koin.compose.koinInject

/**
 * Resolves `/random` and `/random/{type}` (`anime`, `manga`, `games`, `songs`, `characters`, `people`, `studios`)
 * by fetching real catalog IDs from `KurozoraKit` and jumping straight to a randomly selected detail screen.
 */
@Composable
fun RandomRedirectScreen(
    mediaType: String,
    appState: KurozoraAppState,
    kurozoraKit: KurozoraKit = koinInject(),
) {
    val colors = LocalKurozoraColors.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val noItemsMessage = stringResource(R.string.random_no_items)
    var attempt by remember { mutableIntStateOf(0) }
    val normalizedType = mediaType.lowercase().ifBlank { "anime" }

    LaunchedEffect(normalizedType, attempt) {
        errorMessage = null
        val routeAndResult: Pair<String, Result<List<String>>> = when (normalizedType) {
            "manga", "literature", "literatures" -> "/manga" to kurozoraKit.charts().getChartsManga(limit = 25)
                .map { res -> res.data.map { it.id } }
            "game", "games" -> "/games" to kurozoraKit.charts().getChartsGames(limit = 25)
                .map { res -> res.data.map { it.id } }
            "song", "songs" -> "/songs" to kurozoraKit.charts().getChartsSongs(limit = 25)
                .map { res -> res.data.map { it.id } }
            "character", "characters" -> "/characters" to kurozoraKit.charts().getChartsCharacters(limit = 25)
                .map { res -> res.data.map { it.id } }
            "person", "people" -> "/people" to kurozoraKit.charts().getChartsPeople(limit = 25)
                .map { res -> res.data.map { it.id } }
            "studio", "studios" -> "/studios" to kurozoraKit.charts().getChartsStudios(limit = 25)
                .map { res -> res.data.map { it.id } }
            else -> "/anime" to kurozoraKit.charts().getChartsAnime(limit = 25)
                .map { res -> res.data.map { it.id } }
        }

        val (prefix, res) = routeAndResult
        when (res) {
            is Result.Success -> {
                val chosenId = res.data.filter { it.isNotBlank() }.randomOrNull()
                if (chosenId != null) {
                    appState.navigateReplacingCurrent("$prefix/$chosenId")
                } else {
                    errorMessage = noItemsMessage
                }
            }
            is Result.Error -> {
                errorMessage = ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    if (errorMessage != null) {
        ErrorState(
            message = errorMessage.orEmpty(),
            onRetry = { attempt += 1 }
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = colors.tint)
                Text(
                    text = stringResource(R.string.random_picking),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
