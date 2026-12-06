package me.azraftaohid.snapnote.feature.studio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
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
                if (op.createFromSnapIfMissing && op.savedSnapId != null) {
                    val existing = (draftRepository.getDraft(op.draftId) as? AppResult.Success)?.value
                    if (existing == null) {
                        val snap = (snapRepository.getSnap(op.savedSnapId) as? AppResult.Success)?.value
                        if (snap != null) {
                            draftRepository.createDraftFromSnap(
                                snap = snap,
                                draftId = op.draftId,
                                initialAnnotations = op.doc,
                            )
                        }
                    } else {
                        draftRepository.autosaveAnnotations(op.draftId, op.doc)
                    }
                } else {
                    draftRepository.autosaveAnnotations(op.draftId, op.doc)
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
}
