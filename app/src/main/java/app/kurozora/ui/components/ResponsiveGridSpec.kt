package app.kurozora.ui.components

/**
 * Responsive column count for Episode grids (`SeasonDetailScreen`, `SearchScreen` Episodes, `ItemListScreen` Episodes):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–839dp`): 2 columns
 * - Wide (`>= 840dp`): 3 columns
 */
fun episodeGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 840f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Responsive column count for Detailed Anime Trailer grids (`TrailersScreen`):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–999dp`): 2 columns
 * - Wide (`>= 1000dp`): 3 columns
 */
fun trailerGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 1000f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Responsive column count for circular portrait grids (`Characters`, `People`, `Staff`):
 * - Phone (`< 600dp`): 3 columns
 * - Tablet (`600–839dp`): 4 columns
 * - Wide (`>= 840dp`): 6 columns
 */
fun portraitGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 840f -> 6
    maxWidthDp >= 600f -> 4
    else -> 3
}

/**
 * Responsive column count for split VA ↔ Character `CastCard` grids (`ItemListScreen` Cast):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–839dp`): 2 columns
 * - Wide (`>= 840dp`): 3 columns
 */
fun castGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 840f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Responsive column count for `16:9` banner `StudioCard` grids (`SearchScreen`, `ItemListScreen` Studios):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–839dp`): 2 columns
 * - Wide (`>= 840dp`): 3 columns
 */
fun studioGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 840f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Responsive column count for `ReviewCard` & `EntityFirstReviewCard` grids (`ItemListScreen`, `ProfileReviewsScreen`):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–839dp`): 2 columns
 * - Wide (`>= 840dp`): 3 columns
 */
fun reviewGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 840f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Responsive column count for horizontal `MediaCardViewMode.List` `GameCard` grids (`SearchScreen` Games):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–839dp`): 2 columns
 * - Wide (`>= 840dp`): 3 columns
 */
fun gameListGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 840f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Responsive column count for square `1:1` album artwork `SongCard` grids (`SearchScreen`, `ItemListScreen` Songs):
 * - Phone (`< 600dp`): 2 columns
 * - Tablet (`600–839dp`): 3 columns
 * - Wide (`840–1099dp`): 4 columns
 * - Desktop (`>= 1100dp`): 5 columns
 */
fun songGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 1100f -> 5
    maxWidthDp >= 840f -> 4
    maxWidthDp >= 600f -> 3
    else -> 2
}

/**
 * Responsive column count for Theme Store `AppThemeCard` grids (`ThemeStoreScreen`):
 * - Phone (`< 600dp`): 1 column
 * - Tablet (`600–1099dp`): 2 columns
 * - Wide / Desktop (`>= 1100dp`): 3 columns
 */
fun themeStoreGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp < 600f -> 1
    maxWidthDp < 1100f -> 2
    else -> 3
}
