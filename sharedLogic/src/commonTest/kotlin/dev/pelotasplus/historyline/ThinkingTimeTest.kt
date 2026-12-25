package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Command
import dev.pelotasplus.historyline.computer.ComputerPlayer
import dev.pelotasplus.historyline.computer.Memories
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.computer.carryOut
import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Holder
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

/** Prints how long the computer thinks on the largest map. Compare the JVM and the browser. */
class ThinkingTimeTest {
    private class Times(val assess: Duration, val plan: Duration, val longestPlan: Duration, val longestCommand: Duration, val commands: Int)

    private fun SmallMap.headquarters(side: Int, x: Int, y: Int) {
        state.headquarters[side] = Holder(Holder.empty(), IntArray(4) { 2 * cell(x, y) }, IntArray(2) { 30 }, 100, side)
        state.maps.forEach { it.setGround(cell(x, y), 1 + side) }
    }

    private fun think(): Times = with(SmallMap(hexes = Hexes(32, 48))) {
        for (side in 0..1) {
            headquarters(side, 16, if (side == 0) 1 else 46)
            for (n in 0 until 100) unit(if (n % 10 == 0) AEROPLANE else SOLDIERS, 1 + 3 * (n % 10), 5 + 2 * (n / 10) + side * 19, side)
        }
        val roles = List(state.types.size) { Role(50, Role.CAPTURES or Role.GUARD, 0) }
        val memories = Memories(roles, Chance(1, 281))
        val computer = ComputerPlayer(orders, 0, memories)
        val assess = measureTime { computer.assess() }
        val steps = computer.plan().iterator()
        var plan = Duration.ZERO
        var longestPlan = Duration.ZERO
        while (true) {
            val (hasNext, time) = measureTimedValue { steps.hasNext() }
            plan += time
            longestPlan = maxOf(longestPlan, time)
            if (!hasNext) break
            steps.next()
        }
        val commands = computer.commands(attacks = false).filterNotNull().iterator()
        var longest = Duration.ZERO
        var count = 0
        while (true) {
            val (command, time) = measureTimedValue { commands.next().also { orders.carryOut(it, 0, memories) } }
            longest = maxOf(longest, time)
            if (command == Command.End) break
            count++
        }
        return Times(assess, plan, longestPlan, longest, count)
    }

    @Test
    fun largeBattle() {
        repeat(3) { think() }
        val times = think()
        println("Thinks: assess ${times.assess}, plan ${times.plan}, longest step of it ${times.longestPlan}, longest command ${times.longestCommand} of ${times.commands}")
        assertTrue(times.commands > 0)
    }
}
