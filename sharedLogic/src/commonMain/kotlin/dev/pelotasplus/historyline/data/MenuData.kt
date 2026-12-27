package dev.pelotasplus.historyline.data

internal class Point(val x: Int, val y: Int)

/** [right] and [bottom] are outside. */
internal class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Texts stay bytes: the fonts have letters of their own for some signs. */
internal class MenuItem(
    val choices: List<ByteArray>,
    val icons: List<Int>,
    val kind: Kind,
    val target: Int,
    val isHidden: Boolean,
    val help: List<ByteArray>,
    val box: Box,
) {
    enum class Kind(val number: Int) { ACTION(1), CHOICE(2), CODE(4), PAGE(5) }
}

internal class MenuPage(val title: ByteArray, val itemsAt: Point, val titleAt: Point, val helpAt: Point, val items: List<Int>)

/** MNUDATA.DAT, see THE MAIN MENU in historyline.chani. */
internal class MenuData(data: ByteArray, words: MenuWords? = null) {
    private val from = Bytes(data)

    val texts: List<ByteArray> = List(16) { text(from.at(2 + 32 * it), 32, words?.texts?.get(it)) }

    private val itemRecords = List(19) { from.at(0x202 + 0xD8 * it) }

    val items: List<MenuItem> = itemRecords.mapIndexed { n, item ->
        val itemWords = words?.items?.get(n)
        MenuItem(
            choices = List(item.u8(0x73)) { text(item.at(8 + 20 * it), 20, itemWords?.choices?.get(it)) },
            icons = List(item.u8(0x73)) { item.u8(0x6C + it) },
            kind = MenuItem.Kind.entries.find { it.number == item.u8(0x72) } ?: throw ImportException("The menu is damaged."),
            target = item.u8(0x76),
            isHidden = item.u8(0x77) != 0,
            help = List(3) { text(item.at(0x78 + 32 * it), 32, itemWords?.help?.get(it)) },
            box = Box(item.u16(0), item.u16(2), item.u16(4), item.u16(6)),
        )
    }

    val firstChoices: List<Int> = itemRecords.map { it.u8(0x74) }

    val pages: List<MenuPage> = List(5) { n ->
        val page = from.at(0x120A + 0x34 * n)
        MenuPage(
            title = text(page.at(12), 32, words?.titles?.get(n)),
            itemsAt = point(page, 0),
            titleAt = point(page, 4),
            helpAt = point(page, 8),
            items = List(page.u8(0x32)) { page.u8(0x2C + it) },
        )
    }

    private fun point(page: Bytes, at: Int) = Point(page.u16(at), page.u16(at + 2))

    private fun text(at: Bytes, size: Int, translated: String?): ByteArray {
        if (translated != null && translated != SAME) return dosLetters(translated)
        val length = (0 until size).firstOrNull { at.u8(it) == 0 } ?: size
        return at.copy(0, length)
    }
}
