package dev.pelotasplus.historyline.web

import kotlinx.browser.document
import org.w3c.dom.events.Event
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardTest {
    @Test
    fun theKeyboardGoesAndComesWithTheFocus() {
        val element = document.createElement("canvas")
        val seen = mutableListOf<Boolean>()
        followKeyboard(element) { seen += it }
        for (type in listOf("focus", "blur", "focus")) element.dispatchEvent(Event(type))
        assertEquals(listOf(true, false, true), seen)
    }
}
