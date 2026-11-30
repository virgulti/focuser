package app.focuser.domain

import app.focuser.data.db.BreakSuggestionEntity
import kotlin.random.Random

const val SUGGESTION_MAX_LENGTH = 120
const val SUGGESTIONS_PER_BREAK = 3

/**
 * Deterministic pick of up to [n] enabled suggestions: the same [seed] (the phaseStartedAt of the
 * break) over the same list always gives the same result, so the card does not change during a break.
 */
fun pickSuggestions(all: List<BreakSuggestionEntity>, seed: Long, n: Int = SUGGESTIONS_PER_BREAK): List<BreakSuggestionEntity> =
    all.filter { it.enabled }.sortedBy { it.id }.shuffled(Random(seed)).take(n)

enum class SuggestionError { EMPTY, TOO_LONG }

/** Validates a suggestion text (mandatory, max [SUGGESTION_MAX_LENGTH] characters after trim). */
fun validateSuggestion(text: String): SuggestionError? = when {
    text.trim().isEmpty() -> SuggestionError.EMPTY
    text.trim().length > SUGGESTION_MAX_LENGTH -> SuggestionError.TOO_LONG
    else -> null
}
