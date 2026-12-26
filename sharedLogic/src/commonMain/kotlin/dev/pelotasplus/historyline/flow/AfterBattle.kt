package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Level
import dev.pelotasplus.historyline.data.bestList

/** The film of the victory, an order for a good score and the papers. [random] decides about the order. */
internal suspend fun Scene.afterBattle(films: Films, papers: Papers, levels: List<Level>, outcome: Outcome, storage: Storage, random: Int): After {
    val after = after(outcome, levels)
    with(films) {
        if (after.film != null) show(after.film, side = after.filmSide)
        if (after.canGetOrder && after.record != null) {
            val best = bestList(storage.read(listName(after.record.level)))
            orderAfter(after.record.score, best, random)?.let { show(after.orderFilm, order = it) }
        }
    }
    if (after.firstPaper != null) with(papers) { show(after.firstPaper) }
    return after
}
