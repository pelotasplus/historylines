package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Best
import dev.pelotasplus.historyline.data.Level
import dev.pelotasplus.historyline.data.lowest
import dev.pelotasplus.historyline.rules.Result

/** The French campaign; the German one is before it, the levels for two after it. */
internal val FRENCH_CAMPAIGN = 0x18..0x2F

/** How a battle ended; [results] is null when it was given up. */
internal class Outcome(val level: Int, val round: Int, val score: Int, val isComputer: List<Boolean>, val results: List<Result>?)

/** A score that may get into the list of [level]. */
internal class Record(val level: Int, val score: Int)

/** What follows a battle: [film], then an order, then two papers, then the menu on [level]. */
internal class After(
    val level: Int,
    val record: Record?,
    val film: Film?,
    val filmSide: Int,
    val canGetOrder: Boolean,
    val orderFilm: Film,
    val firstPaper: Int?,
    val isEnd: Boolean,
)

private const val PAPERS = 24
private const val FOR_DESTROYED_ENEMIES = 500

/** The original leaves finish_level before round 1, and then takes the ticks of a frame for the number of the list. */
private const val LIST_OF_THE_FIRST_ROUND = 4

internal fun after(outcome: Outcome, levels: List<Level>): After {
    val results = outcome.results.orEmpty()
    val isDestroyed = Result.WON in results
    val isDecided = isDestroyed || Result.HEADQUARTERS_TAKEN in results
    val hasTwoPeople = outcome.isComputer.none { it }
    val isWon = isDecided && (hasTwoPeople || isWonByOne(outcome, results))
    val isCounted = outcome.round >= 1
    val played = levels[outcome.level]
    val isEnd = isCounted && isWon && played.isLast
    val level = if (isCounted && isWon) outcome.level + played.step else outcome.level
    val score = when {
        outcome.results == null -> 0
        !isCounted -> outcome.score
        !isWon -> 0
        isDestroyed -> outcome.score + FOR_DESTROYED_ENEMIES
        else -> outcome.score
    }
    val paperLevel = if (isDecided && !isEnd) level - 1 else level
    return After(
        level = level,
        record = if (score > 0) Record(if (isCounted) outcome.level else LIST_OF_THE_FIRST_ROUND, score) else null,
        film = if (!isWon) null else if (isDestroyed) Film.DESTROYED else Film.HEADQUARTERS,
        filmSide = if (results.firstOrNull() == Result.HEADQUARTERS_TAKEN) 0 else 1,
        canGetOrder = isCounted && score > 0,
        orderFilm = if (results.firstOrNull().isVictory) Film.ORDER_GERMAN else Film.ORDER_FRENCH,
        firstPaper = if (hasTwoPeople || level > FRENCH_CAMPAIGN.last || paperLevel < 0) null else 2 * (paperLevel % PAPERS),
        isEnd = isEnd,
    )
}

private val Result?.isVictory get() = this == Result.HEADQUARTERS_TAKEN || this == Result.WON

/** Only against a computer on the side that the campaign gives it. */
private fun isWonByOne(outcome: Outcome, results: List<Result>): Boolean {
    val side = outcome.isComputer.indexOf(false)
    return side >= 0 && results[side].isVictory && if (side == 0) outcome.level < FRENCH_CAMPAIGN.first else outcome.level >= FRENCH_CAMPAIGN.first
}

/** The number of the order for a score that gets into the list; not each time. */
internal fun orderAfter(score: Int, best: List<Best>, random: Int): Int? =
    (random and 7).takeIf { score > best[best.lowest()].score && it < 3 }
