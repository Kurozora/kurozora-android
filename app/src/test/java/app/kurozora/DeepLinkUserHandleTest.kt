package app.kurozora

import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.DeepLinkEntityKind
import app.kurozora.core.navigation.DeepLinkRequest
import app.kurozora.core.navigation.KurozoraDeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkUserHandleTest {

    @Test
    fun aHandleGoesThroughTheResolverAndDigitsOnlyOpenASearch() {
        val bus = DeepLinkBus()
        bus.emitUserHandle("@kirito")
        val profile = bus.pending.value as DeepLinkRequest.ExternalUrl
        assertEquals("https://kurozora.app/profile/kirito", profile.url)
        // The resolver turns it into /profile/{id}, never a slug route.
        val parsed = KurozoraDeepLinkParser.parse(profile.url)
        assertEquals(DeepLinkEntityKind.PROFILE, parsed?.entityKind)
        assertEquals(true, parsed?.needsSlugResolution)

        bus.emitUserHandle("12345")
        assertEquals("/search?q=12345", (bus.pending.value as DeepLinkRequest.InternalRoute).route)

        val idle = DeepLinkBus()
        idle.emitUserHandle("  ")
        assertNull(idle.pending.value)
    }
}
