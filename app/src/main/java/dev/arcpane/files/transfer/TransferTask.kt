package dev.arcpane.files.transfer

enum class TransferOperation(val label: String) {
    COPY("Copy"),
    MOVE("Move"),
    DELETE("Delete"),
    EXTRACT("Extract"),
    COMPRESS("Compress")
}

enum class TransferStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class TransferTask(
    val id: String,
    val operation: TransferOperation,
    val title: String,
    val status: TransferStatus = TransferStatus.QUEUED,
    val currentFile: String = "",
    val processedItems: Int = 0,
    val totalItems: Int = 0,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = when {
            status == TransferStatus.COMPLETED -> 1f
            totalBytes > 0L -> (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalItems > 0 -> (processedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)

    val remainingItems: Int
        get() = (totalItems - processedItems).coerceAtLeast(0)

    val isActive: Boolean
        get() = status == TransferStatus.QUEUED || status == TransferStatus.RUNNING
}
