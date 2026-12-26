package app.kurozora.ui.navigation

import app.kurozora.core.config.FeatureFlags
import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import app.kurozora.ui.screens.profile.settings.LibraryEmbedEditorScreen
import app.kurozora.ui.screens.profile.settings.LibraryEmbedsScreen
import app.kurozora.ui.screens.digest.DigestScreen
import app.kurozora.ui.screens.upnext.UpNextScreen
import app.kurozora.ui.screens.upnext.UpNextTab
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import app.kurozora.ui.components.KurozoraAdaptiveShell
import app.kurozora.ui.state.NavigationDirection
import kotlin.math.roundToInt
import app.kurozora.ui.screens.airseason.AirSeasonScreen
import app.kurozora.ui.screens.auth.AuthScreen
import app.kurozora.ui.screens.auth.SignUpChildScreen
import app.kurozora.ui.screens.charts.ChartsScreen
import app.kurozora.ui.screens.contribution.CommunityReviewScreen
import app.kurozora.ui.screens.contribution.ContributionsHubScreen
import app.kurozora.ui.screens.contribution.MyContributionsScreen
import app.kurozora.ui.screens.contribution.editor.CatalogEditorScreen
import app.kurozora.ui.screens.contribution.editor.CatalogEditorTarget
import app.kurozora.ui.screens.contribution.staff.DeletedEntriesScreen
import app.kurozora.ui.screens.contribution.staff.EntryHistoryScreen
import app.kurozora.ui.screens.contribution.staff.EntryLocksScreen
import app.kurozora.ui.screens.contribution.staff.EntryRemovalScreen
import app.kurozora.ui.screens.contribution.staff.EpisodeToolsScreen
import app.kurozora.ui.screens.contribution.staff.ImporterSuggestionsScreen
import app.kurozora.ui.screens.contribution.staff.RefreshSourcesScreen
import app.kurozora.ui.screens.contribution.staff.RenumberEpisodesScreen
import app.kurozora.ui.screens.contribution.staff.StaffReviewQueueScreen
import app.kurozora.ui.screens.moderation.AccountTimeoutScreen
import app.kurozora.ui.screens.moderation.StaffUserModerationScreen
import kurozorakit.data.enums.ContributionEntryKind
import app.kurozora.ui.screens.detail.character.CharacterDetailScreen
import app.kurozora.ui.screens.detail.episode.EpisodeDetailScreen
import app.kurozora.ui.screens.detail.game.GameDetailScreen
import app.kurozora.ui.screens.detail.literature.LiteratureDetailScreen
import app.kurozora.ui.screens.detail.parentalguide.ParentsGuideScreen
import app.kurozora.ui.screens.detail.person.PersonDetailScreen
import app.kurozora.ui.screens.detail.season.SeasonDetailScreen
import app.kurozora.ui.screens.detail.show.ShowDetailScreen
import app.kurozora.ui.screens.detail.song.SongDetailScreen
import app.kurozora.ui.screens.detail.studio.StudioDetailScreen
import app.kurozora.ui.screens.explore.ExploreScreen
import app.kurozora.ui.screens.favorite.FavoriteScreen
import app.kurozora.ui.screens.feed.FeedScreen
import app.kurozora.ui.screens.feed.FeedThreadScreen
import app.kurozora.ui.screens.feed.activity.FeedActivityScreen
import app.kurozora.ui.screens.feed.bookmarks.FeedBookmarksScreen
import app.kurozora.ui.screens.kotodama.KotodamaArchiveScreen
import app.kurozora.ui.screens.kotodama.KotodamaGameScreen
import app.kurozora.ui.screens.kotodama.KotodamaHubScreen
import app.kurozora.ui.screens.kotodama.KotodamaLeaderboardsScreen
import app.kurozora.ui.screens.kotodama.KotodamaPuzzle
import app.kurozora.ui.screens.kotodama.KotodamaStatsScreen
import app.kurozora.ui.screens.kotodama.isValidKotodamaDate
import app.kurozora.ui.screens.leaderboard.LeaderboardScreen
import app.kurozora.ui.screens.library.LibraryScreen
import app.kurozora.ui.screens.list.ItemListScreen
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.notification.NotificationScreen
import app.kurozora.ui.screens.profile.ProfileScreen
import app.kurozora.ui.screens.profile.settings.ActiveSessionsScreen
import app.kurozora.ui.screens.profile.settings.AppIconsScreen
import app.kurozora.ui.screens.profile.settings.BlockedAccountsScreen
import app.kurozora.ui.screens.profile.settings.ChangePasswordScreen
import app.kurozora.ui.screens.profile.settings.EmailVerificationScreen
import app.kurozora.ui.screens.profile.settings.PasskeysSettingsScreen
import app.kurozora.ui.screens.profile.settings.PersonalInformationScreen
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.SettingsScreen
import app.kurozora.ui.screens.profile.settings.StickersScreen
import app.kurozora.ui.screens.profile.settings.ThemeStoreScreen
import app.kurozora.ui.screens.profile.settings.TwoFactorSettingsScreen
import app.kurozora.ui.screens.profile.settings.family.ChildAccountSettingsScreen
import app.kurozora.ui.screens.profile.settings.family.CreateChildAccountScreen
import app.kurozora.ui.screens.profile.settings.family.FamilySettingsScreen
import app.kurozora.ui.screens.profile.subscreens.ProfileAchievementsScreen
import app.kurozora.ui.screens.profile.subscreens.ProfileFollowersScreen
import app.kurozora.ui.screens.profile.subscreens.ProfileFollowingScreen
import app.kurozora.ui.screens.profile.subscreens.ProfileReviewsScreen
import app.kurozora.ui.screens.random.RandomRedirectScreen
import app.kurozora.ui.screens.recap.RecapItemScreen
import app.kurozora.ui.screens.reminder.ReminderScreen
import app.kurozora.ui.screens.schedule.ScheduleScreen
import app.kurozora.ui.screens.search.SearchScreen
import app.kurozora.ui.screens.subscription.KurozoraPlusScreen
import app.kurozora.ui.screens.subscription.TipJarScreen
import app.kurozora.ui.screens.trailers.TrailersScreen
import app.kurozora.ui.screens.welcome.WelcomeScreen
import app.kurozora.ui.state.KurozoraAppState
import kurozorakit.data.enums.KKLibrary
import java.net.URLDecoder

/**
 * `AppNavHost` & `KurozoraRouter` routing all `https://kurozora.app` routes using real SDK entity IDs.
 */
@Composable
fun AppNavHost(
    appState: KurozoraAppState
) {
    KurozoraRouter(appState = appState)
}

private val PARENTS_GUIDE_SUB_ROUTES = setOf(
    "parents-guide", "parental-guide", "parentalguide"
)

private val SHOW_PAGINATED_SUB_ROUTES = setOf(
    "seasons", "cast", "characters", "songs", "staff", "studios", "reviews",
    "related-shows", "related-literatures", "related-games", "more-by-studio"
)

private val LITERATURE_PAGINATED_SUB_ROUTES = setOf(
    "cast", "characters", "staff", "studios", "reviews",
    "related-shows", "related-literatures", "related-games", "more-by-studio"
)

private val GAME_PAGINATED_SUB_ROUTES = setOf(
    "cast", "characters", "songs", "staff", "studios", "reviews",
    "related-shows", "related-literatures", "related-games", "more-by-studio"
)

private fun parseQueryParams(queryString: String): Map<String, String> {
    if (queryString.isBlank()) return emptyMap()
    return queryString.split("&")
        .filter { it.isNotBlank() }
        .associate { pair ->
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
            val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            key to decoded
        }
}

/**
 * Computes a canonical transition key for [route] used by [AnimatedContent] in [KurozoraRouter]:
 * - Strips trailing slashes (keeping `"/"` for root)
 * - Unifies `/charts` and `/charts/{tab}` to `"/charts"` so switching chart sub-tabs doesn't slide the screen
 * - Preserves `?q=` on `/search` so distinct search queries transition cleanly
 */
fun canonicalTransitionKey(route: String): String {
    val cleanPath = route.substringBefore("?").trim().trimEnd('/').ifEmpty { "/" }
    val queryString = route.substringAfter("?", "")
    val segments = cleanPath.trim('/').split('/').filter { it.isNotEmpty() }
    val first = segments.firstOrNull()?.lowercase()
    return when (first) {
        null -> "/"
        "charts" -> "/charts"
        "search" -> {
            val q = parseQueryParams(queryString)["q"].orEmpty().trim()
            if (q.isNotBlank()) "/search?q=$q" else "/search"
        }
        else -> cleanPath
    }
}

@Composable
fun KurozoraRouter(
    appState: KurozoraAppState
) {
    BackHandler(
        enabled = appState.canNavigateBack() ||
            appState.activeMediaLightbox != null ||
            appState.isLyricsOverlayOpen ||
            appState.isSearchOverlayOpen ||
            appState.isMobileNavDrawerOpen
    ) {
        appState.navigateBack()
    }

    val saveableStateHolder = rememberSaveableStateHolder()
    val seenEntryIds = remember { mutableSetOf<String>() }
    val currentEntry = appState.currentEntry
    SideEffect {
        seenEntryIds.add(currentEntry.id)
    }

    val transition = updateTransition(
        targetState = currentEntry,
        label = "kurozora_route_transition",
    )

    val preservedEntryIds = appState.preservedEntryIds
    LaunchedEffect(transition.currentState, transition.targetState, preservedEntryIds) {
        if (transition.currentState == transition.targetState) {
            val staleIds = seenEntryIds.filter { it !in preservedEntryIds }
            staleIds.forEach { staleId ->
                saveableStateHolder.removeState(staleId)
                seenEntryIds.remove(staleId)
            }
        }
    }

    KurozoraAdaptiveShell(appState = appState) {
        transition.AnimatedContent(
            contentKey = { it.id },
            transitionSpec = {
                when (appState.lastNavigationDirection) {
                    NavigationDirection.TAB_SWITCH -> {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    }
                    NavigationDirection.BACK -> {
                        (slideInHorizontally(tween(220)) { width -> -(width * 0.10f).roundToInt() } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { width -> (width * 0.10f).roundToInt() } + fadeOut(tween(180)))
                    }
                    NavigationDirection.FORWARD -> {
                        (slideInHorizontally(tween(220)) { width -> (width * 0.10f).roundToInt() } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { width -> -(width * 0.06f).roundToInt() } + fadeOut(tween(180)))
                    }
                }
            },
        ) { entry ->
            SideEffect {
                seenEntryIds.add(entry.id)
            }
            saveableStateHolder.SaveableStateProvider(key = entry.id) {
                val rememberedRoute = remember(entry.id) { mutableStateOf(entry.route) }
                if (entry.id == appState.currentEntry.id) {
                    rememberedRoute.value = appState.currentEntry.route
                }
                val rawRoute = rememberedRoute.value
                val path = rawRoute.substringBefore("?")
                val queryString = rawRoute.substringAfter("?", "")
                val queryParams = parseQueryParams(queryString)
                val queryParamQ = queryParams["q"].orEmpty()
                val queryParamTitle = queryParams["title"].orEmpty()

                val segments = path.trim('/').split('/').filter { it.isNotEmpty() }

            when {
            // 0. User Contributions, Catalog Editor & Staff Tools (intercept before catalog detail fallbacks)
            segments.size == 1 && segments[0] == "contributions" -> {
                ContributionsHubScreen(appState = appState)
            }
            segments.size == 2 && segments[0] == "profile" && segments[1] == "contributions" -> {
                MyContributionsScreen(appState = appState, routeSessionId = entry.id)
            }
            segments.size == 2 && segments[0] == "contributions" && segments[1] == "review" -> {
                CommunityReviewScreen(appState = appState, routeSessionId = entry.id)
            }
            // An unknown kind falls through to the not-found route instead of opening another kind's form.
            segments.size == 3 && segments[0] == "contributions" && segments[1] == "new" &&
                ContributionEntryKind.fromRawValue(segments[2]) != null -> {
                val entryKind = ContributionEntryKind.fromRawValue(segments[2])!!
                CatalogEditorScreen(appState = appState, target = CatalogEditorTarget.NewEntry(entryKind), routeSessionId = entry.id)
            }
            segments.size == 2 && segments[0] == "staff" && segments[1] == "review" -> {
                StaffReviewQueueScreen(appState = appState, routeSessionId = entry.id)
            }
            segments.size == 2 && segments[0] == "staff" && segments[1] == "suggestions" -> {
                ImporterSuggestionsScreen(appState = appState, routeSessionId = entry.id)
            }
            segments.size == 2 && segments[0] == "staff" && segments[1] == "deleted" -> {
                DeletedEntriesScreen(appState = appState, routeSessionId = entry.id)
            }
            segments.size == 4 && segments[0] == "staff" && segments[1] == "users" && segments[3] == "moderation" -> {
                StaffUserModerationScreen(
                    userId = segments[2],
                    appState = appState,
                    routeSessionId = entry.id,
                )
            }
            segments.size == 2 && segments[0] == "account" && segments[1] == "timeout" -> {
                AccountTimeoutScreen(appState = appState)
            }
            segments.size == 4 && segments[0] == "anime" && segments[2] == "seasons" && segments[3] == "new" -> {
                CatalogEditorScreen(appState = appState, target = CatalogEditorTarget.NewSeason(segments[1]), routeSessionId = entry.id)
            }
            segments.size == 4 && segments[0] == "seasons" && segments[2] == "episodes" && segments[3] == "new" -> {
                CatalogEditorScreen(appState = appState, target = CatalogEditorTarget.NewEpisode(segments[1]), routeSessionId = entry.id)
            }
            segments.size == 4 && segments[0] == "seasons" && segments[2] == "episodes" && segments[3] == "tools" -> {
                EpisodeToolsScreen(appState = appState, seasonId = segments[1], routeSessionId = entry.id)
            }
            segments.size == 4 && segments[0] == "seasons" && segments[2] == "episodes" && segments[3] == "renumber" -> {
                RenumberEpisodesScreen(appState = appState, seasonId = segments[1], routeSessionId = entry.id)
            }
            segments.size == 3 && ContributionEntryKind.fromRawValue(segments[0]) != null &&
                segments[2] in setOf("edit", "history", "locks", "refresh", "merge") -> {
                val entryKind = ContributionEntryKind.fromRawValue(segments[0])!!
                val entryId = segments[1]
                when (segments[2]) {
                    "edit" -> CatalogEditorScreen(appState = appState, target = CatalogEditorTarget.Entry(entryKind, entryId), routeSessionId = entry.id)
                    "history" -> EntryHistoryScreen(appState = appState, kind = entryKind, entryId = entryId, routeSessionId = entry.id)
                    "locks" -> EntryLocksScreen(appState = appState, kind = entryKind, entryId = entryId, routeSessionId = entry.id)
                    "refresh" -> RefreshSourcesScreen(appState = appState, kind = entryKind, entryId = entryId, routeSessionId = entry.id)
                    else -> EntryRemovalScreen(appState = appState, kind = entryKind, entryId = entryId, routeSessionId = entry.id)
                }
            }

            // 1. Explore Landing (`/`)
            segments.isEmpty() -> {
                ExploreScreen(appState = appState)
            }

            // 2. Explore Curated Categories (`/explore/{categoryId}?title=...`)
            segments[0] == "explore" -> {
                val categoryId = segments.getOrNull(1).orEmpty()
                if (categoryId == "recap") {
                    RecapItemScreen(
                        appState = appState,
                        isExploreArchive = true,
                        initialYear = queryParams["year"]?.toIntOrNull(),
                        initialMonth = queryParams["month"]?.toIntOrNull(),
                    )
                } else if (categoryId.isBlank()) {
                    ExploreScreen(appState = appState)
                } else {
                    ItemListScreen(
                        source = ItemListSource.ExploreCategory(categoryId),
                        title = queryParamTitle,
                        appState = appState
                    )
                }
            }

            // 3. Schedule (`/schedule`)
            segments[0] == "schedule" -> {
                ScheduleScreen(appState = appState)
            }

            // 4. Air Season top-level alias (`/air-season`)
            segments[0] == "air-season" -> {
                AirSeasonScreen(
                    mediaType = queryParams["type"] ?: "anime",
                    initialYear = queryParams["year"]?.toIntOrNull(),
                    initialSeason = queryParams["season"],
                    appState = appState
                )
            }

            // 5. Top Charts (`/charts` & `/charts/{type}`)
            segments[0] == "charts" -> {
                ChartsScreen(
                    chartCategory = segments.getOrNull(1),
                    appState = appState
                )
            }

            // 6. Trailers top-level route (`/trailers`) -> Native In-App Anime Trailers
            segments[0] == "trailers" -> {
                TrailersScreen(
                    initialShowId = queryParams["showId"]?.ifBlank { null },
                    initialVideoUrl = queryParams["videoUrl"]?.ifBlank { null },
                    initialTitle = queryParams["title"]?.ifBlank { null },
                    appState = appState
                )
            }

            // 7. Random Discovery (`/random`, `/random/{type}`)
            segments[0] == "random" -> {
                val type = segments.getOrNull(1) ?: "anime"
                RandomRedirectScreen(mediaType = type, appState = appState)
            }

            // 8. Search (`/search?q=...`)
            segments[0] == "search" -> {
                SearchScreen(
                    catalogType = "search",
                    title = if (queryParamQ.isBlank()) stringResource(R.string.catalog_search_title) else stringResource(R.string.catalog_search_results_title, queryParamQ),
                    subtitle = stringResource(R.string.catalog_search_subtitle),
                    initialQuery = queryParamQ,
                    appState = appState
                )
            }

            // 9. Anime Catalog, Sub-indexes & ShowDetailScreen (`/anime/{id}`)
            segments[0] == "anime" -> {
                when (val second = segments.getOrNull(1)) {
                    null -> SearchScreen(catalogType = "anime", title = stringResource(R.string.catalog_anime_title), subtitle = stringResource(R.string.catalog_anime_subtitle), appState = appState)
                    "seasons" -> {
                        val yearSeg = segments.getOrNull(2)
                        val seasonSeg = segments.getOrNull(3)
                        AirSeasonScreen(
                            mediaType = "anime",
                            initialYear = yearSeg?.toIntOrNull(),
                            initialSeason = seasonSeg,
                            appState = appState
                        )
                    }
                    "upcoming" -> ItemListScreen(
                        source = ItemListSource.UpcomingAnime,
                        appState = appState
                    )
                    "continuing" -> ItemListScreen(
                        source = ItemListSource.Catalog("anime"),
                        title = stringResource(R.string.catalog_continuing_anime_title),
                        subtitle = stringResource(R.string.catalog_continuing_anime_subtitle),
                        appState = appState
                    )
                    "trailers" -> TrailersScreen(
                        initialShowId = queryParams["showId"]?.ifBlank { null },
                        initialVideoUrl = queryParams["videoUrl"]?.ifBlank { null },
                        initialTitle = queryParams["title"]?.ifBlank { null },
                        appState = appState
                    )
                    "museum" -> {
                        val year = segments.getOrNull(2)?.toIntOrNull()
                        val source = if (year != null) {
                            ItemListSource.MuseumYear("anime", year)
                        } else {
                            ItemListSource.MuseumOverview("anime")
                        }
                        ItemListScreen(source = source, appState = appState)
                    }
                    else -> {
                        val sub = segments.getOrNull(2)?.lowercase()
                        when {
                            sub != null && sub in PARENTS_GUIDE_SUB_ROUTES -> {
                                ParentsGuideScreen(
                                    kind = KKLibrary.Kind.SHOWS,
                                    entityId = second,
                                    initialTitle = queryParamTitle.ifBlank { null },
                                    initialTvRating = queryParams["rating"]?.ifBlank { null },
                                    appState = appState
                                )
                            }
                            sub != null && sub in SHOW_PAGINATED_SUB_ROUTES -> {
                                ItemListScreen(
                                    source = ItemListSource.ShowSubList(second, sub),
                                    title = queryParamTitle,
                                    appState = appState
                                )
                            }
                            else -> {
                                ShowDetailScreen(
                                    showId = second,
                                    appState = appState
                                )
                            }
                        }
                    }
                }
            }

            // 10. Manga Catalog, Sub-indexes & LiteratureDetailScreen (`/manga/{id}`)
            segments[0] == "manga" -> {
                when (val second = segments.getOrNull(1)) {
                    null -> SearchScreen(catalogType = "manga", title = stringResource(R.string.catalog_manga_title), subtitle = stringResource(R.string.catalog_manga_subtitle), appState = appState)
                    "seasons" -> {
                        val yearSeg = segments.getOrNull(2)
                        val seasonSeg = segments.getOrNull(3)
                        AirSeasonScreen(
                            mediaType = "manga",
                            initialYear = yearSeg?.toIntOrNull(),
                            initialSeason = seasonSeg,
                            appState = appState
                        )
                    }
                    "upcoming" -> ItemListScreen(
                        source = ItemListSource.UpcomingManga,
                        appState = appState
                    )
                    "continuing" -> ItemListScreen(
                        source = ItemListSource.Catalog("manga"),
                        title = stringResource(R.string.catalog_continuing_manga_title),
                        subtitle = stringResource(R.string.catalog_continuing_manga_subtitle),
                        appState = appState
                    )
                    "adapted" -> ItemListScreen(
                        source = ItemListSource.AdaptedManga,
                        appState = appState
                    )
                    "museum" -> {
                        val year = segments.getOrNull(2)?.toIntOrNull()
                        val source = if (year != null) {
                            ItemListSource.MuseumYear("manga", year)
                        } else {
                            ItemListSource.MuseumOverview("manga")
                        }
                        ItemListScreen(source = source, appState = appState)
                    }
                    else -> {
                        val sub = segments.getOrNull(2)?.lowercase()
                        when {
                            sub != null && sub in PARENTS_GUIDE_SUB_ROUTES -> {
                                ParentsGuideScreen(
                                    kind = KKLibrary.Kind.LITERATURES,
                                    entityId = second,
                                    initialTitle = queryParamTitle.ifBlank { null },
                                    initialTvRating = queryParams["rating"]?.ifBlank { null },
                                    appState = appState
                                )
                            }
                            sub != null && sub in LITERATURE_PAGINATED_SUB_ROUTES -> {
                                ItemListScreen(
                                    source = ItemListSource.LiteratureSubList(second, sub),
                                    title = queryParamTitle,
                                    appState = appState
                                )
                            }
                            else -> {
                                LiteratureDetailScreen(
                                    literatureId = second,
                                    appState = appState
                                )
                            }
                        }
                    }
                }
            }

            // 11. Games Catalog, Sub-indexes & GameDetailScreen (`/games/{id}`)
            segments[0] == "games" -> {
                when (val second = segments.getOrNull(1)) {
                    null -> SearchScreen(catalogType = "games", title = stringResource(R.string.catalog_games_title), subtitle = stringResource(R.string.catalog_games_subtitle), appState = appState)
                    "seasons" -> {
                        val yearSeg = segments.getOrNull(2)
                        val seasonSeg = segments.getOrNull(3)
                        AirSeasonScreen(
                            mediaType = "games",
                            initialYear = yearSeg?.toIntOrNull(),
                            initialSeason = seasonSeg,
                            appState = appState
                        )
                    }
                    "upcoming" -> ItemListScreen(
                        source = ItemListSource.UpcomingGames,
                        appState = appState
                    )
                    "adapted" -> ItemListScreen(
                        source = ItemListSource.AdaptedGames,
                        appState = appState
                    )
                    "trailers" -> TrailersScreen(
                        appState = appState
                    )
                    "museum" -> {
                        val year = segments.getOrNull(2)?.toIntOrNull()
                        val source = if (year != null) {
                            ItemListSource.MuseumYear("games", year)
                        } else {
                            ItemListSource.MuseumOverview("games")
                        }
                        ItemListScreen(source = source, appState = appState)
                    }
                    else -> {
                        val sub = segments.getOrNull(2)?.lowercase()
                        when {
                            sub != null && sub in PARENTS_GUIDE_SUB_ROUTES -> {
                                ParentsGuideScreen(
                                    kind = KKLibrary.Kind.GAMES,
                                    entityId = second,
                                    initialTitle = queryParamTitle.ifBlank { null },
                                    initialTvRating = queryParams["rating"]?.ifBlank { null },
                                    appState = appState
                                )
                            }
                            sub != null && sub in GAME_PAGINATED_SUB_ROUTES -> {
                                ItemListScreen(
                                    source = ItemListSource.GameSubList(second, sub),
                                    title = queryParamTitle,
                                    appState = appState
                                )
                            }
                            else -> {
                                GameDetailScreen(
                                    gameId = second,
                                    appState = appState
                                )
                            }
                        }
                    }
                }
            }

            // 12. Museum (`/museum`, `/museum/{type}`, `/museum/{type}/{year}`)
            segments[0] == "museum" -> {
                val type = segments.getOrNull(1)?.lowercase()?.takeIf { it in listOf("anime", "manga", "games") } ?: "anime"
                val year = segments.getOrNull(2)?.toIntOrNull()
                val source = if (year != null) {
                    ItemListSource.MuseumYear(type, year)
                } else {
                    ItemListSource.MuseumOverview(type)
                }
                ItemListScreen(source = source, appState = appState)
            }

            // 13. Seasons & Episodes (`/seasons/archive`, `/seasons/{id}/episodes`, `/episodes/{id}`)
            segments[0] == "seasons" -> {
                val second = segments.getOrNull(1).orEmpty()
                when {
                    second.isBlank() || second == "archive" -> AirSeasonScreen(mediaType = "anime", appState = appState)
                    else -> SeasonDetailScreen(seasonId = second, appState = appState)
                }
            }
            segments[0] == "episodes" -> {
                val episodeId = segments.getOrNull(1).orEmpty()
                val sub = segments.getOrNull(2)?.lowercase()
                when {
                    episodeId.isBlank() -> ExploreScreen(appState = appState)
                    sub == "reviews" -> ItemListScreen(
                        source = ItemListSource.EpisodeReviews(episodeId),
                        title = queryParamTitle,
                        appState = appState
                    )
                    sub == "cast" || sub == "staff" -> ItemListScreen(
                        source = ItemListSource.EpisodeSubList(episodeId, sub),
                        title = queryParamTitle,
                        appState = appState
                    )
                    else -> EpisodeDetailScreen(episodeId = episodeId, appState = appState)
                }
            }

            // 14. Songs (`/songs`, `/songs/{id}`, `/songs/{id}/{anime|games|reviews}`)
            segments[0] == "songs" -> {
                val songId = segments.getOrNull(1)
                val sub = segments.getOrNull(2)?.lowercase()
                when {
                    songId == null -> SearchScreen(catalogType = "songs", title = stringResource(R.string.catalog_songs_title), subtitle = stringResource(R.string.catalog_songs_subtitle), appState = appState)
                    sub == "anime" || sub == "shows" -> ItemListScreen(source = ItemListSource.SongShows(songId), title = queryParamTitle, appState = appState)
                    sub == "games" -> ItemListScreen(source = ItemListSource.SongGames(songId), title = queryParamTitle, appState = appState)
                    sub == "reviews" -> ItemListScreen(source = ItemListSource.SongReviews(songId), title = queryParamTitle, appState = appState)
                    else -> SongDetailScreen(songId = songId, appState = appState)
                }
            }

            // 15. Characters (`/characters`, `/characters/{id}`, `/characters/{id}/{anime|manga|games|people|reviews}`)
            segments[0] == "characters" -> {
                val id = segments.getOrNull(1)
                val sub = segments.getOrNull(2)?.lowercase()
                when {
                    id == null -> SearchScreen(catalogType = "characters", title = stringResource(R.string.catalog_characters_title), subtitle = stringResource(R.string.catalog_characters_subtitle), appState = appState)
                    sub == "anime" || sub == "shows" -> ItemListScreen(source = ItemListSource.CharacterShows(id), title = queryParamTitle, appState = appState)
                    sub == "manga" || sub == "literatures" -> ItemListScreen(source = ItemListSource.CharacterLiteratures(id), title = queryParamTitle, appState = appState)
                    sub == "games" -> ItemListScreen(source = ItemListSource.CharacterGames(id), title = queryParamTitle, appState = appState)
                    sub == "people" -> ItemListScreen(source = ItemListSource.CharacterPeople(id), title = queryParamTitle, appState = appState)
                    sub == "episodes" -> ItemListScreen(source = ItemListSource.CharacterEpisodes(id), title = queryParamTitle, appState = appState)
                    sub == "reviews" -> ItemListScreen(source = ItemListSource.CharacterReviews(id), title = queryParamTitle, appState = appState)
                    else -> CharacterDetailScreen(characterId = id, appState = appState)
                }
            }

            // 16. People (`/people`, `/people/{id}`, `/people/{id}/{characters|anime|manga|games|reviews}`)
            segments[0] == "people" -> {
                val id = segments.getOrNull(1)
                val sub = segments.getOrNull(2)?.lowercase()
                when {
                    id == null -> SearchScreen(catalogType = "people", title = stringResource(R.string.catalog_people_title), subtitle = stringResource(R.string.catalog_people_subtitle), appState = appState)
                    sub == "characters" -> ItemListScreen(source = ItemListSource.PersonCharacters(id), title = queryParamTitle, appState = appState)
                    sub == "episodes" -> ItemListScreen(source = ItemListSource.PersonEpisodes(id), title = queryParamTitle, appState = appState)
                    sub == "anime" || sub == "shows" -> ItemListScreen(source = ItemListSource.PersonShows(id), title = queryParamTitle, appState = appState)
                    sub == "manga" || sub == "literatures" -> ItemListScreen(source = ItemListSource.PersonLiteratures(id), title = queryParamTitle, appState = appState)
                    sub == "games" -> ItemListScreen(source = ItemListSource.PersonGames(id), title = queryParamTitle, appState = appState)
                    sub == "reviews" -> ItemListScreen(source = ItemListSource.PersonReviews(id), title = queryParamTitle, appState = appState)
                    else -> PersonDetailScreen(personId = id, appState = appState)
                }
            }

            // 17. Studios (`/studios`, `/studios/{id}`, `/studios/{id}/{anime|manga|games|predecessors|successors|reviews}`)
            segments[0] == "studios" -> {
                val id = segments.getOrNull(1)
                val sub = segments.getOrNull(2)?.lowercase()
                when {
                    id == null -> SearchScreen(catalogType = "studios", title = stringResource(R.string.catalog_studios_title), subtitle = stringResource(R.string.catalog_studios_subtitle), appState = appState)
                    sub == "anime" || sub == "shows" -> ItemListScreen(source = ItemListSource.StudioShows(id), title = queryParamTitle, appState = appState)
                    sub == "manga" || sub == "literatures" -> ItemListScreen(source = ItemListSource.StudioLiteratures(id), title = queryParamTitle, appState = appState)
                    sub == "games" -> ItemListScreen(source = ItemListSource.StudioGames(id), title = queryParamTitle, appState = appState)
                    sub == "predecessors" -> ItemListScreen(source = ItemListSource.StudioPredecessors(id), title = queryParamTitle, appState = appState)
                    sub == "successors" -> ItemListScreen(source = ItemListSource.StudioSuccessors(id), title = queryParamTitle, appState = appState)
                    sub == "reviews" -> ItemListScreen(source = ItemListSource.StudioReviews(id), title = queryParamTitle, appState = appState)
                    else -> StudioDetailScreen(studioId = id, appState = appState)
                }
            }

            // 18. Genres & Themes (`/genres`, `/genres/{id}`, `/themes`, `/themes/{id}`)
            segments[0] == "genres" -> {
                val id = segments.getOrNull(1)
                if (id == null) {
                    SearchScreen(catalogType = "genres", title = stringResource(R.string.catalog_genres_title), subtitle = stringResource(R.string.catalog_genres_subtitle), appState = appState)
                } else {
                    ExploreScreen(
                        appState = appState,
                        genreId = id,
                        initialFilterTitle = queryParamTitle.ifBlank { null }
                    )
                }
            }
            segments[0] == "themes" -> {
                val id = segments.getOrNull(1)
                if (id == null) {
                    SearchScreen(catalogType = "themes", title = stringResource(R.string.catalog_themes_title), subtitle = stringResource(R.string.catalog_themes_subtitle), appState = appState)
                } else {
                    ExploreScreen(
                        appState = appState,
                        themeId = id,
                        initialFilterTitle = queryParamTitle.ifBlank { null }
                    )
                }
            }

            // 19. Own Profile Aliases (`/me`, `/me/achievements`, `/me/followers`, `/me/following`, `/me/reviews`, `/me/ratings`)
            segments[0] == "me" -> {
                val meUserId = appState.currentUserId.ifBlank { "me" }
                when (segments.getOrNull(1)?.lowercase()) {
                    null -> ProfileScreen(userId = meUserId, appState = appState)
                    "achievements" -> ProfileAchievementsScreen(userId = meUserId, appState = appState)
                    "followers" -> ProfileFollowersScreen(userId = meUserId, appState = appState)
                    "following" -> ProfileFollowingScreen(userId = meUserId, appState = appState)
                    "reviews", "ratings" -> ProfileReviewsScreen(userId = meUserId, appState = appState)
                    "favorites" -> FavoriteScreen(initialKind = KKLibrary.Kind.SHOWS, appState = appState)
                    "reminders" -> ReminderScreen(appState = appState)
                    "anime", "manga", "games" -> {
                        val kind = when (segments[1].lowercase()) {
                            "manga" -> KKLibrary.Kind.LITERATURES
                            "games" -> KKLibrary.Kind.GAMES
                            else -> KKLibrary.Kind.SHOWS
                        }
                        when (segments.getOrNull(2)?.lowercase()) {
                            "favorites" -> FavoriteScreen(initialKind = kind, appState = appState)
                            "reminders" -> ReminderScreen(appState = appState)
                            else -> LibraryScreen(initialKind = kind, appState = appState)
                        }
                    }
                    else -> ProfileScreen(userId = meUserId, appState = appState)
                }
            }

            // 19b. Account Settings, Active Sessions & User Profile Sub-Routes
            segments[0] == "profile" -> {
                val second = segments.getOrNull(1)
                when {
                    second == "settings" && segments.getOrNull(2) == "sessions" -> {
                        ActiveSessionsScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "blocked" -> {
                        BlockedAccountsScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "account" && segments.getOrNull(3) == "personal-info" -> {
                        PersonalInformationScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "account" && segments.getOrNull(3) == "email-verification" -> {
                        EmailVerificationScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "account" && segments.getOrNull(3) == "password" -> {
                        ChangePasswordScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "account" && segments.getOrNull(3) == "two-factor" -> {
                        TwoFactorSettingsScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "account" && segments.getOrNull(3) == "passkeys" -> {
                        PasskeysSettingsScreen(appState = appState)
                    }
                    second == "settings" && segments.getOrNull(2) == "account" && segments.getOrNull(3) == "family" -> {
                        when (val sub = segments.getOrNull(4)) {
                            null -> FamilySettingsScreen(appState = appState)
                            "create" -> CreateChildAccountScreen(appState = appState)
                            else -> ChildAccountSettingsScreen(childId = sub, appState = appState)
                        }
                    }
                    second == "settings" -> {
                        SettingsScreen(
                            appState = appState,
                            initialCategory = SettingsCategory.fromSlug(segments.getOrNull(2)),
                        )
                    }
                    else -> {
                        val userId = second ?: appState.currentUserId.ifBlank { "me" }
                        val third = segments.getOrNull(2)?.lowercase()
                        val fourth = segments.getOrNull(3)?.lowercase()
                        val isOwn = appState.isAuthenticated && (userId == appState.currentUserId || userId == "me")
                        val kindForThird = when (third) {
                            "manga" -> KKLibrary.Kind.LITERATURES
                            "games" -> KKLibrary.Kind.GAMES
                            else -> KKLibrary.Kind.SHOWS
                        }
                        when {
                            third == "achievements" -> {
                                ProfileAchievementsScreen(userId = userId, appState = appState)
                            }
                            third == "followers" -> {
                                ProfileFollowersScreen(userId = userId, appState = appState)
                            }
                            third == "following" -> {
                                ProfileFollowingScreen(userId = userId, appState = appState)
                            }
                            third == "reviews" || third == "ratings" -> {
                                ProfileReviewsScreen(userId = userId, appState = appState)
                            }
                            isOwn && fourth == "favorites" -> {
                                FavoriteScreen(initialKind = kindForThird, appState = appState)
                            }
                            third == "reminders" || fourth == "reminders" -> {
                                ReminderScreen(appState = appState)
                            }
                            isOwn && third in listOf("anime", "manga", "games") && fourth == null -> {
                                LibraryScreen(initialKind = kindForThird, appState = appState)
                            }
                            else -> {
                                val sub = when {
                                    fourth == "favorites" -> "favorites"
                                    else -> third
                                }
                                val favKind = if (fourth == "favorites") kindForThird else null
                                ProfileScreen(
                                    userId = userId,
                                    subTab = sub,
                                    appState = appState,
                                    favoriteKindFilter = favKind
                                )
                            }
                        }
                    }
                }
            }

            // 20. Local / Account Library, Favorites & Reminders
            segments[0] in listOf("library", "animelist", "mangalist", "gamelist") -> {
                val kind = when (segments[0]) {
                    "animelist" -> KKLibrary.Kind.SHOWS
                    "mangalist" -> KKLibrary.Kind.LITERATURES
                    "gamelist" -> KKLibrary.Kind.GAMES
                    else -> null
                }
                LibraryScreen(initialKind = kind, appState = appState)
            }
            segments[0] == "favorites" -> {
                val kind = when (segments.getOrNull(1)?.lowercase()) {
                    "manga" -> KKLibrary.Kind.LITERATURES
                    "games" -> KKLibrary.Kind.GAMES
                    else -> KKLibrary.Kind.SHOWS
                }
                FavoriteScreen(initialKind = kind, appState = appState)
            }
            segments[0] == "reminders" -> {
                ReminderScreen(appState = appState)
            }
            segments[0] == "up-next" -> {
                UpNextScreen(
                    appState = appState,
                    initialTab = UpNextTab.fromRouteKey(segments.getOrNull(1) ?: queryParams["tab"]),
                )
            }

            // 21. Feed, Notifications, Re:CAP, Settings Aliases & Leaderboards
            segments[0] == "feed" -> {
                when (val feedRoute = app.kurozora.core.feed.contracts.FeedRoute.parse(segments, queryParams)) {
                    is app.kurozora.core.feed.contracts.FeedRoute.Thread -> if (FeatureFlags.feedComposerV2) {
                        FeedThreadScreen(appState = appState, messageId = feedRoute.messageId)
                    } else {
                        FeedScreen(appState = appState, initialMessageId = feedRoute.messageId)
                    }
                    is app.kurozora.core.feed.contracts.FeedRoute.Activity -> FeedActivityScreen(
                        appState = appState,
                        messageId = feedRoute.messageId,
                        initialTab = feedRoute.initialTab,
                        initialSort = feedRoute.initialSort,
                    )
                    is app.kurozora.core.feed.contracts.FeedRoute.Bookmarks -> FeedBookmarksScreen(appState = appState)
                    is app.kurozora.core.feed.contracts.FeedRoute.Timeline -> FeedScreen(
                        appState = appState,
                        initialTabKey = feedRoute.initialTabKey,
                    )
                    null -> FeedScreen(appState = appState)
                }
            }
            segments[0] == "notifications" -> NotificationScreen(appState = appState)
            segments[0] == "digest" -> DigestScreen(appState = appState)
            segments[0] == "recap" -> {
                val yearParam = queryParams["year"]?.toIntOrNull() ?: segments.getOrNull(1)?.toIntOrNull()
                val monthParam = queryParams["month"]?.toIntOrNull() ?: segments.getOrNull(2)?.toIntOrNull()
                RecapItemScreen(
                    appState = appState,
                    isExploreArchive = false,
                    initialYear = yearParam,
                    initialMonth = monthParam,
                )
            }
            segments[0] == "leaderboard" || segments[0] == "leaderboards" -> LeaderboardScreen(appState = appState)

            // 21b. Kotodama minigame (`/kotodama`, `/kotodama/{daily|unlimited|leaderboards|me/stats|archive[/date]|versus/seed}`)
            segments[0] == "kotodama" -> {
                val sub = segments.getOrNull(1)?.lowercase()
                val arg = segments.getOrNull(2)
                when {
                    sub == "daily" -> KotodamaGameScreen(puzzle = KotodamaPuzzle.Daily, appState = appState)
                    sub == "unlimited" -> KotodamaGameScreen(puzzle = KotodamaPuzzle.Unlimited, appState = appState)
                    sub == "leaderboards" || sub == "leaderboard" -> KotodamaLeaderboardsScreen(appState = appState)
                    sub == "stats" || (sub == "me" && arg?.lowercase() == "stats") -> KotodamaStatsScreen(appState = appState)
                    sub == "archive" && isValidKotodamaDate(arg) ->
                        KotodamaGameScreen(puzzle = KotodamaPuzzle.Archive(arg!!), appState = appState)
                    sub == "archive" -> KotodamaArchiveScreen(appState = appState)
                    sub == "versus" && !arg.isNullOrBlank() ->
                        KotodamaGameScreen(puzzle = KotodamaPuzzle.Versus(arg), appState = appState)
                    else -> KotodamaHubScreen(appState = appState)
                }
            }
            segments[0] == "settings" -> {
                when {
                    segments.getOrNull(1) == "sessions" -> ActiveSessionsScreen(appState = appState)
                    segments.getOrNull(1) == "blocked" -> BlockedAccountsScreen(appState = appState)
                    segments.getOrNull(1) == "library" && segments.getOrNull(2) == "embeds" -> {
                        when (val embedId = segments.getOrNull(3)) {
                            null -> LibraryEmbedsScreen(appState = appState)
                            else -> LibraryEmbedEditorScreen(embedId = embedId, appState = appState)
                        }
                    }
                    segments.getOrNull(1) == "account" && segments.getOrNull(2) == "personal-info" ->
                        PersonalInformationScreen(appState = appState)
                    segments.getOrNull(1) == "account" && segments.getOrNull(2) == "email-verification" ->
                        EmailVerificationScreen(appState = appState)
                    segments.getOrNull(1) == "account" && segments.getOrNull(2) == "password" ->
                        ChangePasswordScreen(appState = appState)
                    segments.getOrNull(1) == "account" && segments.getOrNull(2) == "two-factor" ->
                        TwoFactorSettingsScreen(appState = appState)
                    segments.getOrNull(1) == "account" && segments.getOrNull(2) == "passkeys" ->
                        PasskeysSettingsScreen(appState = appState)
                    segments.getOrNull(1) == "account" && segments.getOrNull(2) == "family" -> {
                        when (val sub = segments.getOrNull(3)) {
                            null -> FamilySettingsScreen(appState = appState)
                            "create" -> CreateChildAccountScreen(appState = appState)
                            else -> ChildAccountSettingsScreen(childId = sub, appState = appState)
                        }
                    }
                    else -> SettingsScreen(
                        appState = appState,
                        initialCategory = SettingsCategory.fromSlug(segments.getOrNull(1)),
                    )
                }
            }

            // 22. Personalization & Services
            segments[0] == "theme-store" -> ThemeStoreScreen(appState = appState)
            segments[0] == "app-icons" -> AppIconsScreen(appState = appState)
            segments[0] == "stickers" -> StickersScreen(
                appState = appState,
                autoInstallWhatsApp = segments.getOrNull(1).equals("whatsapp", ignoreCase = true),
            )
            segments[0] == "kurozora-plus" -> KurozoraPlusScreen(appState = appState)
            segments[0] == "tip-jar" -> TipJarScreen(appState = appState)

            // 23. Authentication Screens
            segments[0] == "sign-in" -> AuthScreen(mode = "sign-in", appState = appState)
            segments[0] == "sign-up" -> {
                if (segments.getOrNull(1) == "child") {
                    SignUpChildScreen(appState = appState)
                } else {
                    AuthScreen(mode = "sign-up", appState = appState)
                }
            }
            segments[0] == "forgot-password" -> AuthScreen(mode = "forgot-password", appState = appState)

            // 24. Editorial, Knowledge Base, Legal & 404 Error
            segments[0] == "compare" -> WelcomeScreen(pageSlug = "compare", appState = appState)
            segments[0] == "welcome" -> WelcomeScreen(pageSlug = "welcome", appState = appState)
            segments[0] == "team" -> WelcomeScreen(pageSlug = "team", appState = appState)
            segments[0] == "projects" -> WelcomeScreen(pageSlug = "projects", appState = appState)
            segments[0] == "contact" -> WelcomeScreen(pageSlug = "contact", appState = appState)
            segments[0] == "press-kit" -> WelcomeScreen(pageSlug = "press-kit", appState = appState)
            segments[0] == "kb" -> {
                val kbSlug = segments.getOrNull(1) ?: "iap"
                WelcomeScreen(pageSlug = "kb-$kbSlug", appState = appState)
            }
            segments[0] == "legal" -> {
                val legalSlug = segments.getOrNull(1) ?: "privacy-policy"
                WelcomeScreen(pageSlug = legalSlug, appState = appState)
            }
            segments[0] == "privacy-policy" -> WelcomeScreen(pageSlug = "privacy-policy", appState = appState)
            segments[0] == "terms-of-use" -> WelcomeScreen(pageSlug = "terms-of-use", appState = appState)

            else -> {
                WelcomeScreen(pageSlug = "404", appState = appState)
            }
        }
            }
        }
    }
}
