package app.kurozora.ui.screens.kotodama

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KotodamaTileState

/**
 * "How to Play" sheet explaining guesses, tile colors, hints and the daily puzzle
 * (mirrors iOS `KotodamaHowToPlayViewController`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KotodamaHowToPlaySheet(onDismiss: () -> Unit) {
    val colors = LocalKurozoraColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.bgSecondary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.kotodama_how_to_play),
                color = colors.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(stringResource(R.string.kotodama_how_to_play_intro), color = colors.textPrimary, fontSize = 15.sp)
            Text(stringResource(R.string.kotodama_how_to_play_guessing), color = colors.textPrimary, fontSize = 15.sp)
            Text(
                text = stringResource(R.string.kotodama_how_to_play_colors_title),
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            HowToPlayExample('K', KotodamaTileState.hit, stringResource(R.string.kotodama_how_to_play_hit))
            HowToPlayExample('A', KotodamaTileState.present, stringResource(R.string.kotodama_how_to_play_present))
            HowToPlayExample('Z', KotodamaTileState.miss, stringResource(R.string.kotodama_how_to_play_miss))
            Text(stringResource(R.string.kotodama_how_to_play_hints), color = colors.textPrimary, fontSize = 15.sp)
            Text(stringResource(R.string.kotodama_how_to_play_daily), color = colors.textSecondary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun HowToPlayExample(letter: Char, state: KotodamaTileState, text: String) {
    val colors = LocalKurozoraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KotodamaTileView(tile = KotodamaTile.Revealed(letter, state), modifier = Modifier.size(40.dp))
        Text(text = text, color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}
