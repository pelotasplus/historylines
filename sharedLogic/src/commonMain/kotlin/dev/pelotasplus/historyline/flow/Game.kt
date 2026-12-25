package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.render.MenuPainter

/**
 * The whole program. [saved] gives a file that the game has written, such as "00.hi" or "07.dat"; [clock] the counter of the
 * BIOS, 18.2 a second since midnight: a computer builds by chance.
 */
fun game(files: GameFiles, clock: () -> Int = { 0 }, saved: (String) -> ByteArray? = { null }): Machine {
    val painter = MenuPainter(files)
    val menu = Menu(painter, saved)
    return Machine(files) {
        titles(files)
        var roles: List<Role>? = null
        while (true) {
            when (val chosen = with(menu) { choose() }) {
                is Chosen.Battle -> roles = battle(files, chosen.settings, Chance.fromClock(clock()), roles).roles
                is Chosen.Saved -> notYet(painter, listOf("[SPIELSTAND]".encodeToByteArray()))
                Chosen.ToDos -> break
            }
        }
    }
}

/** From the first page until the battle is won, lost or given up. */
internal suspend fun Scene.battle(files: GameFiles, settings: BattleSettings, chance: Chance, lastRoles: List<Role>? = null): Battle {
    val battle = Battle(files, settings, chance, lastRoles)
    val loop = BattleLoop(this, files, battle, controls)
    isPointerShown = false
    controls.clear()
    with(loop) {
        begin()
        this@battle.palette = loop.palette
        flip()
        fadeIn()
        play(battle.music)
        play()
        if (hasMusic) stopMusic()
        this@battle.palette = loop.palette
    }
    fadeOut()
    controls.mouse(null, 0)
    return battle
}

/** In place of a saved game, until there is one. */
private suspend fun Scene.notYet(painter: MenuPainter, texts: List<ByteArray>) {
    painter.ground(page, MenuPainter.Ground.MENU)
    painter.writeInTheMiddle(page, 6, "[PULSE]".encodeToByteArray())
    for ((text, y) in texts.zip(listOf(0x37, 0x50, 0x69))) painter.writeInTheMiddle(page, y, text)
    painter.writeInTheMiddle(page, 0x82, "[NOCH NICHT SPIELBAR]".encodeToByteArray())
    isPointerShown = true
    flip()
    fadeIn()
    waitForInput(isNew = true)
    fadeOut()
    isPointerShown = false
}
