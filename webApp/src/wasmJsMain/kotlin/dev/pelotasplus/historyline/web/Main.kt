@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.pelotasplus.historyline.ui.App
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
    document.body!!.appendChild(screen)
    var isShown by mutableStateOf(true)
    ComposeViewport(screen) { if (isShown) App(start) }
    withCanvas(screen) { canvas ->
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

/** Compose creates its canvas a little later, in a shadow root. */
private fun withCanvas(screen: Element, action: (HTMLElement) -> Unit) {
    val elements = screen.querySelectorAll("*")
    val canvas = screen.shadowRoot?.querySelector("canvas") as? HTMLElement ?: (0 until elements.length).firstNotNullOfOrNull {
        (elements.item(it) as? Element)?.shadowRoot?.querySelector("canvas") as? HTMLElement
    }
    if (canvas != null) action(canvas) else window.requestAnimationFrame { withCanvas(screen, action) }
}
