package me.azraftaohid.snapnote.feature.studio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc

internal sealed interface DraftWriteOp {
    data class Persist(
        val draftId: String,
        val savedSnapId: String?,
        val createFromSnapIfMissing: Boolean,
        val doc: AnnotationDoc,
    ) : DraftWriteOp

    data class Delete(
        val draftId: String,
        val ack: CompletableDeferred<Unit>? = null,
    ) : DraftWriteOp
}

internal class StudioDraftWriteQueue(
    private val draftRepository: DraftRepository,
    private val snapRepository: SnapRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val appScope: CoroutineScope,
) {
    private val channel = Channel<DraftWriteOp>(Channel.UNLIMITED)
    private val _persistFailures = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val persistFailures: SharedFlow<Unit> = _persistFailures.asSharedFlow()

    fun start() {
        appScope.launch(ioDispatcher) {
            for (op in channel) {
                processOp(op)
            }
        }
    }

    fun enqueuePersist(
        draftId: String,
        savedSnapId: String?,
        createFromSnapIfMissing: Boolean,
        doc: AnnotationDoc,
    ) {
        channel.trySend(
            DraftWriteOp.Persist(
                draftId = draftId,
                savedSnapId = savedSnapId,
                createFromSnapIfMissing = createFromSnapIfMissing,
                doc = doc,
            ),
        )
    }

    fun enqueueDelete(draftId: String) {
        channel.trySend(DraftWriteOp.Delete(draftId))
    }

    suspend fun enqueueDeleteAndAwait(draftId: String) {
        val deleteAck = CompletableDeferred<Unit>()
        channel.trySend(DraftWriteOp.Delete(draftId, ack = deleteAck))
        deleteAck.await()
    }

    fun close() {
        channel.close()
    }

    private suspend fun processOp(op: DraftWriteOp) {
        when (op) {
            is DraftWriteOp.Persist -> {
                val succeeded =
                    if (op.createFromSnapIfMissing && op.savedSnapId != null) {
                        when (val existingResult = draftRepository.getDraft(op.draftId)) {
                            is AppResult.Error -> false
                            is AppResult.Success -> {
                                if (existingResult.value == null) {
                                    val snap = (snapRepository.getSnap(op.savedSnapId) as? AppResult.Success)?.value
                                    if (snap != null) {
                                        draftRepository.createDraftFromSnap(
                                            snap = snap,
                                            draftId = op.draftId,
                                            initialAnnotations = op.doc,
                                        ) is AppResult.Success
                                    } else {
                                        false
                                    }
                                } else {
                                    autosaveSucceeded(op.draftId, op.doc)
                                }
                            }
                        }
                    } else {
                        autosaveSucceeded(op.draftId, op.doc)
                    }
                if (!succeeded) {
                    _persistFailures.tryEmit(Unit)
                }
            }

            is DraftWriteOp.Delete -> {
                try {
                    draftRepository.deleteDraft(op.draftId)
                } finally {
                    op.ack?.complete(Unit)
                }
            }
        }
    }

    private suspend fun autosaveSucceeded(
        draftId: String,
        doc: AnnotationDoc,
    ): Boolean = draftRepository.autosaveAnnotations(draftId, doc) is AppResult.Success
}
