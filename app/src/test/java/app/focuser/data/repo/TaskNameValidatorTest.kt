package app.focuser.data.repo

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskNameValidatorTest {
    private fun errorOf(name: String, existing: List<String> = emptyList()) =
        (TaskNameValidator.validate(name, existing).exceptionOrNull() as? TaskNameException)?.error

    @Test fun validNameIsTrimmed() {
        assertEquals("Study", TaskNameValidator.validate("  Study ", emptyList()).getOrNull())
    }

    @Test fun emptyAndBlankRejected() {
        assertEquals(TaskNameError.EMPTY, errorOf(""))
        assertEquals(TaskNameError.EMPTY, errorOf("   "))
    }

    @Test fun lengthLimit() {
        assertEquals(null, errorOf("a".repeat(60)))
        assertEquals(TaskNameError.TOO_LONG, errorOf("a".repeat(61)))
    }

    @Test fun duplicateIsCaseInsensitive() {
        assertEquals(TaskNameError.DUPLICATE, errorOf("study", listOf("Study")))
        assertEquals(TaskNameError.DUPLICATE, errorOf(" STUDY ", listOf("Study")))
    }
}
