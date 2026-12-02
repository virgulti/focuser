package app.focuser.domain

/** One block of the day: base XP and the weight of its task (null when unassigned). */
data class SummaryBlock(val baseXp: Int, val weight: Int?)

/**
 * Summary of the day (doc-1 5.1).
 * [productivity] is the mean weight of all blocks (unassigned = 0), rounded half-up to 1 decimal; null without blocks.
 */
data class DailySummary(val xp: Int, val assignedBlocks: Int, val productivity: Double?)

fun dailySummary(blocks: List<SummaryBlock>): DailySummary {
    val assigned = blocks.filter { it.weight != null }
    val xp = assigned.sumOf { weightedXp(it.baseXp, it.weight!!) }
    if (blocks.isEmpty()) return DailySummary(xp, 0, null)
    val weightSum = assigned.sumOf { it.weight!! }
    // Half-up on integers (tenths) to avoid floating point errors.
    val tenths = (weightSum * 20 + blocks.size) / (2 * blocks.size)
    return DailySummary(xp, assigned.size, tenths / 10.0)
}
