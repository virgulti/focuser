package app.focuser.domain

const val MIN_WEIGHT = 0
const val MAX_WEIGHT = 10
const val DEFAULT_WEIGHT = 10

/**
 * Effective XP of one block: the base XP (nominal minutes) scaled by the task weight 0..10,
 * rounded half-up per block. Same formula as the SQL `(b.xp * t.weight + 5) / 10` (doc-2 section 6-bis).
 */
fun weightedXp(baseXp: Int, weight: Int): Int = (baseXp * weight + 5) / 10
