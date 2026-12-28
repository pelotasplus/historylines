package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.rules.Result

/**
 * hl.exe alone. [clock] gives the counter of the BIOS, 18.2 a second since midnight: a computer builds by chance.
 */
fun game(files: GameFiles, clock: () -> Int = { 0 }, storage: Storage = MemoryStorage(), mouse: MouseStyle = MouseStyle()): Machine =
    Machine(files) { mainProgram(files, clock, storage, mouse) }

/** True at the end of a campaign. */
internal suspend fun Scene.mainProgram(files: GameFiles, clock: () -> Int, storage: Storage, mouse: MouseStyle = MouseStyle()): Boolean {
    val painter = MenuPainter(files)
    val films = Films(files)
    val papers = Papers(files, films)
    val fights = FightShow(files)
    var roles: List<Role>? = null
    val menu = Menu(painter, storage) { save, settings -> loaded(files, save, settings, Chance.fromClock(clock()), roles, clock) }
    titles(files)
    var record: Record? = null
    while (true) {
        val chosen = with(menu) { choose(record) }
        val battle = when (chosen) {
            is Chosen.Battle -> Battle(files, chosen.settings, Chance.fromClock(clock()), roles, best = chosen.best, clock = clock)
            is Chosen.Saved -> chosen.loaded.battle
            Chosen.ToDos -> return false
        }
        roles = battle.roles
        flip()
        if (chosen is Chosen.Battle) newUnits(files, painter, battle.settings.level)
        val results = play(files, battle, storage, (chosen as? Chosen.Saved)?.loaded, fights, mouse)
        val outcome = with(battle) { Outcome(settings.level, round, score, settings.isComputer, results) }
        val after = afterBattle(films, papers, painter.levels, outcome, storage, battle.memories.chance.next())
        if (after.isEnd) return true
        menu.level = after.level
        record = after.record
    }
}

/** From the first page until the battle is won, lost or given up; then there are no results. */
internal suspend fun Scene.play(
    files: GameFiles, battle: Battle, storage: Storage = MemoryStorage(), loaded: Loaded? = null,
    fights: FightShow = FightShow(files), mouse: MouseStyle = MouseStyle(),
): List<Result>? {
    val loop = BattleLoop(this, files, battle, controls, storage, fights, mouse)
    isPointerShown = false
    controls.clear()
    with(loop) {
        if (loaded != null) begin(loaded) else begin()
        this@play.palette = loop.palette
        flip()
        fadeIn()
        if (hasMusic) play(battle.music)
        play()
        if (hasMusic) stopMusic()
        this@play.palette = loop.palette
    }
    fadeOut()
    controls.mouse(null, 0)
    return loop.results
}
