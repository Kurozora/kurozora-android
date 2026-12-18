package app.kurozora

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.kurozora.core.media.CropAspectPreset
import app.kurozora.core.media.CropMath
import app.kurozora.core.ml.MonogramValidationResult
import app.kurozora.core.ml.ProfanityFilter
import app.kurozora.core.offline.InMemorySnapshotStorage
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.FocalPointAlignment
import app.kurozora.ui.components.focalPointAlignment
import app.kurozora.ui.screens.profile.edit.EditProfileState
import app.kurozora.ui.screens.profile.edit.EditProfileValidator
import app.kurozora.ui.screens.profile.edit.EditProfileViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.update.UserUpdateResponse
import kurozorakit.data.models.user.update.UserUpdateResponseModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class ProfileMediaCropAndEditTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    private fun sampleUser(
        id: String = "42",
        displayName: String = "Kirito",
        handle: String = "kirito_sao",
        bio: String = "Dual wielding swordsman",
        canChangeUsername: Boolean = false,
        isSubscribed: Boolean = false,
        isPro: Boolean = false,
        profileMedia: Media? = Media(
            url = "https://cdn.kurozora.app/users/42/avatar.jpg",
            focalX = 0.35,
            focalY = 0.25,
        ),
        bannerMedia: Media? = Media(
            url = "https://cdn.kurozora.app/users/42/banner.jpg",
            focalX = 0.60,
            focalY = 0.40,
        ),
    ): User = User(
        id = id,
        attributes = User.Attributes(
            slug = handle,
            username = displayName,
            email = "kirito@kurozora.app",
            biography = bio,
            profile = profileMedia,
            banner = bannerMedia,
            canChangeUsername = canChangeUsername,
            isSubscribed = isSubscribed,
            isPro = isPro,
        ),
    )

    // =========================================================================
    // 1. FocalPointAlignment
    // =========================================================================

    @Test
    fun focalPointAlignment_matchesMediaPhpVectorForPortraitFaceCentering() {
        val alignment = FocalPointAlignment(focalX = 0.5f, focalY = 0.25f)
        val portraitSize = IntSize(width = 400, height = 800)
        val squareContainer = IntSize(width = 400, height = 400)

        // Face at y = 0.25 * 800 = 200px lands exactly at container center y = 200px -> offsetY = 0
        val offset = alignment.align(portraitSize, squareContainer, LayoutDirection.Ltr)
        assertEquals(IntOffset(0, 0), offset)

        // Center focalY = 0.5 -> shifts up by 200px
        assertEquals(
            IntOffset(0, -200),
            FocalPointAlignment(0.5f, 0.5f).align(portraitSize, squareContainer, LayoutDirection.Ltr),
        )
        // Lower focalY = 0.75 -> shifts up to bottom edge -400px
        assertEquals(
            IntOffset(0, -400),
            FocalPointAlignment(0.5f, 0.75f).align(portraitSize, squareContainer, LayoutDirection.Ltr),
        )
    }

    @Test
    fun focalPointAlignment_extremeValuesClampStrictlyWithZeroGap() {
        val imageSize = IntSize(width = 900, height = 700)
        val containerSize = IntSize(width = 400, height = 300)
        val minX = containerSize.width - imageSize.width // -500
        val minY = containerSize.height - imageSize.height // -400

        listOf(-0.5f, 0f, 0.01f, 0.5f, 0.99f, 1f, 1.5f).forEach { fx ->
            listOf(-0.5f, 0f, 0.01f, 0.5f, 0.99f, 1f, 1.5f).forEach { fy ->
                val offset = FocalPointAlignment(fx, fy).align(imageSize, containerSize, LayoutDirection.Ltr)
                assertTrue("offset.x=${offset.x} out of [$minX, 0]", offset.x in minX..0)
                assertTrue("offset.y=${offset.y} out of [$minY, 0]", offset.y in minY..0)
            }
        }

        // Exact boundary checks
        assertEquals(
            IntOffset(0, 0),
            FocalPointAlignment(0f, 0f).align(imageSize, containerSize, LayoutDirection.Ltr),
        )
        assertEquals(
            IntOffset(minX, minY),
            FocalPointAlignment(1f, 1f).align(imageSize, containerSize, LayoutDirection.Ltr),
        )
    }

    @Test
    fun focalPointAlignment_isStrictlyRtlInvariantAndHelperHandlesNulls() {
        val landscapeSize = IntSize(width = 800, height = 400)
        val squareContainer = IntSize(width = 400, height = 400)

        for (fx in listOf(0.2f, 0.8f)) {
            val alignment = FocalPointAlignment(focalX = fx, focalY = 0.5f)
            val ltrOffset = alignment.align(landscapeSize, squareContainer, LayoutDirection.Ltr)
            val rtlOffset = alignment.align(landscapeSize, squareContainer, LayoutDirection.Rtl)
            assertEquals("RTL must not mirror focalX=$fx", ltrOffset, rtlOffset)
        }

        // Helper factory behavior
        assertEquals(Alignment.Center, focalPointAlignment(null, null))
        assertEquals(FocalPointAlignment(0.2f, 0.5f), focalPointAlignment(0.2, null))
        assertEquals(
            FocalPointAlignment(0.35f, 0.25f),
            focalPointAlignment(Media(url = "https://cdn.kurozora.app/a.jpg", focalX = 0.35, focalY = 0.25)),
        )
    }

    // =========================================================================
    // 2. CropMath
    // =========================================================================

    @Test
    fun cropMath_computeCropRectRespectsAspectRatioAndCenteringInPortraitAndLandscape() {
        val containers = listOf(1080f to 2000f, 2000f to 1080f)
        for ((w, h) in containers) {
            for (preset in CropAspectPreset.entries) {
                val rect = CropMath.computeCropRect(w, h, preset.aspectRatio)
                assertTrue(rect.width > 0f)
                assertTrue(rect.height > 0f)
                assertEquals(preset.aspectRatio, rect.width / rect.height, 0.001f)
                assertEquals(w / 2f, rect.centerX, 0.01f)
                assertEquals(h / 2f, rect.centerY, 0.01f)
                assertTrue(rect.left >= 0f && rect.right <= w)
                assertTrue(rect.top >= 0f && rect.bottom <= h)
            }
        }
    }

    @Test
    fun cropMath_computeMinZoomGuaranteesNoGapCoverageAcrossAspectRatios() {
        val containers = listOf(1080f to 2000f, 2000f to 1080f)
        val images = listOf(
            600 to 1800,
            1800 to 600,
            1000 to 1000,
            400 to 900,
            1920 to 1080,
        )
        for ((cw, ch) in containers) {
            for (preset in CropAspectPreset.entries) {
                val cropRect = CropMath.computeCropRect(cw, ch, preset.aspectRatio)
                for ((iw, ih) in images) {
                    val (drawW, drawH) = CropMath.computeFitSize(cw, ch, iw, ih)
                    val minZoom = CropMath.computeMinZoom(drawW, drawH, cropRect)
                    assertTrue(
                        "drawW*minZoom (${drawW * minZoom}) < cropRect.width (${cropRect.width})",
                        drawW * minZoom >= cropRect.width - 0.01f,
                    )
                    assertTrue(
                        "drawH*minZoom (${drawH * minZoom}) < cropRect.height (${cropRect.height})",
                        drawH * minZoom >= cropRect.height - 0.01f,
                    )
                }
            }
        }
    }

    @Test
    fun cropMath_applyCentroidTransformScalesAroundOffCenterCentroidAndClampsZeroGaps() {
        val containerW = 1000f
        val containerH = 1600f
        val (drawW, drawH) = CropMath.computeFitSize(containerW, containerH, 2000, 2000)
        val cropRect = CropMath.computeCropRect(containerW, containerH, CropAspectPreset.AVATAR.aspectRatio)
        val minZoom = CropMath.computeMinZoom(drawW, drawH, cropRect)

        // Start zoomed at 2x * minZoom, centered, then zoom 2x again around an off-center centroid
        val startZoom = minZoom * 2f
        val centroidX = containerW / 2f + 120f
        val centroidY = containerH / 2f - 80f
        val transformed = CropMath.applyCentroidTransform(
            oldZoom = startZoom,
            oldPanX = 0f,
            oldPanY = 0f,
            zoomChange = 2f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            centroidX = centroidX,
            centroidY = centroidY,
            containerW = containerW,
            containerH = containerH,
            drawW = drawW,
            drawH = drawH,
            cropRect = cropRect,
        )

        // Expected unclamped pan: (0 - focal) * 2 + focal = -focal
        assertEquals(startZoom * 2f, transformed.zoom, 0.001f)
        assertEquals(-120f, transformed.panX, 0.01f)
        assertEquals(80f, transformed.panY, 0.01f)

        // Now hammer extreme pan deltas and zoom bounds — image must NEVER pull inside cropRect
        val extremes = listOf(
            Triple(0.1f, -50_000f, -50_000f),
            Triple(0.5f, 50_000f, 50_000f),
            Triple(100f, -50_000f, 50_000f),
            Triple(2.5f, 50_000f, -50_000f),
        )
        for ((zoomChange, dx, dy) in extremes) {
            val res = CropMath.applyCentroidTransform(
                oldZoom = minZoom * 1.5f,
                oldPanX = 50f,
                oldPanY = -40f,
                zoomChange = zoomChange,
                panDeltaX = dx,
                panDeltaY = dy,
                centroidX = centroidX,
                centroidY = centroidY,
                containerW = containerW,
                containerH = containerH,
                drawW = drawW,
                drawH = drawH,
                cropRect = cropRect,
            )
            assertTrue(res.zoom >= minZoom - 0.001f)
            assertTrue(res.zoom <= minZoom * CropMath.MAX_ZOOM_MULTIPLIER + 0.001f)

            val scaledW = drawW * res.zoom
            val scaledH = drawH * res.zoom
            val drawLeft = (containerW - scaledW) / 2f + res.panX
            val drawRight = drawLeft + scaledW
            val drawTop = (containerH - scaledH) / 2f + res.panY
            val drawBottom = drawTop + scaledH

            assertTrue("Left gap: $drawLeft > ${cropRect.left}", drawLeft <= cropRect.left + 0.01f)
            assertTrue("Right gap: $drawRight < ${cropRect.right}", drawRight >= cropRect.right - 0.01f)
            assertTrue("Top gap: $drawTop > ${cropRect.top}", drawTop <= cropRect.top + 0.01f)
            assertTrue("Bottom gap: $drawBottom < ${cropRect.bottom}", drawBottom >= cropRect.bottom - 0.01f)
        }
    }

    @Test
    fun cropMath_computeSourceCropPixelRectFuzzStaysStrictlyInsideBitmapBounds() {
        val bitmaps = listOf(
            100 to 100,
            800 to 1600,
            1920 to 1080,
            2048 to 512,
            512 to 2048,
        )
        val containers = listOf(1080f to 2000f, 2000f to 1080f)
        val zoomMultipliers = listOf(1f, 1.25f, 2f, 3.5f, 5f)
        val panTargets = listOf(-10_000f, -300f, 0f, 300f, 10_000f)

        for ((bw, bh) in bitmaps) {
            for ((cw, ch) in containers) {
                val (drawW, drawH) = CropMath.computeFitSize(cw, ch, bw, bh)
                for (preset in CropAspectPreset.entries) {
                    val cropRect = CropMath.computeCropRect(cw, ch, preset.aspectRatio)
                    val minZoom = CropMath.computeMinZoom(drawW, drawH, cropRect)
                    for (mult in zoomMultipliers) {
                        val zoom = minZoom * mult
                        for (rawPx in panTargets) {
                            for (rawPy in panTargets) {
                                val (panX, panY) = CropMath.clampPan(
                                    panX = rawPx,
                                    panY = rawPy,
                                    containerW = cw,
                                    containerH = ch,
                                    drawW = drawW,
                                    drawH = drawH,
                                    zoom = zoom,
                                    cropRect = cropRect,
                                )
                                val px = CropMath.computeSourceCropPixelRect(
                                    bitmapW = bw,
                                    bitmapH = bh,
                                    containerW = cw,
                                    containerH = ch,
                                    drawW = drawW,
                                    drawH = drawH,
                                    zoom = zoom,
                                    panX = panX,
                                    panY = panY,
                                    cropRect = cropRect,
                                )
                                assertTrue("left=${px.left} < 0", px.left >= 0)
                                assertTrue("top=${px.top} < 0", px.top >= 0)
                                assertTrue("width=${px.width} < 1", px.width >= 1)
                                assertTrue("height=${px.height} < 1", px.height >= 1)
                                assertTrue("right=${px.right} > $bw", px.left + px.width <= bw)
                                assertTrue("bottom=${px.bottom} > $bh", px.top + px.height <= bh)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun cropMath_computeSampleSizeAndGifHeaderDetection() {
        assertEquals(2, CropMath.computeSampleSize(4000, 4000))
        assertEquals(1, CropMath.computeSampleSize(2048, 2048))
        assertEquals(4, CropMath.computeSampleSize(8000, 6000))
        assertEquals(1, CropMath.computeSampleSize(0, 1000))

        assertTrue(CropMath.isGifHeader("GIF87a\u0001\u0000".encodeToByteArray()))
        assertTrue(CropMath.isGifHeader("GIF89a\u0001\u0000".encodeToByteArray()))
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        assertFalse(CropMath.isGifHeader(jpegBytes))
        assertFalse(CropMath.isGifHeader("GIF89".encodeToByteArray()))
    }

    // =========================================================================
    // 3. ProfanityFilter & Unicode Graphemes
    // =========================================================================

    @Test
    fun profanityFilter_blocksProfanityLeetSpeakAndHomoglyphsWhileAllowingCleanInitials() {
        val blocked = listOf(
            "FUK",
            "fuk",
            "fúk",
            "fµk", // micro sign homoglyph
            "fμk", // Greek lowercase mu homoglyph
            "ＦＵＫ", // fullwidth NFKC
            "455",
            "@$$",
            "5H7",
            "\$EX",
            "FU",
            "BJ",
            "69",
            "сnt", // Cyrillic 'с'
        )
        for (sample in blocked) {
            assertTrue("Expected '$sample' to be flagged as profane", ProfanityFilter.isProfaneMonogram(sample))
            val result = ProfanityFilter.validateMonogramInput(sample)
            assertTrue("Expected Invalid(isProfane=true) for '$sample'", result is MonogramValidationResult.Invalid && result.isProfane)
        }

        val clean = listOf("KZ", "AB", "SR", "OP", "A1", "JD", "MK", "JP", "Z0")
        for (sample in clean) {
            assertFalse("Expected '$sample' to be clean", ProfanityFilter.isProfaneMonogram(sample))
            val result = ProfanityFilter.validateMonogramInput(sample)
            assertTrue("Expected Valid for '$sample'", result is MonogramValidationResult.Valid)
        }

        val emptyRes = ProfanityFilter.validateMonogramInput("   ")
        assertTrue(emptyRes is MonogramValidationResult.Invalid && emptyRes.isEmpty)

        val tooLongRes = ProfanityFilter.validateMonogramInput("ABCD")
        assertTrue(tooLongRes is MonogramValidationResult.Invalid && tooLongRes.exceedsMaxLength)
    }

    @Test
    fun profanityFilter_unicodeGraphemeCountingAndEmojiValidation() {
        val astral = "🌸"
        val vs16 = "⚔️"
        val flag = "🇯🇵"
        val zwjFamily = "👨‍👩‍👧‍👦"

        assertEquals(1, ProfanityFilter.countGraphemes(astral))
        assertEquals(1, ProfanityFilter.countGraphemes(vs16))
        assertEquals(1, ProfanityFilter.countGraphemes(flag))
        assertEquals(1, ProfanityFilter.countGraphemes(zwjFamily))

        val combined = "$astral$vs16$flag$zwjFamily"
        assertEquals(4, ProfanityFilter.countGraphemes(combined))
        assertEquals(astral, ProfanityFilter.takeGraphemes(combined, 1))
        assertEquals("$astral$vs16", ProfanityFilter.takeGraphemes(combined, 2))
        assertEquals("$astral$vs16$flag", ProfanityFilter.takeGraphemes(combined, 3))
        assertEquals(combined, ProfanityFilter.takeGraphemes(combined, 4))

        // Valid emoji inputs (1..2 graphemes)
        assertTrue(ProfanityFilter.isValidEmojiInput(astral))
        assertTrue(ProfanityFilter.isValidEmojiInput(vs16))
        assertTrue(ProfanityFilter.isValidEmojiInput(flag))
        assertTrue(ProfanityFilter.isValidEmojiInput(zwjFamily))
        assertTrue(ProfanityFilter.isValidEmojiInput("$astral$flag"))

        // Rejected non-emoji / profanity / empty / oversized inputs
        assertFalse(ProfanityFilter.isValidEmojiInput("FU"))
        assertFalse(ProfanityFilter.isValidEmojiInput("69"))
        assertFalse(ProfanityFilter.isValidEmojiInput("abc"))
        assertFalse(ProfanityFilter.isValidEmojiInput(""))
        assertFalse(ProfanityFilter.isValidEmojiInput("   "))
        assertFalse(ProfanityFilter.isValidEmojiInput("$astral$vs16$flag")) // > 2 graphemes
    }

    // =========================================================================
    // 4. EditProfileValidator
    // =========================================================================

    @Test
    fun editProfileValidator_validatesUsernameNicknameAndBiographyRules() {
        // Username: 3..30 [A-Za-z0-9_-]
        assertTrue(EditProfileValidator.isValidUsername("abc"))
        assertTrue(EditProfileValidator.isValidUsername("Kuro_zora-99"))
        assertTrue(EditProfileValidator.isValidUsername("a".repeat(30)))
        assertFalse(EditProfileValidator.isValidUsername("ab"))
        assertFalse(EditProfileValidator.isValidUsername("a".repeat(31)))
        assertFalse(EditProfileValidator.isValidUsername("has space"))
        assertFalse(EditProfileValidator.isValidUsername("bad.dot"))
        assertFalse(EditProfileValidator.isValidUsername("user@domain"))
        assertFalse(EditProfileValidator.isValidUsername(""))

        // Nickname: 1..30, non-blank, not email, not only spaces/hyphens/underscores
        assertTrue(EditProfileValidator.isValidNickname("K"))
        assertTrue(EditProfileValidator.isValidNickname("Kirito"))
        assertTrue(EditProfileValidator.isValidNickname("  Sora_99  "))
        assertTrue(EditProfileValidator.isValidNickname("x".repeat(30)))
        assertFalse(EditProfileValidator.isValidNickname(""))
        assertFalse(EditProfileValidator.isValidNickname("   "))
        assertFalse(EditProfileValidator.isValidNickname("kirito@kurozora.app"))
        assertFalse(EditProfileValidator.isValidNickname("---"))
        assertFalse(EditProfileValidator.isValidNickname("___"))
        assertFalse(EditProfileValidator.isValidNickname(" - _ "))
        assertFalse(EditProfileValidator.isValidNickname("x".repeat(31)))

        // Biography: 0..500
        assertTrue(EditProfileValidator.isValidBiography(""))
        assertTrue(EditProfileValidator.isValidBiography("b".repeat(500)))
        assertFalse(EditProfileValidator.isValidBiography("b".repeat(501)))
    }

    // =========================================================================
    // 5. EditProfileViewModel
    // =========================================================================

    @Test
    fun editProfileViewModel_seedsCleanlyTracksDirtyStateAndClearsPendingMedia() = runBlocking {
        val user = sampleUser()
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { _, _ ->
                MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(user))))
            }
        }
        val vm = EditProfileViewModel(kit)
        vm.loadProfile(fallbackUser = user)

        val seeded = vm.state.value
        assertEquals("Kirito", seeded.nicknameInput)
        assertEquals("kirito_sao", seeded.usernameInput)
        assertEquals("Dual wielding swordsman", seeded.biographyInput)
        assertFalse(seeded.hasUnsavedChanges)
        assertFalse(seeded.canSave)

        // Pending avatar triggers unsaved state, clear reverts cleanly
        vm.setPendingAvatar(byteArrayOf(1, 2, 3), "/tmp/avatar_preview.jpg")
        assertTrue(vm.state.value.hasUnsavedChanges)
        assertTrue(vm.state.value.canSave)
        vm.clearPendingAvatar()
        assertNull(vm.state.value.pendingAvatarBytes)
        assertNull(vm.state.value.pendingAvatarPreviewPath)
        assertFalse(vm.state.value.hasUnsavedChanges)
        assertFalse(vm.state.value.canSave)

        // Pending banner triggers unsaved state, clear reverts cleanly
        vm.setPendingBanner(byteArrayOf(4, 5, 6), "/tmp/banner_preview.jpg")
        assertTrue(vm.state.value.hasUnsavedChanges)
        assertTrue(vm.state.value.canSave)
        vm.clearPendingBanner()
        assertNull(vm.state.value.pendingBannerBytes)
        assertNull(vm.state.value.pendingBannerPreviewPath)
        assertFalse(vm.state.value.hasUnsavedChanges)
        assertFalse(vm.state.value.canSave)
    }

    @Test
    fun editProfileViewModel_diffOnlySubmissionUpdatesMediaClearsOldFocalPointsAndPersists() = runBlocking {
        val initialUser = sampleUser(
            id = "42",
            displayName = "Kirito",
            handle = "kirito_sao",
            bio = "Original bio",
            profileMedia = Media(
                url = "https://cdn.kurozora.app/users/42/old_avatar.jpg",
                focalX = 0.25,
                focalY = 0.30,
            ),
            bannerMedia = Media(
                url = "https://cdn.kurozora.app/users/42/old_banner.jpg",
                focalX = 0.70,
                focalY = 0.80,
            ),
        )
        val postCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    postCalls.incrementAndGet()
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserUpdateResponse(
                                data = UserUpdateResponseModel(
                                    nickname = "Kirito Prime",
                                    bannerImageURL = "https://cdn.kurozora.app/users/42/new_banner.jpg",
                                ),
                                message = "Profile updated.",
                            )
                        ),
                    )
                } else {
                    MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(initialUser))))
                }
            }
        }

        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val snapshotCache = LocalSnapshotCache(InMemorySnapshotStorage())
        val accountManager = AccountManager(settingsManager, snapshotCache)
        accountManager.addAccount(
            AccountUser(
                id = initialUser.id,
                token = "42|live_token",
                username = initialUser.attributes.username,
                userJson = json.encodeToString(initialUser),
            )
        )

        val vm = EditProfileViewModel(kit, accountManager, snapshotCache)
        vm.loadProfile(fallbackUser = initialUser)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.originalUser != null }

        // Change ONLY nickname & banner
        vm.updateNickname("Kirito Prime")
        vm.setPendingBanner(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()), "/cache/new_banner.jpg")

        val preSave = vm.state.value
        assertTrue(preSave.isNicknameChanged)
        assertFalse(preSave.isUsernameChanged)
        assertFalse(preSave.isBiographyChanged)
        assertNull(preSave.pendingAvatarBytes)
        assertNotNull(preSave.pendingBannerBytes)
        assertTrue(preSave.canSave)

        val savedRef = AtomicReference<User?>(null)
        vm.saveProfile(onSaved = { savedRef.set(it) })
        awaitUntil { vm.state.value.savedSuccess && savedRef.get() != null }

        assertEquals(1, postCalls.get())
        val savedUser = savedRef.get()!!
        assertEquals("Kirito Prime", savedUser.attributes.username)
        assertEquals("kirito_sao", savedUser.attributes.slug)
        assertEquals("Original bio", savedUser.attributes.biography)

        // Banner replaced with fresh Media(url=...) clearing stale focalX/focalY
        assertEquals("https://cdn.kurozora.app/users/42/new_banner.jpg", savedUser.attributes.banner?.url)
        assertNull(savedUser.attributes.banner?.focalX)
        assertNull(savedUser.attributes.banner?.focalY)

        // Unchanged avatar keeps original Media & focal coordinates
        assertEquals("https://cdn.kurozora.app/users/42/old_avatar.jpg", savedUser.attributes.profile?.url)
        assertEquals(0.25, savedUser.attributes.profile?.focalX ?: -1.0, 0.0001)
        assertEquals(0.30, savedUser.attributes.profile?.focalY ?: -1.0, 0.0001)

        // Persisted to AccountManager and LocalSnapshotCache
        assertEquals("Kirito Prime", accountManager.currentUser.value?.attributes?.username)
        assertEquals(
            "https://cdn.kurozora.app/users/42/new_banner.jpg",
            accountManager.currentUser.value?.attributes?.banner?.url,
        )
        val cachedProfile = snapshotCache.readSelfProfile(LocalSnapshotCache.scopeForAccount("42"))
        assertNotNull(cachedProfile)
        assertEquals("Kirito Prime", cachedProfile?.data?.user?.attributes?.username)
        assertEquals(
            "https://cdn.kurozora.app/users/42/new_banner.jpg",
            cachedProfile?.data?.user?.attributes?.banner?.url,
        )
    }

    @Test
    fun editProfileViewModel_mockModeUsesLocalPreviewFallbackWhenServerOmitsMediaUrls() = runBlocking {
        val initialUser = sampleUser(id = "77")
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserUpdateResponse(
                                data = UserUpdateResponseModel(), // no URLs returned by mock
                                message = "Updated",
                            )
                        ),
                    )
                } else {
                    MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(initialUser))))
                }
            }
        }

        val vm = EditProfileViewModel(kit)
        vm.loadProfile(fallbackUser = initialUser)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.originalUser != null }

        vm.setPendingAvatar(byteArrayOf(1, 2, 3), "/cache/cropped_media/avatar_123.jpg")
        vm.setPendingBanner(byteArrayOf(4, 5, 6), "/cache/cropped_media/banner_123.jpg")

        val savedRef = AtomicReference<User?>(null)
        vm.saveProfile(onSaved = { savedRef.set(it) })
        awaitUntil { vm.state.value.savedSuccess && savedRef.get() != null }

        val updated = savedRef.get()!!
        assertEquals("file:///cache/cropped_media/avatar_123.jpg", updated.attributes.profile?.url)
        assertNull(updated.attributes.profile?.focalX)
        assertNull(updated.attributes.profile?.focalY)
        assertEquals("file:///cache/cropped_media/banner_123.jpg", updated.attributes.banner?.url)
        assertNull(updated.attributes.banner?.focalX)
        assertNull(updated.attributes.banner?.focalY)
    }

    @Test
    fun editProfileViewModel_enforcesUsernameGatingAndLocksAfterNonSubscriberSave() = runBlocking {
        // 1. Locked when !canChangeUsername && !isSubscribed
        val lockedUser = sampleUser(canChangeUsername = false, isSubscribed = false)
        val lockedKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { _, _ ->
                MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(lockedUser))))
            }
        }
        val lockedVm = EditProfileViewModel(lockedKit)
        lockedVm.loadProfile(fallbackUser = lockedUser)
        awaitUntil { !lockedVm.state.value.isLoading && lockedVm.state.value.originalUser != null }
        assertFalse(lockedVm.state.value.canEditUsername)
        lockedVm.updateUsername("new_handle")
        assertFalse(lockedVm.state.value.isUsernameChanged)
        assertFalse(lockedVm.state.value.hasUnsavedChanges)

        // 2. Unlocked when canChangeUsername == true; becomes locked after saving for non-subscriber
        val oneTimeUser = sampleUser(canChangeUsername = true, isSubscribed = false)
        val unlockedKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserUpdateResponse(
                                data = UserUpdateResponseModel(username = "black_swordsman"),
                                message = "Username updated.",
                            )
                        ),
                    )
                } else {
                    MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(oneTimeUser))))
                }
            }
        }
        val unlockedVm = EditProfileViewModel(unlockedKit)
        unlockedVm.loadProfile(fallbackUser = oneTimeUser)
        awaitUntil { !unlockedVm.state.value.isLoading && unlockedVm.state.value.originalUser != null }
        assertTrue(unlockedVm.state.value.canEditUsername)

        unlockedVm.updateUsername("black_swordsman")
        assertTrue(unlockedVm.state.value.isUsernameChanged)
        assertTrue(unlockedVm.state.value.canSave)

        val savedRef = AtomicReference<User?>(null)
        unlockedVm.saveProfile(onSaved = { savedRef.set(it) })
        awaitUntil { unlockedVm.state.value.savedSuccess && savedRef.get() != null }

        assertEquals("black_swordsman", savedRef.get()!!.attributes.slug)
        assertEquals(false, savedRef.get()!!.attributes.canChangeUsername)
        assertFalse(unlockedVm.state.value.canChangeUsername)
        assertFalse(unlockedVm.state.value.canEditUsername)
    }

    @Test
    fun editProfileViewModel_http422ErrorSurfacesCleanlyAndPreservesUnsavedEdits() = runBlocking {
        val initialUser = sampleUser(canChangeUsername = true)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    MockRouteResponse(
                        422,
                        """{"meta":{"version":"1.15.0"},"errors":[{"id":422,"status":422,"title":"Validation Error","detail":"Username has already been taken."}]}""",
                    )
                } else {
                    MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(initialUser))))
                }
            }
        }

        val vm = EditProfileViewModel(kit)
        vm.loadProfile(fallbackUser = initialUser)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.originalUser != null }

        val avatarBytes = byteArrayOf(10, 20, 30)
        vm.updateNickname("Kirito Draft")
        vm.updateUsername("taken_handle")
        vm.updateBiography("Draft bio text")
        vm.setPendingAvatar(avatarBytes, "/cache/draft_avatar.jpg")

        val savedCallbackCalled = AtomicInteger(0)
        vm.saveProfile(onSaved = { savedCallbackCalled.incrementAndGet() })
        awaitUntil { !vm.state.value.isSaving && vm.state.value.errorMessage != null }

        assertEquals(0, savedCallbackCalled.get())
        assertFalse(vm.state.value.savedSuccess)
        assertTrue(vm.state.value.errorMessage.orEmpty().contains("Username has already been taken"))

        // Unsaved user edits remain intact so the user can correct and retry
        assertEquals("Kirito Draft", vm.state.value.nicknameInput)
        assertEquals("taken_handle", vm.state.value.usernameInput)
        assertEquals("Draft bio text", vm.state.value.biographyInput)
        assertTrue(vm.state.value.pendingAvatarBytes.contentEquals(avatarBytes))
        assertEquals("/cache/draft_avatar.jpg", vm.state.value.pendingAvatarPreviewPath)
        assertTrue(vm.state.value.hasUnsavedChanges)
        assertTrue(vm.state.value.canSave)
    }

    // =========================================================================
    // 6. KurozoraAppState Profile Sync & Auth Gate
    // =========================================================================

    @Test
    fun kurozoraAppState_syncUpdatedUserProfileUpdatesReactiveFieldsAndAccountManager() {
        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val accountManager = AccountManager(settingsManager)
        val initialUser = sampleUser(id = "42", displayName = "Kirito", handle = "kirito_sao", bio = "Old bio")
        val state = KurozoraAppState(initialAuthenticated = false, accountManager = accountManager)
        state.applyAuthenticatedUser(initialUser, "42|token")

        val updatedUser = sampleUser(
            id = "42",
            displayName = "Asuna Yuuki",
            handle = "lightning_flash",
            bio = "Sub-leader of the Knights of the Blood Oath",
            profileMedia = Media(url = "https://cdn.kurozora.app/users/42/asuna.jpg"),
        )
        state.syncUpdatedUserProfile(updatedUser)

        assertEquals(updatedUser, state.currentUser)
        assertEquals("Asuna Yuuki", state.currentUserDisplayName)
        assertEquals("lightning_flash", state.currentUserHandle)
        assertEquals("Sub-leader of the Knights of the Blood Oath", state.currentUserBio)
        assertEquals("Asuna Yuuki", accountManager.currentUser.value?.attributes?.username)
        assertEquals("lightning_flash", accountManager.currentUser.value?.attributes?.slug)
    }

    @Test
    fun kurozoraAppState_guestNavigationToEditProfileRoutesRedirectsToSignIn() {
        val state = KurozoraAppState(initialAuthenticated = false)
        listOf("/profile/edit", "/me/edit", "/settings/edit-profile").forEach { route ->
            state.navigate(route)
            assertEquals("Expected guest navigation to $route to redirect to /sign-in", "/sign-in", state.currentRoute)
            assertNotNull("Expected auth gate alert for $route", state.activeAlert)
            state.activeAlert = null
            state.navigate("/")
        }

        // Verify authenticated users reach /profile/edit directly
        val authedState = KurozoraAppState(initialAuthenticated = false)
        authedState.applyAuthenticatedUser(sampleUser(), "42|token")
        authedState.navigate("/profile/edit")
        assertEquals("/profile/edit", authedState.currentRoute)
        assertNull(authedState.activeAlert)
    }

    // =========================================================================
    // 7. Native Avatar & Banner Removal (EditProfileState, EditProfileViewModel, SettingsViewModel)
    // =========================================================================

    @Test
    fun editProfileState_hasCustomAvatarFiltersNullBlankAndUiAvatarsFallback() {
        assertFalse(EditProfileState(remoteProfileImageUrl = null).hasCustomAvatar)
        assertFalse(EditProfileState(remoteProfileImageUrl = "").hasCustomAvatar)
        assertFalse(EditProfileState(remoteProfileImageUrl = "   ").hasCustomAvatar)
        assertFalse(EditProfileState(remoteProfileImageUrl = "https://ui-avatars.com/api/?name=K").hasCustomAvatar)
        assertFalse(
            EditProfileState(remoteProfileImageUrl = "https://UI-AVATARS.COM/api/?name=Kirito&background=random")
                .hasCustomAvatar
        )
        assertTrue(
            EditProfileState(remoteProfileImageUrl = "https://cdn.kurozora.app/users/42/avatar.jpg")
                .hasCustomAvatar
        )

        assertFalse(EditProfileState(remoteBannerImageUrl = null).hasCustomBanner)
        assertFalse(EditProfileState(remoteBannerImageUrl = "   ").hasCustomBanner)
        assertTrue(
            EditProfileState(remoteBannerImageUrl = "https://cdn.kurozora.app/users/42/banner.jpg")
                .hasCustomBanner
        )
    }

    @Test
    fun editProfileViewModel_markRemoveAvatarAndBannerTracksDirtyStateRevertsAndClearsMediaOnSave() = runBlocking {
        val initialUser = sampleUser(id = "42")
        val capturedProfileParam = AtomicReference<String?>(null)
        val capturedBannerParam = AtomicReference<String?>(null)
        val postCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    postCalls.incrementAndGet()
                    capturedProfileParam.set(req.formParam("profileImage"))
                    capturedBannerParam.set(req.formParam("bannerImage"))
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserUpdateResponse(
                                data = UserUpdateResponseModel(
                                    // Simulate Kurozora API returning ui-avatars fallback URL on avatar removal
                                    profileImageURL = "https://ui-avatars.com/api/?name=Kirito",
                                    bannerImageURL = null,
                                ),
                                message = "Profile media removed.",
                            )
                        ),
                    )
                } else {
                    MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(initialUser))))
                }
            }
        }

        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val snapshotCache = LocalSnapshotCache(InMemorySnapshotStorage())
        val accountManager = AccountManager(settingsManager, snapshotCache)
        accountManager.addAccount(
            AccountUser(
                id = initialUser.id,
                token = "42|live_token",
                username = initialUser.attributes.username,
                userJson = json.encodeToString(initialUser),
            )
        )

        val vm = EditProfileViewModel(kit, accountManager, snapshotCache)
        vm.loadProfile(fallbackUser = initialUser)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.originalUser != null }

        assertTrue(vm.state.value.hasCustomAvatar)
        assertTrue(vm.state.value.hasCustomBanner)
        assertFalse(vm.state.value.hasUnsavedChanges)

        // Marking avatar for removal toggles dirty state and clears any pending upload
        vm.setPendingAvatar(byteArrayOf(1, 2, 3), "/tmp/new_avatar.jpg")
        vm.markRemoveAvatar()
        assertTrue(vm.state.value.pendingRemoveAvatar)
        assertTrue(vm.state.value.hasPendingAvatarChange)
        assertNull(vm.state.value.pendingAvatarBytes)
        assertNull(vm.state.value.pendingAvatarPreviewPath)
        assertTrue(vm.state.value.hasUnsavedChanges)
        assertTrue(vm.state.value.canSave)

        // Reverting avatar removal restores clean state
        vm.clearPendingAvatar()
        assertFalse(vm.state.value.pendingRemoveAvatar)
        assertFalse(vm.state.value.hasPendingAvatarChange)
        assertFalse(vm.state.value.hasUnsavedChanges)
        assertFalse(vm.state.value.canSave)

        // Marking banner for removal toggles dirty state and reverts cleanly
        vm.setPendingBanner(byteArrayOf(4, 5, 6), "/tmp/new_banner.jpg")
        vm.markRemoveBanner()
        assertTrue(vm.state.value.pendingRemoveBanner)
        assertTrue(vm.state.value.hasPendingBannerChange)
        assertNull(vm.state.value.pendingBannerBytes)
        assertNull(vm.state.value.pendingBannerPreviewPath)
        assertTrue(vm.state.value.hasUnsavedChanges)
        assertTrue(vm.state.value.canSave)

        vm.clearPendingBanner()
        assertFalse(vm.state.value.pendingRemoveBanner)
        assertFalse(vm.state.value.hasPendingBannerChange)
        assertFalse(vm.state.value.hasUnsavedChanges)

        // Picking a new image after markRemove clears the remove flag
        vm.markRemoveAvatar()
        vm.setPendingAvatar(byteArrayOf(7, 8, 9), "/tmp/replacement.jpg")
        assertFalse(vm.state.value.pendingRemoveAvatar)
        vm.clearPendingAvatar()

        // Mark both avatar and banner for removal and save
        vm.markRemoveAvatar()
        vm.markRemoveBanner()
        assertTrue(vm.state.value.canSave)

        val savedRef = AtomicReference<User?>(null)
        vm.saveProfile(onSaved = { savedRef.set(it) })
        awaitUntil { vm.state.value.savedSuccess && savedRef.get() != null }

        assertEquals(1, postCalls.get())
        assertEquals("null", capturedProfileParam.get())
        assertEquals("null", capturedBannerParam.get())

        val savedUser = savedRef.get()!!
        assertNull("Avatar must be cleared to null even if server returns ui-avatars.com", savedUser.attributes.profile)
        assertNull("Banner must be cleared to null", savedUser.attributes.banner)

        assertFalse(vm.state.value.pendingRemoveAvatar)
        assertFalse(vm.state.value.pendingRemoveBanner)
        assertNull(vm.state.value.remoteProfileImageUrl)
        assertNull(vm.state.value.remoteBannerImageUrl)
        assertFalse(vm.state.value.hasCustomAvatar)
        assertFalse(vm.state.value.hasCustomBanner)

        // Persisted to AccountManager & LocalSnapshotCache
        assertNull(accountManager.currentUser.value?.attributes?.profile)
        assertNull(accountManager.currentUser.value?.attributes?.banner)
        val cachedProfile = snapshotCache.readSelfProfile(LocalSnapshotCache.scopeForAccount("42"))
        assertNotNull(cachedProfile)
        assertNull(cachedProfile?.data?.user?.attributes?.profile)
        assertNull(cachedProfile?.data?.user?.attributes?.banner)
    }

    @Test
    fun settingsViewModel_removeProfileImageClearsAvatarAndBannerViaSdkAndPersists() = runBlocking {
        val initialUser = sampleUser(id = "42")
        val recordedRequests = mutableListOf<Pair<String?, String?>>()

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    recordedRequests += req.formParam("profileImage") to req.formParam("bannerImage")
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserUpdateResponse(
                                data = UserUpdateResponseModel(
                                    profileImageURL = "https://ui-avatars.com/api/?name=Kirito",
                                    bannerImageURL = null,
                                ),
                                message = "Removed.",
                            )
                        ),
                    )
                } else {
                    MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(initialUser))))
                }
            }
        }

        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val snapshotCache = LocalSnapshotCache(InMemorySnapshotStorage())
        val accountManager = AccountManager(settingsManager, snapshotCache)
        accountManager.addAccount(
            AccountUser(
                id = initialUser.id,
                token = "42|live_token",
                username = initialUser.attributes.username,
                userJson = json.encodeToString(initialUser),
            )
        )

        val vm = SettingsViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            settingsManager = settingsManager,
            localSnapshotCache = snapshotCache,
        )
        vm.syncFromProfile(
            displayName = initialUser.attributes.username,
            email = initialUser.attributes.email.orEmpty(),
            bio = initialUser.attributes.biography.orEmpty(),
            username = initialUser.attributes.slug,
            profileUrl = initialUser.attributes.profile?.url,
            bannerUrl = initialUser.attributes.banner?.url,
            hasUserObject = true,
        )
        assertEquals("https://cdn.kurozora.app/users/42/avatar.jpg", vm.state.value.profileImageUrl)
        assertEquals("https://cdn.kurozora.app/users/42/banner.jpg", vm.state.value.bannerImageUrl)

        // 1. Remove avatar
        val avatarSyncedRef = AtomicReference<User?>(null)
        vm.removeProfileImage(isBanner = false, onSyncedUser = { avatarSyncedRef.set(it) })
        awaitUntil { !vm.state.value.isSavingMedia && avatarSyncedRef.get() != null }

        assertEquals(1, recordedRequests.size)
        assertEquals("null", recordedRequests[0].first)
        assertNull(recordedRequests[0].second)
        assertNull(vm.state.value.profileImageUrl)
        assertEquals("https://cdn.kurozora.app/users/42/banner.jpg", vm.state.value.bannerImageUrl)
        assertNull(avatarSyncedRef.get()?.attributes?.profile)
        assertNotNull(avatarSyncedRef.get()?.attributes?.banner)
        assertNull(accountManager.currentUser.value?.attributes?.profile)
        assertNull(
            snapshotCache.readSelfProfile(LocalSnapshotCache.scopeForAccount("42"))?.data?.user?.attributes?.profile
        )

        // 2. Remove banner
        val bannerSyncedRef = AtomicReference<User?>(null)
        vm.removeProfileImage(isBanner = true, onSyncedUser = { bannerSyncedRef.set(it) })
        awaitUntil { !vm.state.value.isSavingMedia && bannerSyncedRef.get() != null }

        assertEquals(2, recordedRequests.size)
        assertNull(recordedRequests[1].first)
        assertEquals("null", recordedRequests[1].second)
        assertNull(vm.state.value.bannerImageUrl)
        assertNull(bannerSyncedRef.get()?.attributes?.banner)
        assertNull(accountManager.currentUser.value?.attributes?.banner)
        assertNull(
            snapshotCache.readSelfProfile(LocalSnapshotCache.scopeForAccount("42"))?.data?.user?.attributes?.banner
        )
    }
}
