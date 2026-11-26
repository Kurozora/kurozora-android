package app.kurozora.ui.components.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import kurozorakit.data.models.theme.Theme

/**
 * `ThemeCard` rendering directly from `kurozorakit.data.models.theme.Theme`
 * via the shared [TaxonomyCardLayout] (`16:9` dual-section gradient + bottom label bar,
 * or optional [detailed] hero layout).
 */
@Composable
fun ThemeCard(
    theme: Theme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detailed: Boolean = false,
) {
    val attrs = theme.attributes
    TaxonomyCardLayout(
        name = attrs.name.ifBlank { "Theme" },
        description = attrs.description,
        bgColor1 = parseHexColor(attrs.backgroundColor1, Color(0xFF0A84FF)),
        bgColor2 = parseHexColor(attrs.backgroundColor2, Color(0xFF0040DD)),
        symbolUrl = attrs.symbol.usableImageUrl(),
        onClick = onClick,
        modifier = modifier,
        detailed = detailed,
    )
}
