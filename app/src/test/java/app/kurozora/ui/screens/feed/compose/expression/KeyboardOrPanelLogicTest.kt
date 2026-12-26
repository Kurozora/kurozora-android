package app.kurozora.ui.screens.feed.compose.expression

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardOrPanelLogicTest {

    @Test
    fun closingKeyboardAnimationDoesNotReadAsOpen() {
        // When imeTarget has dropped to 0 while ime is still shrinking (> navBar),
        // the keyboard is closing and must not read as open or overwrite persisted height.
        assertFalse(KeyboardOrPanelLogic.isKeyboardUp(imeTargetPx = 0, navigationBarPx = 48))
        assertFalse(
            KeyboardOrPanelLogic.shouldPersistKeyboardHeight(
                imeTargetPx = 0,
                navigationBarPx = 48,
                isSearching = false,
            )
        )
    }

    @Test
    fun steadyOpenKeyboardPersistsOnlyOutsidePanelSearch() {
        assertTrue(KeyboardOrPanelLogic.isKeyboardUp(imeTargetPx = 820, navigationBarPx = 48))
        assertTrue(
            KeyboardOrPanelLogic.shouldPersistKeyboardHeight(
                imeTargetPx = 820,
                navigationBarPx = 48,
                isSearching = false,
            )
        )
        assertFalse(
            KeyboardOrPanelLogic.shouldPersistKeyboardHeight(
                imeTargetPx = 820,
                navigationBarPx = 48,
                isSearching = true,
            )
        )
    }
}
