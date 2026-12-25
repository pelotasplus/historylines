@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.pelotasplus.historyline.ui.App
import dev.pelotasplus.historyline.ui.Keyboard
import dev.pelotasplus.historyline.ui.Start
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement

fun main() = show(Start(BrowserSource()))

@OptIn(ExperimentalComposeUiApi::class)
private fun show(start: Start) {
    val screen = document.createElement("div") as HTMLElement
    screen.style.width = "100%"
    screen.style.height = "100%"
    // The right button is the game's.
    screen.addEventListener("contextmenu", { it.preventDefault() })
    document.body!!.appendChild(screen)
    var isShown by mutableStateOf(true)
    var keyboard by mutableStateOf(Keyboard(isHere = false))
    ComposeViewport(screen) { if (isShown) App(start, keyboard) }
    withCanvas(screen) { canvas ->
        // Compose for the web says that its window always has the focus.
        followKeyboard(canvas) { keyboard = if (it) keyboard.gained() else keyboard.lost() }
        canvas.focus()
        // Browsers take the graphics away from tabs in the background, and Compose would stay blank for good.
        canvas.addEventListener("webglcontextlost", {
            isShown = false
            whenVisible {
                screen.remove()
                show(start)
            }
        })
    }
}

internal fun followKeyboard(element: Element, onChange: (Boolean) -> Unit) {
    element.addEventListener("focus", { onChange(true) })
    element.addEventListener("blur", { onChange(false) })
    document.addEventListener("visibilitychange", { onChange(!isHidden() && hasFocus(element)) })
}

private fun whenVisible(action: () -> Unit) {
    if (!isHidden()) return action()
    // Stays registered: Kotlin does not promise that a listener can be removed again.
    var isDone = false
    document.addEventListener("visibilitychange", {
        if (!isDone && !isHidden()) {
            isDone = true
            action()
        }
    })
}

private fun isHidden(): Boolean = js("document.hidden")

private fun hasFocus(element: Element): Boolean = js("document.hasFocus() && element.matches(':focus')")

/** Compose creates its canvas a little later, in a shadow root. */
private fun withCanvas(screen: Element, action: (HTMLElement) -> Unit) {
    val elements = screen.querySelectorAll("*")
    val canvas = screen.shadowRoot?.querySelector("canvas") as? HTMLElement ?: (0 until elements.length).firstNotNullOfOrNull {
        (elements.item(it) as? Element)?.shadowRoot?.querySelector("canvas") as? HTMLElement
    }
    if (canvas != null) action(canvas) else window.requestAnimationFrame { withCanvas(screen, action) }
}
