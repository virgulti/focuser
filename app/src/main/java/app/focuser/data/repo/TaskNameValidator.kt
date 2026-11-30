package app.focuser.data.repo

enum class TaskNameError { EMPTY, TOO_LONG, DUPLICATE }

class TaskNameException(val error: TaskNameError) : Exception(error.name)

/** Pure validation of task names (no Android dependencies). */
object TaskNameValidator {
    const val MAX_LENGTH = 60

    /** Returns the trimmed name, or the first error found. [existingNames] must exclude the task being renamed. */
    fun validate(name: String, existingNames: Collection<String>): Result<String> {
        val trimmed = name.trim()
        val error = when {
            trimmed.isEmpty() -> TaskNameError.EMPTY
            trimmed.length > MAX_LENGTH -> TaskNameError.TOO_LONG
            existingNames.any { it.trim().equals(trimmed, ignoreCase = true) } -> TaskNameError.DUPLICATE
            else -> null
        }
        return if (error == null) Result.success(trimmed) else Result.failure(TaskNameException(error))
    }
}
