package dev.arcpane.files.transfer

import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * Cross-VFS coroutine transfer engine supporting Copy, Move, Delete, conflict policies,
 * live throughput metrics, and per-task cancellation.
 */
class TransferEngine(
    private val vfsRegistry: VfsRegistry,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultConflictResolver: ConflictResolver = ConflictResolver {
        ConflictDecision(ConflictAction.OVERWRITE, applyToAll = false)
    }
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val _tasks = MutableStateFlow<List<TransferTask>>(emptyList())
    val tasks: StateFlow<List<TransferTask>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun enqueueCopy(
        sources: List<FileNode>,
        destinationDirUri: String,
        conflictResolver: ConflictResolver = defaultConflictResolver,
        onFinished: (() -> Unit)? = null
    ): String {
        val id = UUID.randomUUID().toString()
        val label = if (sources.size == 1) "Copy ${sources.first().name}" else "Copy ${sources.size} items"
        val task = TransferTask(
            id = id,
            operation = TransferOperation.COPY,
            title = label,
            totalItems = sources.size
        )
        addTask(task)
        val job = scope.launch {
            executeTransfer(
                taskId = id,
                sources = sources,
                destinationDirUri = destinationDirUri,
                deleteSourcesAfter = false,
                conflictResolver = conflictResolver,
                onFinished = onFinished
            )
        }
        activeJobs[id] = job
        return id
    }

    fun enqueueMove(
        sources: List<FileNode>,
        destinationDirUri: String,
        conflictResolver: ConflictResolver = defaultConflictResolver,
        onFinished: (() -> Unit)? = null
    ): String {
        val id = UUID.randomUUID().toString()
        val label = if (sources.size == 1) "Move ${sources.first().name}" else "Move ${sources.size} items"
        val task = TransferTask(
            id = id,
            operation = TransferOperation.MOVE,
            title = label,
            totalItems = sources.size
        )
        addTask(task)
        val job = scope.launch {
            executeTransfer(
                taskId = id,
                sources = sources,
                destinationDirUri = destinationDirUri,
                deleteSourcesAfter = true,
                conflictResolver = conflictResolver,
                onFinished = onFinished
            )
        }
        activeJobs[id] = job
        return id
    }

    fun enqueueDelete(
        targets: List<FileNode>,
        onFinished: (() -> Unit)? = null
    ): String {
        val id = UUID.randomUUID().toString()
        val label = if (targets.size == 1) "Delete ${targets.first().name}" else "Delete ${targets.size} items"
        val task = TransferTask(
            id = id,
            operation = TransferOperation.DELETE,
            title = label,
            totalItems = targets.size
        )
        addTask(task)
        val job = scope.launch {
            try {
                updateTask(id) { it.copy(status = TransferStatus.RUNNING) }
                targets.forEachIndexed { index, node ->
                    coroutineContext.ensureActive()
                    updateTask(id) { it.copy(currentFile = node.name, processedItems = index) }
                    val provider = vfsRegistry.providerForUri(node.uri)
                    provider.delete(node.uri, recursive = true)
                    updateTask(id) { it.copy(processedItems = index + 1) }
                }
                updateTask(id) {
                    it.copy(
                        status = TransferStatus.COMPLETED,
                        currentFile = "",
                        speedBytesPerSec = 0L
                    )
                }
                onFinished?.invoke()
            } catch (_: CancellationException) {
                updateTask(id) {
                    it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0L)
                }
            } catch (e: Throwable) {
                updateTask(id) {
                    it.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = e.message ?: e.javaClass.simpleName,
                        speedBytesPerSec = 0L
                    )
                }
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
        return id
    }

    /**
     * Registers an externally managed task (such as Archive extract/compress) so it appears
     * in the same progress sheet and foreground service notification.
     */
    fun runManagedTask(
        operation: TransferOperation,
        title: String,
        totalItems: Int = 1,
        block: suspend (progress: (currentFile: String, processedItems: Int, totalItems: Int, bytes: Long, totalBytes: Long) -> Unit) -> Unit,
        onFinished: (() -> Unit)? = null
    ): String {
        val id = UUID.randomUUID().toString()
        val task = TransferTask(
            id = id,
            operation = operation,
            title = title,
            totalItems = totalItems
        )
        addTask(task)
        val job = scope.launch {
            var lastSampleTime = System.currentTimeMillis()
            var lastSampleBytes = 0L
            var currentSpeed = 0L
            try {
                updateTask(id) { it.copy(status = TransferStatus.RUNNING) }
                block { currentFile, processed, total, bytes, totalBytes ->
                    val now = System.currentTimeMillis()
                    val dt = now - lastSampleTime
                    if (dt >= 300L) {
                        currentSpeed = ((bytes - lastSampleBytes).coerceAtLeast(0L) * 1000L) / dt
                        lastSampleTime = now
                        lastSampleBytes = bytes
                    }
                    updateTask(id) {
                        it.copy(
                            currentFile = currentFile,
                            processedItems = processed,
                            totalItems = total,
                            bytesTransferred = bytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = currentSpeed
                        )
                    }
                }
                updateTask(id) {
                    it.copy(
                        status = TransferStatus.COMPLETED,
                        processedItems = it.totalItems,
                        speedBytesPerSec = 0L
                    )
                }
                onFinished?.invoke()
            } catch (_: CancellationException) {
                updateTask(id) {
                    it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0L)
                }
            } catch (e: Throwable) {
                updateTask(id) {
                    it.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = e.message ?: e.javaClass.simpleName,
                        speedBytesPerSec = 0L
                    )
                }
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
        return id
    }

    fun cancel(taskId: String) {
        activeJobs[taskId]?.cancel()
    }

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.isActive } }
    }

    fun activeJob(taskId: String): Job? = activeJobs[taskId]

    private suspend fun executeTransfer(
        taskId: String,
        sources: List<FileNode>,
        destinationDirUri: String,
        deleteSourcesAfter: Boolean,
        conflictResolver: ConflictResolver,
        onFinished: (() -> Unit)?
    ) {
        var appliedAction: ConflictAction? = null
        var transferredBytes = 0L
        var lastSampleTime = System.currentTimeMillis()
        var lastSampleBytes = 0L
        var currentSpeed = 0L

        try {
            updateTask(taskId) { it.copy(status = TransferStatus.RUNNING) }

            val expanded = mutableListOf<Pair<FileNode, String>>()
            var totalBytes = 0L
            for (source in sources) {
                coroutineContext.ensureActive()
                val destUri = VfsUri.child(destinationDirUri, source.name)
                if (source.isDirectory) {
                    val destParsed = VfsUri.parse(destUri)
                    val srcParsed = VfsUri.parse(source.uri)
                    if (srcParsed.scheme == destParsed.scheme &&
                        srcParsed.connectionId == destParsed.connectionId &&
                        (destParsed.path == srcParsed.path || destParsed.path.startsWith(srcParsed.path.trimEnd('/') + "/"))
                    ) {
                        throw IOException("Cannot copy/move folder '${source.name}' into itself")
                    }
                    collectEntries(source, destUri, expanded)
                } else {
                    expanded += source to destUri
                    totalBytes += source.size.coerceAtLeast(0L)
                }
            }

            if (totalBytes == 0L) {
                totalBytes = expanded.sumOf { if (it.first.isDirectory) 0L else it.first.size.coerceAtLeast(0L) }
            }

            updateTask(taskId) {
                it.copy(
                    totalItems = expanded.size.coerceAtLeast(sources.size),
                    totalBytes = totalBytes
                )
            }

            val destProvider = vfsRegistry.providerForUri(destinationDirUri)
            var processedCount = 0

            for ((srcNode, rawDestUri) in expanded) {
                coroutineContext.ensureActive()
                val srcProvider = vfsRegistry.providerForUri(srcNode.uri)
                var targetUri = rawDestUri

                updateTask(taskId) {
                    it.copy(currentFile = srcNode.name, processedItems = processedCount)
                }

                if (srcNode.isDirectory) {
                    destProvider.createDirectory(targetUri)
                    processedCount++
                    continue
                }

                if (deleteSourcesAfter && canFastLocalMove(srcNode.uri, targetUri)) {
                    val resolved = resolveConflictIfNeeded(
                        taskId = taskId,
                        srcNode = srcNode,
                        targetUri = targetUri,
                        appliedAction = appliedAction,
                        conflictResolver = conflictResolver,
                        destExists = { destProvider.exists(it) }
                    )
                    appliedAction = resolved.nextAppliedAction
                    when (resolved.action) {
                        ConflictAction.SKIP -> {
                            processedCount++
                            continue
                        }
                        ConflictAction.CANCEL -> throw CancellationException("User cancelled conflict")
                        ConflictAction.OVERWRITE -> {
                            if (destProvider.exists(targetUri)) destProvider.delete(targetUri, recursive = false)
                        }
                        ConflictAction.AUTO_RENAME -> {
                            targetUri = resolved.targetUri
                        }
                    }
                    val localProvider = srcProvider as LocalFileSystemProvider
                    val srcFile = localProvider.resolveFile(srcNode.uri)
                    val dstFile = localProvider.resolveFile(targetUri)
                    dstFile.parentFile?.mkdirs()
                    if (srcFile.renameTo(dstFile)) {
                        transferredBytes += srcNode.size.coerceAtLeast(0L)
                        processedCount++
                        updateTask(taskId) {
                            it.copy(bytesTransferred = transferredBytes, processedItems = processedCount)
                        }
                        continue
                    }
                }

                val resolved = resolveConflictIfNeeded(
                    taskId = taskId,
                    srcNode = srcNode,
                    targetUri = targetUri,
                    appliedAction = appliedAction,
                    conflictResolver = conflictResolver,
                    destExists = { destProvider.exists(it) }
                )
                appliedAction = resolved.nextAppliedAction
                when (resolved.action) {
                    ConflictAction.SKIP -> {
                        processedCount++
                        continue
                    }
                    ConflictAction.CANCEL -> throw CancellationException("User cancelled conflict")
                    ConflictAction.OVERWRITE -> Unit
                    ConflictAction.AUTO_RENAME -> targetUri = resolved.targetUri
                }

                val buffer = ByteArray(64 * 1024)
                srcProvider.openInputStream(srcNode.uri).use { input ->
                    destProvider.openOutputStream(targetUri, append = false).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            transferredBytes += read
                            val now = System.currentTimeMillis()
                            val dt = now - lastSampleTime
                            if (dt >= 250L) {
                                currentSpeed = ((transferredBytes - lastSampleBytes).coerceAtLeast(0L) * 1000L) / dt
                                lastSampleTime = now
                                lastSampleBytes = transferredBytes
                                updateTask(taskId) {
                                    it.copy(
                                        bytesTransferred = transferredBytes,
                                        speedBytesPerSec = currentSpeed
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                processedCount++
                updateTask(taskId) {
                    it.copy(
                        bytesTransferred = transferredBytes,
                        processedItems = processedCount
                    )
                }
            }

            if (deleteSourcesAfter) {
                for (source in sources) {
                    coroutineContext.ensureActive()
                    val srcProvider = vfsRegistry.providerForUri(source.uri)
                    if (srcProvider.exists(source.uri)) {
                        srcProvider.delete(source.uri, recursive = true)
                    }
                }
            }

            updateTask(taskId) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    processedItems = it.totalItems,
                    bytesTransferred = maxOf(it.totalBytes, transferredBytes),
                    currentFile = "",
                    speedBytesPerSec = 0L
                )
            }
            onFinished?.invoke()
        } catch (_: CancellationException) {
            updateTask(taskId) {
                it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0L)
            }
        } catch (e: Throwable) {
            updateTask(taskId) {
                it.copy(
                    status = TransferStatus.FAILED,
                    errorMessage = e.message ?: e.javaClass.simpleName,
                    speedBytesPerSec = 0L
                )
            }
        } finally {
            activeJobs.remove(taskId)
        }
    }

    private suspend fun collectEntries(
        dirNode: FileNode,
        destDirUri: String,
        out: MutableList<Pair<FileNode, String>>
    ) {
        coroutineContext.ensureActive()
        out += dirNode to destDirUri
        val provider = vfsRegistry.providerForUri(dirNode.uri)
        val children = provider.list(dirNode.uri)
        for (child in children) {
            val childDest = VfsUri.child(destDirUri, child.name)
            if (child.isDirectory) {
                collectEntries(child, childDest, out)
            } else {
                out += child to childDest
            }
        }
    }

    private fun canFastLocalMove(srcUri: String, dstUri: String): Boolean {
        val src = VfsUri.parse(srcUri)
        val dst = VfsUri.parse(dstUri)
        return src.scheme == FileScheme.LOCAL && dst.scheme == FileScheme.LOCAL
    }

    private data class ConflictResolutionResult(
        val action: ConflictAction,
        val targetUri: String,
        val nextAppliedAction: ConflictAction?
    )

    private suspend fun resolveConflictIfNeeded(
        taskId: String,
        srcNode: FileNode,
        targetUri: String,
        appliedAction: ConflictAction?,
        conflictResolver: ConflictResolver,
        destExists: suspend (String) -> Boolean
    ): ConflictResolutionResult {
        if (!destExists(targetUri)) {
            return ConflictResolutionResult(ConflictAction.OVERWRITE, targetUri, appliedAction)
        }
        val decision = if (appliedAction != null) {
            ConflictDecision(appliedAction, applyToAll = true)
        } else {
            conflictResolver.resolve(
                ConflictRequest(
                    taskId = taskId,
                    fileName = srcNode.name,
                    sourceUri = srcNode.uri,
                    destinationUri = targetUri
                )
            )
        }
        val nextApplied = if (decision.applyToAll) decision.action else appliedAction
        val finalTarget = if (decision.action == ConflictAction.AUTO_RENAME) {
            generateUniqueUri(targetUri, destExists)
        } else {
            targetUri
        }
        return ConflictResolutionResult(decision.action, finalTarget, nextApplied)
    }

    private suspend fun generateUniqueUri(
        originalUri: String,
        exists: suspend (String) -> Boolean
    ): String {
        val originalName = VfsUri.name(originalUri)
        val dot = originalName.lastIndexOf('.')
        val base = if (dot > 0) originalName.substring(0, dot) else originalName
        val ext = if (dot > 0) originalName.substring(dot) else ""
        var index = 1
        while (index < 10_000) {
            val candidateUri = VfsUri.replaceName(originalUri, "$base ($index)$ext")
            if (!exists(candidateUri)) return candidateUri
            index++
        }
        throw IOException("Could not generate unique name for $originalName")
    }

    private fun addTask(task: TransferTask) {
        _tasks.update { listOf(task) + it }
    }

    private fun updateTask(taskId: String, transform: (TransferTask) -> TransferTask) {
        _tasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }
}
