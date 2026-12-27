package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.Best
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.data.toBytes
import dev.pelotasplus.historyline.flow.Chosen
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Menu
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.loaded
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.MenuPainter
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The menu without the titles, driven by a player. */
internal class MenuPlayer(saved: Map<String, ByteArray> = emptyMap(), files: GameFiles = Original.files) {
    val painter = MenuPainter(files)
    val menu = Menu(painter, MemoryStorage().apply { for ((name, file) in saved) write(name, file) {} }) { save, settings ->
        loaded(files, save, settings, Chance(1, 281))
    }
    var chosen: Chosen? = null
    val sounds = mutableListOf<Sound>()
    val machine = Machine(files) { chosen = with(menu) { choose() } }

    init {
        wait(100)
        sounds.clear()
    }

    fun wait(steps: Int) = repeat(steps) { sounds += machine.step(emptyList()) }

    private fun give(input: Input, steps: Int) {
        sounds += machine.step(listOf(input))
        wait(steps)
    }

    fun press(scan: Int, letter: Char? = null) {
        give(Input.KeyDown(scan, letter), 10)
        give(Input.KeyUp(scan), 40)
    }

    fun type(text: String) = text.forEach { press(0x10, it) }

    fun point(x: Int, y: Int) = give(Input.Pointer(x, y), 10)

    fun click(isRight: Boolean = false) {
        give(Input.Button(isRight, isDown = true), 10)
        give(Input.Button(isRight, isDown = false), 40)
    }

    fun shown(draw: MenuPainter.(Framebuffer) -> Unit) =
        assertContentEquals(Framebuffer().also { painter.draw(it) }.pixels, machine.page.pixels)

    fun showsPage(page: Int, line: Int, choices: List<Int>? = null) = shown {
        page(it, page, line, choices ?: atStart(), levels[menu.level].code)
    }

    private fun atStart() = painter.data.firstChoices.toMutableList().also { it[8] = 1 }

    fun battle() = assertIs<Chosen.Battle>(chosen).settings

    fun hasPointerAt(x: Int, y: Int) {
        val expected = Framebuffer().also { machine.page.pixels.copyInto(it.pixels) }
        expected.draw(painter.pointer, x, y)
        assertContentEquals(expected.pixels, machine.shown.pixels)
    }

    /** Moves there and presses at once, before the menu has looked at the pointer. */
    fun clickAt(x: Int, y: Int) {
        sounds += machine.step(listOf(Input.Pointer(x, y), Input.Button(isRight = false, isDown = true)))
        wait(10)
        give(Input.Button(isRight = false, isDown = false), 40)
    }
}

class MenuTest {
    private val player = MenuPlayer()

    @Test
    fun aCodeChoosesTheLevelAndWhoPlays() {
        for ((code, level, computers) in listOf(
            Triple("CIVIL", 1, listOf(false, true)),
            Triple("batle", 24, listOf(true, false)),
            Triple("TRACK", 48, listOf(false, false)),
        )) {
            val player = MenuPlayer()
            player.press(DOWN)
            player.press(SPACE)
            player.type(code)
            player.press(ENTER, '\r')
            player.press(UP)
            player.press(SPACE)
            player.press(SPACE)
            player.wait(200)
            assertEquals(level, player.battle().level, code)
            assertEquals(computers, player.battle().isComputer, code)
        }
    }

    @Test
    fun aCodeThatIsTooShortChangesNothing() {
        player.press(DOWN)
        player.press(SPACE)
        player.type("CIVI")
        player.press(ENTER, '\r')
        player.showsPage(1, 1)
        assertEquals(0, player.menu.level)
    }

    @Test
    fun choicesReachTheBattle() {
        player.press(DOWN)
        player.press(DOWN)
        player.press(SPACE)
        player.press(SPACE)
        player.press(UP)
        player.press(UP)
        repeat(3) { player.press(SPACE) }
        player.press(ESCAPE)
        player.press(SPACE)
        player.press(SPACE)
        player.wait(300)
        val settings = player.battle()
        assertFalse(settings.hasBattleScenes)
        assertEquals(16, settings.moveLimit)
        assertEquals(0, settings.level)
        assertTrue(player.machine.isOver)
        assertContentEquals(ByteArray(64000), player.machine.page.pixels)
        assertEquals(3, player.machine.brightness)
    }

    @Test
    fun theMoveLimitGoesRound() {
        player.press(DOWN)
        player.press(DOWN)
        player.press(SPACE)
        player.press(UP)
        player.press(UP)
        repeat(4) { player.press(SPACE) }
        player.showsPage(2, 4)
    }

    @Test
    fun toDos() {
        player.press(ESCAPE)
        player.press(SPACE)
        player.wait(100)
        assertEquals(Chosen.ToDos, player.chosen)
    }

    private fun MenuPlayer.askForAGame() {
        repeat(4) { press(DOWN) }
        press(SPACE)
        press(DOWN)
        press(SPACE)
    }

    @Test
    fun aSavedGame() {
        val player = MenuPlayer(mapOf("07.dat" to Original.capture("battle/save-00.dat")))
        player.askForAGame()
        player.type("7")
        player.wait(150)
        assertEquals(0, assertIs<Chosen.Saved>(player.chosen).loaded.battle.settings.level)
    }

    @Test
    fun aDamagedGameIsNotThere() {
        val player = MenuPlayer(mapOf("07.dat" to Original.capture("battle/save-00.dat").copyOf(35_000)))
        player.askForAGame()
        player.type("7")
        player.shown { noSuchGame(it) }
        assertEquals(0xFC, player.machine.brightness)
        assertNull(player.chosen)
    }

    @Test
    fun aSavedGameThatIsNotThere() {
        player.askForAGame()
        player.shown { askNumber(it) }
        player.type("7")
        player.shown { noSuchGame(it) }
        player.wait(20)
        player.press(SPACE)
        player.showsPage(4, 1)
        assertNull(player.chosen)
    }

    @Test
    fun theBestOfALevel() {
        val file = byteArrayOf(5, 0, 0, 0, 9, 0, 0, 0, 1, 0, 0, 0, 7, 0, 0, 0) + "ADA\u0000xxEVE\u0000xxUDO\u0000xxOTTO\u0000x".encodeToByteArray()
        val player = MenuPlayer(mapOf("00.hi" to file))
        repeat(4) { player.press(DOWN) }
        player.press(SPACE)
        player.press(SPACE)
        player.wait(60)
        player.shown { best(it, 0, bestList(file)) }
        player.hasPointerAt(0x9B, 0x5F)
    }

    @Test
    fun aHeldKeyChoosesOnce() {
        player.machine.step(listOf(Input.KeyDown(SPACE)))
        player.wait(210)
        player.shown { country(it, 1) }
        assertNull(player.chosen)
    }

    @Test
    fun theWayBackIsAnArrowInThePicture() {
        player.press(UP)
        player.point(289, 181)
        player.showsPage(1, 5)
        player.click()
        player.showsPage(0, 0)
    }

    private fun MenuPlayer.pointsAt(page: Int, line: Int) {
        showsPage(page, line)
        val at = painter.middle(page, line)
        hasPointerAt(at.x, at.y)
    }

    @Test
    fun aKeyPutsThePointerOnTheItem() {
        player.press(UP)
        player.pointsAt(1, 5)
    }

    @Test
    fun aClickPutsThePointerOnTheFirstItemOfTheNextPage() {
        player.point(40, 97)
        player.click()
        player.pointsAt(2, 0)
    }

    /** As in the original, where the search under the pointer ends at the page's last item, the way back. */
    @Test
    fun fireWithThePointerOverNothingGoesBack() {
        player.point(200, 20)
        player.press(SPACE)
        player.showsPage(0, 0)
    }

    @Test
    fun aQuickClickOnTheCodeTypesThere() {
        val before = player.machine.page.pixels.copyOf()
        val at = player.painter.middle(1, 1)
        player.clickAt(at.x, at.y)
        val changed = before.indices.filter { before[it] != player.machine.page.pixels[it] }.map { it / Framebuffer.WIDTH }
        assertTrue(changed.min() >= player.painter.textAt(1, 1).y - 2, "${changed.min()}")
    }

    @Test
    fun eachChoiceReachesTheBattle() {
        val first = player.painter.data.firstChoices
        for ((page, items) in listOf(2 to listOf(0x0B, 7, 8, 9, 0x0A), 3 to listOf(6, 0x0E, 0x0F))) {
            for ((line, item) in items.withIndex()) {
                val player = MenuPlayer()
                assertEquals(items, player.painter.data.pages[page].items.dropLast(1))
                repeat(page) { player.press(DOWN) }
                player.press(SPACE)
                repeat(line) { player.press(DOWN) }
                player.press(SPACE)
                player.press(ESCAPE)
                player.press(SPACE)
                player.press(SPACE)
                player.wait(300)
                val expected = first.toMutableList().also { it[8] = 1 }
                expected[item] = (expected[item] + 1) % player.painter.data.items[item].choices.size
                // START chooses the players again.
                expected[7] = 0
                expected[8] = 1
                val settings = player.battle()
                assertEquals(expected[6], settings.palette, "$item")
                assertEquals(expected[9] == 1, settings.showsOwnDepotsOnly, "$item")
                assertEquals(listOf(null, 4, 8, 16)[expected[0x0A]], settings.moveLimit, "$item")
                assertEquals(expected[0x0B] == 0, settings.hasBattleScenes, "$item")
                assertEquals(expected[0x0E], settings.mouseSide, "$item")
                assertEquals(expected[0x0F], settings.mouseSpeed, "$item")
            }
        }
    }

    private fun askForTheCountry() {
        player.press(SPACE)
        player.shown { country(it, 1) }
    }

    @Test
    fun thePointerIsOnTheFlag() {
        askForTheCountry()
        player.hasPointerAt(0xEB, 0x58)
        player.press(LEFT)
        player.shown { country(it, 0) }
        player.hasPointerAt(0x52, 0x58)
    }

    @Test
    fun aClickOnAFlagChoosesTheCountry() {
        for ((x, level) in listOf(0x52 to 24, 0xEB to 0)) {
            val player = MenuPlayer()
            player.press(SPACE)
            player.clickAt(x, 0x58)
            player.wait(300)
            assertEquals(level, player.battle().level)
        }
    }

    @Test
    fun theRightButtonLeavesTheCountries() {
        askForTheCountry()
        player.click(isRight = true)
        player.showsPage(1, 0)
        assertNull(player.chosen)
    }

    /** The original has the list of level 0 at hand when France is chosen, and does not read the one of level 24. */
    @Test
    fun theBattleKnowsTheBestScore() {
        fun list(vararg scores: Int) = scores.map { Best(it, ByteArray(6)) }.toBytes()
        for ((x, best) in listOf(0x52 to 70, 0xEB to 70)) {
            val player = MenuPlayer(mapOf("00.HI" to list(5, 70, 9, 1), "24.HI" to list(8, 8, 8, 8)))
            player.press(SPACE)
            player.clickAt(x, 0x58)
            player.wait(300)
            assertEquals(best, assertIs<Chosen.Battle>(player.chosen).best)
        }
    }

    /** 100 retraces in the recording of the original. */
    @Test
    fun theCountryStaysForAWhile() {
        askForTheCountry()
        player.machine.step(listOf(Input.KeyDown(SPACE)))
        val steps = generateSequence { player.machine.step(emptyList()) }.takeWhile { player.machine.brightness == 0xFC }.count()
        assertTrue(steps in 100..110, "$steps")
    }

    @Test
    fun aButtonLeavesTheQuestionForAGame() {
        for (isRight in listOf(false, true)) {
            val player = MenuPlayer()
            player.askForAGame()
            player.hasPointerAt(0x122, 0xB5)
            player.click(isRight)
            player.showsPage(4, 1)
        }
    }

    @Test
    fun theNoticeOfAMissingGameStaysForAWhile() {
        player.askForAGame()
        player.machine.step(listOf(Input.KeyDown(8, '7'), Input.KeyUp(8)))
        player.wait(25)
        player.shown { noSuchGame(it) }
        player.hasPointerAt(0x122, 0xB5)
        player.press(SPACE)
        player.shown { noSuchGame(it) }
    }

    @Test
    fun aSavedGameFadesOutOnce() {
        val player = MenuPlayer(mapOf("07.dat" to Original.capture("battle/save-00.dat")))
        player.askForAGame()
        player.machine.step(listOf(Input.KeyDown(8, '7'), Input.KeyUp(8)))
        val brightness = List(300) { player.machine.step(emptyList()); player.machine.brightness }
        assertTrue(player.machine.isOver)
        assertEquals(brightness.sortedDescending(), brightness)
    }

    private companion object {
        const val ESCAPE = 0x01
        const val ENTER = 0x1C
        const val LEFT = 0x4B
        const val DOWN = 0x50
    }
}
