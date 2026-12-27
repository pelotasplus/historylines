package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.MenuItem
import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.MenuPainter.Ground

/** [moveLimit]: 4, 8, 16 or none. [mouseSide]: whose controls the mouse feeds. */
class BattleSettings(
    val level: Int,
    val isWinter: Boolean,
    val isComputer: List<Boolean>,
    val moveLimit: Int?,
    val showsOwnDepotsOnly: Boolean,
    val palette: Int,
    val hasBattleScenes: Boolean,
    val mouseSide: Int,
    val mouseSpeed: Int,
)

internal sealed interface Chosen {
    class Battle(val settings: BattleSettings, val best: Int) : Chosen
    class Saved(val loaded: Loaded) : Chosen
    data object ToDos : Chosen
}

internal const val CHOSEN = 0
internal const val BACK = 1
internal const val MOVED = 2

/**
 * The main menu. It lives as long as the program: the choices are kept from menu to menu.
 */
internal class Menu(
    private val painter: MenuPainter,
    private val storage: Storage,
    /** Null for a damaged file. */
    private val load: (SavedGame, BattleSettings) -> Loaded? = { _, _ -> null },
) {
    private enum class Act { FIRE, BACK, MOVE }

    /** True once for each press. */
    private class Press {
        private var wasDown = false
        fun isNew(isDown: Boolean): Boolean = (isDown && !wasDown).also { wasDown = isDown }
    }

    private class PlayerPresses {
        val fire = Press()
        val back = Press()
        val forth = Press()
    }

    private val data get() = painter.data

    /** In whose language the page is drawn. */
    private var drawn = data
    private val choices = data.firstChoices.toMutableList()
    var level = 0

    /** Of the page. */
    private var number = MAIN
    private var line = 0

    /** What fire acts on: the chosen item, but the page's last one while the pointer is over nothing. */
    private var target = 0
    private var hasHelp = true
    private var presses = List(2) { PlayerPresses() }
    private var leftPress = Press()
    private var rightPress = Press()

    private val code: String get() = painter.levels[level].code
    private val lines: List<Int> get() = data.pages[number].items

    /** Ends dark, without music, on a black page. First asks for a name, if the [record] is one. */
    suspend fun Scene.choose(record: Record? = null): Chosen {
        presses = List(2) { PlayerPresses() }
        leftPress = Press()
        rightPress = Press()
        hasHelp = true
        waitForInput(isNew = false)
        flip()
        palette = painter.palette
        if (record != null) enterTheBest(painter, storage, record)
        enter(level)
        open(MAIN)
        fadeIn()
        play(Sound.Music(MUSIC, fade = 4))
        retraces(6)
        forgetPresses()
        var chosen: Chosen? = null
        while (chosen == null) {
            ticks = 0
            if (drawn !== data) drawAgain()
            when (act()) {
                Act.FIRE -> chosen = fire()
                Act.BACK -> {
                    open(if (number == MAIN) EXIT else MAIN)
                    play(Sound.Effect(BACK))
                }
                Act.MOVE -> {
                    painter.help(page, number, line)
                    hasHelp = true
                    show(painter.middle(number, line))
                    play(Sound.Effect(MOVED))
                }
                null -> Unit
            }
            untilTicks(TURN)
        }
        if (chosen !is Chosen.Saved) fadeOut()
        stopMusic()
        isPointerShown = false
        page.pixels.fill(0)
        flip()
        return chosen
    }

    private fun Scene.forgetPresses() {
        controls.clear()
        for (player in controls.players) {
            player.up = false
            player.down = false
        }
    }

    /** What the player wants in this turn; of several the last counts. */
    private suspend fun Scene.act(): Act? {
        var act: Act? = null
        if (controls.key?.scan == ESCAPE) act = Act.BACK
        controls.key = null
        var step = 0
        if (act == null) {
            for ((player, presses) in controls.players.zip(presses)) {
                if (presses.fire.isNew(player.fire)) act = Act.FIRE
                if (presses.back.isNew(player.up)) { act = Act.MOVE; step = -1 }
                if (presses.forth.isNew(player.down)) { act = Act.MOVE; step = 1 }
                player.fire = false
                player.up = false
                player.down = false
            }
        }
        if (rightPress.isNew(controls.rightButton)) act = Act.BACK
        if (leftPress.isNew(controls.leftButton)) {
            val hit = painter.lineAt(number, controls.x, controls.y)
            target = lines[hit ?: lines.lastIndex]
            if (hit != null) act = Act.FIRE
        }
        controls.leftButton = false
        controls.rightButton = false
        when (act) {
            Act.MOVE -> choose((line + step).mod(lines.size))
            null -> look()
            else -> Unit
        }
        return act
    }

    private fun choose(line: Int) {
        this.line = line
        target = lines[line]
    }

    /** The item under the pointer is the chosen one; under nothing the help is empty. */
    private suspend fun Scene.look() {
        val hit = painter.lineAt(number, controls.x, controls.y)
        target = lines[hit ?: lines.lastIndex]
        if (hit == null && hasHelp || hit != null && (hit != line || !hasHelp)) {
            if (hit != null) line = hit
            painter.help(page, number, hit)
            show()
            hasHelp = hit != null
        }
    }

    private suspend fun Scene.show(pointer: Point? = null) {
        isPointerShown = false
        flip()
        if (pointer != null) controls.put(pointer.x, pointer.y)
        isPointerShown = true
    }

    private suspend fun Scene.open(page: Int) {
        number = page
        choose(0)
        openAgain()
    }

    private suspend fun Scene.openAgain() {
        draw()
        show(painter.middle(number, line))
    }

    private fun Scene.draw() {
        drawn = data
        painter.page(page, number, line, choices, code)
    }

    /** A pointer over nothing goes back to the chosen item: the mouse was elsewhere to change the language. */
    private suspend fun Scene.drawAgain() {
        draw()
        if (painter.lineAt(number, controls.x, controls.y) != null) return show()
        choose(line)
        hasHelp = true
        show(painter.middle(number, line))
    }

    private suspend fun Scene.fire(): Chosen? {
        val item = data.items[target]
        when (item.kind) {
            MenuItem.Kind.CODE -> askForCode()
            MenuItem.Kind.CHOICE -> {
                val changed = lines[line]
                choices[changed] = (choices[changed] + 1) % data.items[changed].choices.size
                painter.item(page, number, line, choices, code)
                show(painter.middle(number, line))
                play(Sound.Effect(CHOSEN))
            }
            MenuItem.Kind.PAGE -> {
                open(item.target)
                play(Sound.Effect(CHOSEN))
            }
            MenuItem.Kind.ACTION -> return when (item.target) {
                LIST -> showTheBest()
                TO_DOS -> Chosen.ToDos
                LOAD -> askForNumber()
                else -> if (level == 0) askForCountry() else battle(level)
            }
        }
        return null
    }

    private suspend fun Scene.askForCode() {
        isPointerShown = false
        val typed = enterCode(painter, painter.textAt(number, lines.indexOf(target)), code)
        val found = painter.levels.indexOfFirst { it.code == typed }
        enter(if (found >= 0) found else level)
        openAgain()
    }

    /** Chooses who plays, too: two players, or the computer against the side of the campaign. */
    private fun enter(level: Int) {
        this.level = level
        val isForTwo = painter.levels[level].players == 2
        choices[PLAYER_1] = if (!isForTwo && level >= FRENCH_CAMPAIGN.first) 1 else 0
        choices[PLAYER_2] = if (!isForTwo && level < FRENCH_CAMPAIGN.first) 1 else 0
    }

    private suspend fun Scene.showTheBest(): Chosen? {
        stopMusic()
        isPointerShown = false
        painter.ground(page, Ground.BEST)
        flip()
        play(Sound.Music(MUSIC_OF_THE_BEST, fade = 4))
        painter.best(page, level, bestList(storage.read(listName(level))))
        show(Point(0x9B, 0x5F))
        waitForInput(isNew = true)
        openAgain()
        waitForInput(isNew = false)
        stopMusic()
        play(Sound.Music(MUSIC, fade = 4))
        return null
    }

    private suspend fun Scene.askForNumber(): Chosen? {
        painter.askNumber(page)
        show(Point(0x122, 0xB5))
        waitForInput(isNew = false)
        controls.clear()
        val number = typedDigit()
        isPointerShown = false
        painter.ground(page, Ground.MENU)
        flip()
        val loaded = number?.let { SavedGame.from(storage.read(saveName(it))) }?.let { load(it, settings()) }
        if (loaded != null) {
            fadeOut()
        } else if (number != null) {
            painter.noSuchGame(page)
            show(Point(0x122, 0xB5))
            retraces(51)
            waitForInput(isNew = true)
            isPointerShown = false
            painter.ground(page, Ground.MENU)
            flip()
        }
        openAgain()
        waitForInput(isNew = false)
        return loaded?.let(Chosen::Saved)
    }

    /** None if the player goes back. */
    private suspend fun Scene.typedDigit(): Int? {
        controls.isTyping = true
        var digit: Int? = null
        while (controls.players.none { it.fire } && !controls.leftButton && !controls.rightButton) {
            val key = controls.key
            controls.key = null
            digit = key?.letter?.digitToIntOrNull()
            if (digit != null || key?.scan == ESCAPE) break
            retraces(1)
        }
        controls.isTyping = false
        return digit
    }

    private suspend fun Scene.askForCountry(): Chosen? {
        var side = 1
        showCountry(side)
        waitForInput(isNew = false)
        var isAccepted: Boolean? = null
        while (isAccepted == null) {
            ticks = 0
            var effect: Int? = null
            var isChanged = false
            val flag = if (controls.leftButton) flagAt(controls.x, controls.y) else null
            if (flag != null) {
                side = flag
                isAccepted = true
                isChanged = true
                effect = CHOSEN
            }
            if (controls.rightButton || controls.key?.scan == ESCAPE) {
                isAccepted = false
                effect = BACK
            }
            controls.key = null
            for ((player, presses) in controls.players.zip(presses)) {
                val steps = listOf(presses.back.isNew(player.left), presses.forth.isNew(player.right)).count { it }
                player.left = false
                player.right = false
                if (steps > 0) {
                    side = (side + steps) % 2
                    isChanged = true
                    effect = MOVED
                }
                if (player.fire) {
                    isAccepted = true
                    isChanged = false
                    effect = CHOSEN
                    break
                }
                untilTicks(TURN)
            }
            if (effect != null) play(Sound.Effect(effect))
            if (isChanged) showCountry(side)
        }
        if (!isAccepted) {
            openAgain()
            waitForInput(isNew = false)
            return null
        }
        val listed = level
        if (side == 0) enter(FRENCH_CAMPAIGN.first)
        isPointerShown = false
        retraces(101)
        return battle(listed)
    }

    private suspend fun Scene.showCountry(side: Int) {
        painter.country(page, side)
        show(Point(if (side == 0) 0x52 else 0xEB, 0x58))
    }

    private fun flagAt(x: Int, y: Int): Int? = when {
        y !in 0x33..0x92 -> null
        x in 0x0B..0x9A -> 0
        x in 0xA4..0x133 -> 1
        else -> null
    }

    /** [listed]: the level whose list is at hand. */
    private fun battle(listed: Int) = Chosen.Battle(
        best = bestList(storage.read(listName(listed))).maxOf { it.score },
        settings = settings(),
    )

    private fun settings() = BattleSettings(
        level = level,
        isWinter = painter.levels[level].isWinter,
        isComputer = listOf(choices[PLAYER_1] == 1, choices[PLAYER_2] == 1),
        moveLimit = listOf(null, 4, 8, 16)[choices[0x0A]],
        showsOwnDepotsOnly = choices[0x09] == 1,
        palette = choices[0x06],
        hasBattleScenes = choices[0x0B] == 0,
        mouseSide = choices[0x0E],
        mouseSpeed = choices[0x0F],
    )

    private companion object {
        const val EXIT = 0
        const val MAIN = 1
        const val PLAYER_1 = 7
        const val PLAYER_2 = 8
        const val LIST = 1
        const val TO_DOS = 2
        const val LOAD = 3
        const val TURN = 5

        const val MUSIC = "mnu.adl"
    }
}
