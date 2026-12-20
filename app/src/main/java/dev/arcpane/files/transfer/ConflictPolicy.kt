package dev.arcpane.files.transfer

/**
 * Policy when a transfer encounters an existing destination file.
 */
enum class ConflictAction {
    OVERWRITE,
    SKIP,
    AUTO_RENAME,
    CANCEL
}

data class ConflictDecision(
    val action: ConflictAction,
    val applyToAll: Boolean = false
)

data class ConflictRequest(
    val taskId: String,
    val fileName: String,
    val sourceUri: String,
    val destinationUri: String
)

fun interface ConflictResolver {
    suspend fun resolve(request: ConflictRequest): ConflictDecision
}
