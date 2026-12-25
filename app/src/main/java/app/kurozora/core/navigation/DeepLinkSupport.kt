package app.kurozora.core.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.shared.Result
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicLong

/**
 * Pending deep-link payload forwarded from [app.kurozora.ui.MainActivity] (or notifications/widgets)
 * into [app.kurozora.ui.screens.main.MainScreen].
 */
sealed interface DeepLinkRequest {
    val requestId: Long

    data class ExternalUrl(
        val url: String,
        override val requestId: Long = 0L,
    ) : DeepLinkRequest

    data class InternalRoute(
        val route: String,
        override val requestId: Long = 0L,
    ) : DeepLinkRequest
}

/**
 * Process-scoped Koin singleton bus connecting Activity `Intent` delivery (`onCreate` / `onNewIntent`)
 * with Compose navigation state inside `MainScreen`.
 */
private const val WEB_PROFILE_BASE = "https://kurozora.app/profile/"

class DeepLinkBus {
    private val sequence = AtomicLong(0L)
    private val _pending = MutableStateFlow<DeepLinkRequest?>(null)
    val pending: StateFlow<DeepLinkRequest?> = _pending.asStateFlow()

    fun emitUrl(url: String?) {
        val clean = url?.trim().orEmpty()
        if (clean.isBlank()) return
        _pending.value = DeepLinkRequest.ExternalUrl(
            url = clean,
            requestId = sequence.incrementAndGet(),
        )
    }

    /**
     * Opens the profile of an `@handle` written in a message. The API binds profiles by numeric id,
     * so the handle goes in as its kurozora.app address, which [DeepLinkResolver] turns into the
     * user's id. A handle of digits alone would be read as an id, so it opens a user search instead.
     */
    fun emitUserHandle(handle: String) {
        val clean = handle.trim().removePrefix("@")
        if (clean.isEmpty()) return
        if (KurozoraDeepLinkParser.isDirectIdentifier(clean)) {
            emitSearch(clean)
        } else {
            emitUrl(WEB_PROFILE_BASE + clean)
        }
    }

    /** Opens the app's search for [query], such as a `#hashtag` or a `[[tag]]` tapped in a message. */
    fun emitSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        // The Charset overload only exists from Android 13; the name works on every version.
        emitRoute("/search?q=" + java.net.URLEncoder.encode(clean, "UTF-8"))
    }

    fun emitRoute(route: String?) {
        val clean = route?.trim().orEmpty()
        if (clean.isBlank()) return
        _pending.value = DeepLinkRequest.InternalRoute(
            route = if (clean.startsWith("/")) clean else "/$clean",
            requestId = sequence.incrementAndGet(),
        )
    }

    fun consume(request: DeepLinkRequest? = null) {
        if (request == null || _pending.value?.requestId == request.requestId) {
            _pending.value = null
        }
    }
}

enum class DeepLinkEntityKind(val routePrefix: String) {
    ANIME("anime"),
    MANGA("manga"),
    GAMES("games"),
    SONGS("songs"),
    CHARACTERS("characters"),
    PEOPLE("people"),
    STUDIOS("studios"),
    PROFILE("profile"),
    EXPLORE("explore"),
}

data class ParsedDeepLink(
    val route: String,
    val path: String,
    val query: String? = null,
    val entityKind: DeepLinkEntityKind? = null,
    val rawIdentifier: String? = null,
    val remainingPath: String? = null,
    val needsSlugResolution: Boolean = false,
)

/**
 * Pure JVM-testable deep-link parser (zero Android `Uri` dependency) supporting:
 * - `https://kurozora.app/...`, `http://kurozora.app/...`, `https://www.kurozora.app/...`, `http://www.kurozora.app/...`
 * - `kurozora://...` (properly combining custom-scheme `host + path`)
 *
 * Rejects web-only portal routes (`/kurozora-plus`, `/tip-jar`, `/sign-up/child`, `/legal/...`, `/profile/settings`),
 * preserves query parameters (`?q=`, `?type=`, `?year=`, `?season=`, etc.), and detects whether an entity
 * segment is already a numeric/UUID ID or a web slug requiring resolution.
 */
object KurozoraDeepLinkParser {

    private val UUID_REGEX = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    )

    private val RESERVED_ANIME_SEGMENTS = setOf("seasons", "upcoming", "continuing", "trailers", "museum")
    private val RESERVED_MANGA_SEGMENTS = setOf("seasons", "upcoming", "continuing", "adapted", "museum")
    private val RESERVED_GAMES_SEGMENTS = setOf("seasons", "upcoming", "adapted", "trailers", "museum")

    fun isDirectIdentifier(segment: String): Boolean {
        if (segment.isBlank()) return false
        if (segment.all { it.isDigit() }) return true
        return UUID_REGEX.matches(segment)
    }

    fun isWebOnlyPortalPath(path: String): Boolean {
        val clean = path.trim().lowercase().trimEnd('/').ifEmpty { "/" }
        return clean == "/kurozora-plus" || clean.startsWith("/kurozora-plus/") ||
            clean == "/tip-jar" || clean.startsWith("/tip-jar/") ||
            clean == "/sign-up/child" || clean.startsWith("/sign-up/child/") ||
            clean == "/legal" || clean.startsWith("/legal/") ||
            clean == "/profile/settings" || clean.startsWith("/profile/settings/")
    }

    private val TRUSTED_INTERNAL_EXACT_PATHS = setOf(
        "/",
        "/schedule",
        "/reminders",
        "/charts",
        "/explore",
        "/search",
        "/feed",
        "/notifications",
        "/digest",
        "/leaderboard",
        "/leaderboards",
        "/kotodama",
        "/stickers",
        "/contributions",
        "/profile/contributions",
        "/account/timeout",
    )

    private val TRUSTED_INTERNAL_PREFIXES = listOf(
        "/anime/",
        "/manga/",
        "/games/",
        "/episodes/",
        "/seasons/",
        "/songs/",
        "/characters/",
        "/people/",
        "/studios/",
        "/feed/",
        "/profile/",
        "/explore/",
        "/charts/",
        "/leaderboards/",
        "/kotodama/",
        "/stickers/",
    )

    /**
     * Validates an intent-supplied internal route (`EXTRA_DEEP_LINK_ROUTE`) before forwarding it
     * to [DeepLinkBus]. Rejects control chars, path traversal, scheme prefixes, web-only portals,
     * and sensitive routes (`/settings`, `/profile/settings`, `/sign-up/child`, `/sign-in`, `/me`,
     * `.../edit`) so untrusted external apps cannot hijack privileged in-app destinations.
     */
    fun isTrustedInternalRoute(route: String): Boolean {
        if (route.any { it.code <= 0x1F || it.code == 0x7F }) return false
        val trimmed = route.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("/") || trimmed.startsWith("//")) return false
        if (trimmed.contains("://") || trimmed.contains('\\')) return false

        val parsed = parse("https://kurozora.app$trimmed") ?: return false
        val cleanPath = parsed.path.lowercase().trimEnd('/').ifEmpty { "/" }
        if (cleanPath.split('/').any { it == ".." || it == "." }) return false
        if (isWebOnlyPortalPath(cleanPath)) return false

        if (cleanPath == "/settings" || cleanPath.startsWith("/settings/") ||
            cleanPath == "/sign-in" || cleanPath.startsWith("/sign-in/") ||
            cleanPath == "/sign-up" || cleanPath.startsWith("/sign-up/") ||
            cleanPath == "/reset-password" || cleanPath.startsWith("/reset-password/") ||
            cleanPath == "/me" || cleanPath.startsWith("/me/") ||
            cleanPath == "/profile/me" || cleanPath.startsWith("/profile/me/") ||
            cleanPath.endsWith("/edit")
        ) {
            return false
        }

        return cleanPath in TRUSTED_INTERNAL_EXACT_PATHS ||
            TRUSTED_INTERNAL_PREFIXES.any { cleanPath.startsWith(it) }
    }

    fun parse(rawUrl: String?): ParsedDeepLink? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank()) return null

        // Strip fragment (#...)
        val withoutFragment = trimmed.substringBefore("#")
        val schemeIdx = withoutFragment.indexOf("://")
        if (schemeIdx <= 0) return null

        val scheme = withoutFragment.substring(0, schemeIdx).lowercase()
        val afterScheme = withoutFragment.substring(schemeIdx + 3)

        val rawPathAndQuery = when (scheme) {
            "https", "http" -> {
                val queryStart = afterScheme.indexOf('?')
                val pathStart = afterScheme.indexOf('/')
                val authorityEnd = listOf(queryStart, pathStart)
                    .filter { it >= 0 }
                    .minOrNull()
                    ?: afterScheme.length
                val host = afterScheme.substring(0, authorityEnd)
                    .substringBefore(':')
                    .lowercase()
                if (host != "kurozora.app" && host != "www.kurozora.app") {
                    return null
                }
                val remainder = afterScheme.substring(authorityEnd)
                when {
                    remainder.isEmpty() -> "/"
                    remainder.startsWith("?") -> "/$remainder"
                    else -> remainder
                }
            }
            "kurozora" -> {
                // Handle both kurozora://anime/one-piece, kurozora:///anime/123, and kurozora://kurozora.app/anime/123
                val trimmedLeading = afterScheme.trimStart('/')
                if (trimmedLeading.isEmpty()) {
                    "/"
                } else if (trimmedLeading.startsWith("?")) {
                    "/$trimmedLeading"
                } else {
                    val lower = trimmedLeading.lowercase()
                    val strippedHost = when {
                        lower.startsWith("www.kurozora.app/") -> trimmedLeading.substring("www.kurozora.app".length)
                        lower == "www.kurozora.app" -> "/"
                        lower.startsWith("www.kurozora.app?") -> "/" + trimmedLeading.substring("www.kurozora.app".length)
                        lower.startsWith("kurozora.app/") -> trimmedLeading.substring("kurozora.app".length)
                        lower == "kurozora.app" -> "/"
                        lower.startsWith("kurozora.app?") -> "/" + trimmedLeading.substring("kurozora.app".length)
                        else -> "/$trimmedLeading"
                    }
                    strippedHost
                }
            }
            else -> return null
        }

        val rawPath = rawPathAndQuery.substringBefore('?')
        val query = rawPathAndQuery.substringAfter('?', "").takeIf { it.isNotBlank() }

        // Collapse repeated slashes and trim trailing slash (except root "/")
        val collapsedPath = rawPath.replace(Regex("/+"), "/")
        val cleanPath = collapsedPath.trimEnd('/').ifEmpty { "/" }

        if (isWebOnlyPortalPath(cleanPath)) return null

        val segments = cleanPath.trim('/').split('/').filter { it.isNotEmpty() }
        val fullRoute = if (query != null) "$cleanPath?$query" else cleanPath

        if (segments.isEmpty()) {
            return ParsedDeepLink(
                route = fullRoute,
                path = "/",
                query = query,
            )
        }

        val first = segments[0].lowercase()
        val second = segments.getOrNull(1)
        val remaining = if (segments.size > 2) {
            "/" + segments.drop(2).joinToString("/")
        } else {
            null
        }

        val (entityKind, needsResolution) = when (first) {
            "anime" -> {
                if (second != null && second.lowercase() !in RESERVED_ANIME_SEGMENTS) {
                    DeepLinkEntityKind.ANIME to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "manga" -> {
                if (second != null && second.lowercase() !in RESERVED_MANGA_SEGMENTS) {
                    DeepLinkEntityKind.MANGA to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "games" -> {
                if (second != null && second.lowercase() !in RESERVED_GAMES_SEGMENTS) {
                    DeepLinkEntityKind.GAMES to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "songs" -> {
                if (second != null) {
                    DeepLinkEntityKind.SONGS to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "characters" -> {
                if (second != null) {
                    DeepLinkEntityKind.CHARACTERS to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "people" -> {
                if (second != null) {
                    DeepLinkEntityKind.PEOPLE to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "studios" -> {
                if (second != null) {
                    DeepLinkEntityKind.STUDIOS to !isDirectIdentifier(second)
                } else {
                    null to false
                }
            }
            "profile" -> {
                if (second != null) {
                    val isMeOrId = second.equals("me", ignoreCase = true) || isDirectIdentifier(second)
                    DeepLinkEntityKind.PROFILE to !isMeOrId
                } else {
                    null to false
                }
            }
            "explore" -> {
                if (second != null && !second.equals("recap", ignoreCase = true) && !isDirectIdentifier(second)) {
                    DeepLinkEntityKind.EXPLORE to true
                } else {
                    null to false
                }
            }
            else -> null to false
        }

        return ParsedDeepLink(
            route = fullRoute,
            path = cleanPath,
            query = query,
            entityKind = entityKind,
            rawIdentifier = if (entityKind != null) second else null,
            remainingPath = if (entityKind != null) remaining else null,
            needsSlugResolution = needsResolution,
        )
    }
}

/**
 * Resolves parsed deep links into canonical ID-based in-app routes:
 * - Numeric/UUID entity IDs resolve immediately with **0 network calls**.
 * - `/profile/{username}` searches users, matches exact `slug`/`username`, and returns `/profile/{userId}`
 *   (preventing HTTP 404 on live API v1 `/v1/users/{id}/profile`).
 * - `/anime/{slug}`, `/manga/{slug}`, `/games/{slug}`, `/songs/{slug}`, `/characters/{slug}`,
 *   `/people/{slug}`, `/studios/{slug}` try direct SDK fetch, then search by slug/title, falling back
 *   to `/search?q=...`.
 * - `/explore/{nonNumeric}` (except `recap`) resolves to `"/"`.
 */
class DeepLinkResolver(
    private val kurozoraKit: KurozoraKit,
) {
    suspend fun resolve(request: DeepLinkRequest): String? = when (request) {
        is DeepLinkRequest.InternalRoute -> {
            val clean = request.route.trim()
            if (clean.isBlank()) null else if (clean.startsWith("/")) clean else "/$clean"
        }
        is DeepLinkRequest.ExternalUrl -> {
            val parsed = KurozoraDeepLinkParser.parse(request.url) ?: return null
            resolve(parsed)
        }
    }

    suspend fun resolve(parsed: ParsedDeepLink): String {
        if (!parsed.needsSlugResolution) return parsed.route

        val kind = parsed.entityKind ?: return parsed.route
        val slug = parsed.rawIdentifier.orEmpty().trim()
        if (slug.isBlank()) return parsed.route

        if (kind == DeepLinkEntityKind.EXPLORE) {
            return "/"
        }

        val resolvedId: String? = when (kind) {
            DeepLinkEntityKind.PROFILE -> resolveUserSlug(slug)
            DeepLinkEntityKind.ANIME -> resolveShowSlug(slug)
            DeepLinkEntityKind.MANGA -> resolveLiteratureSlug(slug)
            DeepLinkEntityKind.GAMES -> resolveGameSlug(slug)
            DeepLinkEntityKind.SONGS -> resolveSongSlug(slug)
            DeepLinkEntityKind.CHARACTERS -> resolveCharacterSlug(slug)
            DeepLinkEntityKind.PEOPLE -> resolvePersonSlug(slug)
            DeepLinkEntityKind.STUDIOS -> resolveStudioSlug(slug)
            DeepLinkEntityKind.EXPLORE -> null
        }

        if (!resolvedId.isNullOrBlank()) {
            return buildRoute(
                base = "/${kind.routePrefix}/$resolvedId",
                remainingPath = parsed.remainingPath,
                query = parsed.query,
            )
        }

        val fallbackQuery = if (kind == DeepLinkEntityKind.PROFILE) {
            slug
        } else {
            slug.replace('-', ' ').trim()
        }
        return "/search?q=${encodeQueryParam(fallbackQuery)}"
    }

    private suspend fun resolveUserSlug(username: String): String? {
        val searchIds = mutableListOf<String>()
        val globalRes = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.users),
            query = username,
            limit = 10,
        )
        if (globalRes is Result.Success) {
            globalRes.data.data.users?.data?.forEach { searchIds += it.id }
        }
        if (searchIds.isEmpty()) {
            val directRes = kurozoraKit.auth().searchUsers(username)
            if (directRes is Result.Success) {
                directRes.data.data.forEach { searchIds += it.id }
            }
        }
        val uniqueIds = searchIds.distinct().take(10)
        if (uniqueIds.isEmpty()) return null

        val usersRes = kurozoraKit.user().getUsers(uniqueIds)
        val users = (usersRes as? Result.Success)?.data?.data.orEmpty()
        return users.firstOrNull { user ->
            user.attributes.slug.equals(username, ignoreCase = true) ||
                user.attributes.username.equals(username, ignoreCase = true)
        }?.id
    }

    private suspend fun resolveShowSlug(slug: String): String? {
        val direct = kurozoraKit.show().getShow(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.shows),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.shows?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.show().getShows(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { it.attributes.slug.equals(slug, ignoreCase = true) }?.id
            ?: hydrated.firstOrNull { normalizeForMatch(it.attributes.title) == normalizeForMatch(query) }?.id
    }

    private suspend fun resolveLiteratureSlug(slug: String): String? {
        val direct = kurozoraKit.literature().getLiterature(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.literatures),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.literatures?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.literature().getLiteratures(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { it.attributes.slug.equals(slug, ignoreCase = true) }?.id
            ?: hydrated.firstOrNull { normalizeForMatch(it.attributes.title) == normalizeForMatch(query) }?.id
    }

    private suspend fun resolveGameSlug(slug: String): String? {
        val direct = kurozoraKit.game().getGame(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.games),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.games?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.game().getGames(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { it.attributes.slug.equals(slug, ignoreCase = true) }?.id
            ?: hydrated.firstOrNull { normalizeForMatch(it.attributes.title) == normalizeForMatch(query) }?.id
    }

    private suspend fun resolveSongSlug(slug: String): String? {
        val direct = kurozoraKit.song().getSong(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.songs),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.songs?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.song().getSongs(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { normalizeForMatch(it.attributes.title) == normalizeForMatch(query) }?.id
    }

    private suspend fun resolveCharacterSlug(slug: String): String? {
        val direct = kurozoraKit.character().getCharacter(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.characters),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.characters?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.character().getCharacters(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { it.attributes.slug.equals(slug, ignoreCase = true) }?.id
            ?: hydrated.firstOrNull { normalizeForMatch(it.attributes.name) == normalizeForMatch(query) }?.id
    }

    private suspend fun resolvePersonSlug(slug: String): String? {
        val direct = kurozoraKit.people().getPerson(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.people),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.people?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.people().getPeople(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { it.attributes.slug.equals(slug, ignoreCase = true) }?.id
            ?: hydrated.firstOrNull { normalizeForMatch(it.attributes.fullName) == normalizeForMatch(query) }?.id
    }

    private suspend fun resolveStudioSlug(slug: String): String? {
        val direct = kurozoraKit.studio().getStudio(slug)
        if (direct is Result.Success) {
            direct.data.data.firstOrNull()?.id?.let { return it }
        }
        val query = slug.replace('-', ' ').trim()
        val search = kurozoraKit.search().search(
            scope = KKSearchScope.kurozora,
            types = listOf(KKSearchType.studios),
            query = query,
            limit = 10,
        )
        val ids = (search as? Result.Success)?.data?.data?.studios?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
        if (ids.isEmpty()) return null
        val hydrated = (kurozoraKit.studio().getStudios(ids) as? Result.Success)?.data?.data.orEmpty()
        return hydrated.firstOrNull { it.attributes.slug.equals(slug, ignoreCase = true) }?.id
            ?: hydrated.firstOrNull { normalizeForMatch(it.attributes.name) == normalizeForMatch(query) }?.id
    }

    private fun buildRoute(base: String, remainingPath: String?, query: String?): String {
        val withSub = if (!remainingPath.isNullOrBlank()) "$base$remainingPath" else base
        return if (!query.isNullOrBlank()) "$withSub?$query" else withSub
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun encodeQueryParam(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)
}
