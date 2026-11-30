package app.focuser.ui.components

import app.focuser.data.repo.TaskNameError
import app.focuser.data.repo.TaskNameException
import app.focuser.data.repo.TaskNameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskPickerLogicTest {
    @Test fun duplicateFailureMapsToDuplicateError() {
        val r = TaskNameValidator.validate(" Study ", listOf("study"))
        assertEquals(TaskNameError.DUPLICATE, taskNameErrorOf(r.exceptionOrNull()))
    }

    @Test fun emptyAndTooLongMap() {
        assertEquals(TaskNameError.EMPTY, taskNameErrorOf(TaskNameException(TaskNameError.EMPTY)))
        val long = "x".repeat(TaskNameValidator.MAX_LENGTH + 1)
        assertEquals(TaskNameError.TOO_LONG, taskNameErrorOf(TaskNameValidator.validate(long, emptyList()).exceptionOrNull()))
    }

    @Test fun otherFailuresMapToNull() {
        assertNull(taskNameErrorOf(RuntimeException("db")))
        assertNull(taskNameErrorOf(null))
    }
}
