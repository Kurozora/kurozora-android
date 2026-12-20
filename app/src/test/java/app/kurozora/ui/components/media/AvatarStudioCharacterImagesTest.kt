package app.kurozora.ui.components.media

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.media.MediaResponse
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarStudioCharacterImagesTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun media(name: String) = Media(url = "https://cdn.kurozora.app/characters/$name.webp")

    private fun character(profile: Media?) = Character(
        id = "42",
        attributes = Character.Attributes(name = "Kurisu Makise", profile = profile),
    )

    @Test
    fun merge_putsProfileFirstAndDropsDuplicates() {
        val profile = media("b")
        val merged = mergeStudioCharacterImages(
            profile = profile,
            gallery = listOf(media("a"), media("b"), media("c"), media("a")),
        )

        assertEquals(
            listOf("b", "a", "c").map { media(it).url },
            merged.map { it.url },
        )
    }

    @Test
    fun merge_skipsImagesThatCannotBeDownloaded() {
        val merged = mergeStudioCharacterImages(
            profile = Media(url = "https://kurozora.app/mock/profile.webp"),
            gallery = listOf(Media(url = ""), Media(url = "file:///local.png"), media("a")),
        )

        assertEquals(listOf(media("a").url), merged.map { it.url })
    }

    @Test
    fun merge_withoutProfileKeepsGalleryOrder() {
        val merged = mergeStudioCharacterImages(profile = null, gallery = listOf(media("c"), media("a")))

        assertEquals(listOf(media("c").url, media("a").url), merged.map { it.url })
    }

    @Test
    fun load_requestsWholeGalleryAndMergesWithProfile() = runBlocking {
        var requestedLimit: String? = null
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("characters/42/gallery") { request, _ ->
                requestedLimit = request.queryParameters["limit"]
                MockRouteResponse(
                    200,
                    json.encodeToString(MediaResponse(listOf(media("a"), media("profile"), media("c")))),
                )
            }
        }

        val result = loadStudioCharacterImagesResult(kit, character(profile = media("profile")))

        assertTrue(result is Result.Success)
        assertEquals(
            listOf("profile", "a", "c").map { media(it).url },
            (result as Result.Success).data.map { it.url },
        )
        assertEquals(STUDIO_CHARACTER_GALLERY_LIMIT.toString(), requestedLimit)
    }

    @Test
    fun load_reportsGalleryErrors() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("characters/42/gallery") { _, _ -> MockRouteResponse(500, "{}") }
        }

        val result = loadStudioCharacterImagesResult(kit, character(profile = media("profile")))

        assertTrue(result is Result.Error)
    }
}
