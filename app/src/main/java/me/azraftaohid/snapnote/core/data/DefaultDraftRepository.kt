package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.database.DraftDao
import me.azraftaohid.snapnote.core.database.DraftEntity
import me.azraftaohid.snapnote.core.database.DraftStrokeEntity
import me.azraftaohid.snapnote.core.database.DraftTextOverlayEntity
import me.azraftaohid.snapnote.core.database.DraftWithAnnotations
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import me.azraftaohid.snapnote.core.storage.StrokeCodec
import me.azraftaohid.snapnote.core.storage.StrokeSimplifier
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultDraftRepository
    @Inject
    constructor(
        private val draftDao: DraftDao,
        private val fileStore: SnapFileStore,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : DraftRepository {
        private val writeMutex = Mutex()

        override suspend fun createDraft(
            baseFileWriter: (OutputStream) -> Unit,
            width: Int,
            height: Int,
            createdAtMillis: Long?,
            snapId: String?,
            initialAnnotations: AnnotationDoc,
        ): AppResult<Draft> =
            withContext(ioDispatcher) {
                runAppCatching {
                    writeMutex.withLock {
                        val now = clock.nowMillis()
                        val draftId = UUID.randomUUID().toString()
                        val baseFile = fileStore.newDraftFileName()
                        try {
                            fileStore.writeDraftFile(baseFile, baseFileWriter)
                            val draft =
                                persistNewDraft(
                                    draftId = draftId,
                                    snapId = snapId,
                                    baseFile = baseFile,
                                    createdAtMillis = createdAtMillis ?: now,
                                    updatedAtMillis = now,
                                    width = width,
                                    height = height,
                                    initialAnnotations = initialAnnotations,
                                )
                            ensureActive()
                            draft
                        } catch (t: Throwable) {
                            withContext(NonCancellable) {
                                runCatching { draftDao.deleteDraftById(draftId) }
                                fileStore.deleteDraftFile(baseFile)
                            }
                            throw t
                        }
                    }
                }
            }

        override suspend fun createDraftFromSnap(
            snap: Snap,
            draftId: String?,
            initialAnnotations: AnnotationDoc,
        ): AppResult<Draft> =
            withContext(ioDispatcher) {
                runAppCatching {
                    writeMutex.withLock {
                        val now = clock.nowMillis()
                        val resolvedDraftId = draftId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                        val baseFile = fileStore.newDraftFileName()
                        try {
                            fileStore.copySnapToDraft(
                                snapRelativeName = snap.baseFile,
                                draftRelativeName = baseFile,
                            )
                            val draft =
                                persistNewDraft(
                                    draftId = resolvedDraftId,
                                    snapId = snap.id,
                                    baseFile = baseFile,
                                    createdAtMillis = snap.createdAtMillis,
                                    updatedAtMillis = now,
                                    width = snap.width,
                                    height = snap.height,
                                    initialAnnotations = initialAnnotations,
                                )
                            ensureActive()
                            draft
                        } catch (t: Throwable) {
                            withContext(NonCancellable) {
                                runCatching { draftDao.deleteDraftById(resolvedDraftId) }
                                fileStore.deleteDraftFile(baseFile)
                            }
                            throw t
                        }
                    }
                }
            }

        override suspend fun getDraft(draftId: String): AppResult<Draft?> =
            withContext(ioDispatcher) {
                runAppCatching {
                    draftDao.getDraftWithAnnotations(draftId)?.toDomain()
                }
            }

        override suspend fun autosaveAnnotations(
            draftId: String,
            annotations: AnnotationDoc,
        ): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    writeMutex.withLock {
                        val now = clock.nowMillis()
                        val simplifiedStrokes =
                            annotations.strokes.map { stroke ->
                                stroke.copy(points = StrokeSimplifier.simplify(stroke.points))
                            }
                        val overlayEntities = annotations.textOverlays.toDraftOverlayEntities(draftId)
                        val strokeEntities = simplifiedStrokes.toDraftStrokeEntities(draftId)
                        draftDao.updateDraftAnnotations(
                            draftId = draftId,
                            updatedAtMillis = now,
                            overlays = overlayEntities,
                            strokes = strokeEntities,
                        )
                        Unit
                    }
                }
            }

        override suspend fun deleteDraft(draftId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    writeMutex.withLock {
                        val entity = draftDao.getDraftEntity(draftId) ?: return@withLock
                        draftDao.deleteDraftById(draftId)
                        fileStore.deleteDraftFile(entity.baseFile)
                    }
                }
            }

        override suspend fun sweepAbandonedDrafts(maxAgeMillis: Long): AppResult<Int> =
            withContext(ioDispatcher) {
                runAppCatching {
                    writeMutex.withLock {
                        val cutoffMillis = clock.nowMillis() - maxAgeMillis
                        val expiredDrafts = draftDao.getDraftsOlderThan(cutoffMillis)
                        var deletedCount = 0
                        for (draft in expiredDrafts) {
                            draftDao.deleteDraftById(draft.id)
                            fileStore.deleteDraftFile(draft.baseFile)
                            deletedCount++
                        }

                        val referencedFiles = draftDao.getAllReferencedDraftFiles().toSet()
                        for (fileName in fileStore.listDraftFiles()) {
                            if (fileName !in referencedFiles) {
                                val file = fileStore.resolveDraftFile(fileName)
                                if (file.lastModified() < cutoffMillis) {
                                    fileStore.deleteDraftFile(fileName)
                                }
                            }
                        }
                        fileStore.purgeExpiredTempFiles(cutoffMillis)
                        deletedCount
                    }
                }
            }

        private suspend fun persistNewDraft(
            draftId: String,
            snapId: String?,
            baseFile: String,
            createdAtMillis: Long,
            updatedAtMillis: Long,
            width: Int,
            height: Int,
            initialAnnotations: AnnotationDoc,
        ): Draft {
            val simplifiedStrokes =
                initialAnnotations.strokes.map { stroke ->
                    stroke.copy(points = StrokeSimplifier.simplify(stroke.points))
                }
            val draftEntity =
                DraftEntity(
                    id = draftId,
                    snapId = snapId,
                    baseFile = baseFile,
                    createdAtMillis = createdAtMillis,
                    updatedAtMillis = updatedAtMillis,
                    width = width,
                    height = height,
                )
            draftDao.upsertDraftWithAnnotations(
                draft = draftEntity,
                overlays = initialAnnotations.textOverlays.toDraftOverlayEntities(draftId),
                strokes = simplifiedStrokes.toDraftStrokeEntities(draftId),
            )
            return Draft(
                id = draftId,
                snapId = snapId,
                baseFile = baseFile,
                createdAtMillis = createdAtMillis,
                updatedAtMillis = updatedAtMillis,
                width = width,
                height = height,
                annotations =
                    AnnotationDoc(
                        textOverlays = initialAnnotations.textOverlays,
                        strokes = simplifiedStrokes,
                    ),
            )
        }
    }

private const val DRAFT_ROW_ID_DELIMITER = "::"
private const val UUID_LENGTH = 36

private fun encodeDraftRowId(domainId: String): String = "${UUID.randomUUID()}$DRAFT_ROW_ID_DELIMITER$domainId"

private fun decodeDraftRowId(rowId: String): String {
    val delimiterIndex = rowId.indexOf(DRAFT_ROW_ID_DELIMITER)
    return if (delimiterIndex == UUID_LENGTH) {
        rowId.substring(delimiterIndex + DRAFT_ROW_ID_DELIMITER.length)
    } else {
        rowId
    }
}

private fun List<TextOverlayItem>.toDraftOverlayEntities(draftId: String): List<DraftTextOverlayEntity> =
    mapIndexed { idx, item ->
        DraftTextOverlayEntity(
            id = encodeDraftRowId(item.id),
            draftId = draftId,
            orderIndex = idx,
            text = item.text,
            normalizedX = item.normalizedX,
            normalizedY = item.normalizedY,
            colorArgb = item.colorArgb,
            fontSizeSp = item.fontSizeSp,
            bgStyle = item.bgStyle.name,
            fontOption = item.fontOption.name,
        )
    }

private fun List<SketchStroke>.toDraftStrokeEntities(draftId: String): List<DraftStrokeEntity> =
    mapIndexed { idx, stroke ->
        DraftStrokeEntity(
            id = encodeDraftRowId(stroke.id),
            draftId = draftId,
            orderIndex = idx,
            pointsBlob = StrokeCodec.encode(stroke.points),
            colorArgb = stroke.colorArgb,
            strokeWidthDp = stroke.strokeWidthDp,
            brushType = stroke.brushType.name,
        )
    }

private fun DraftWithAnnotations.toDomain(): Draft =
    Draft(
        id = draft.id,
        snapId = draft.snapId,
        baseFile = draft.baseFile,
        createdAtMillis = draft.createdAtMillis,
        updatedAtMillis = draft.updatedAtMillis,
        width = draft.width,
        height = draft.height,
        annotations =
            AnnotationDoc(
                textOverlays =
                    textOverlays
                        .sortedBy { it.orderIndex }
                        .map { overlay ->
                            TextOverlayItem(
                                id = decodeDraftRowId(overlay.id),
                                text = overlay.text,
                                normalizedX = overlay.normalizedX,
                                normalizedY = overlay.normalizedY,
                                colorArgb = overlay.colorArgb,
                                fontSizeSp = overlay.fontSizeSp,
                                bgStyle =
                                    runCatching { TextBgStyle.valueOf(overlay.bgStyle) }
                                        .getOrDefault(TextBgStyle.TRANSLUCENT_PILL),
                                fontOption =
                                    runCatching { TextFontOption.valueOf(overlay.fontOption) }
                                        .getOrDefault(TextFontOption.DISPLAY_GROTESK),
                            )
                        },
                strokes =
                    strokes
                        .sortedBy { it.orderIndex }
                        .map { stroke ->
                            SketchStroke(
                                id = decodeDraftRowId(stroke.id),
                                points = StrokeCodec.decode(stroke.pointsBlob),
                                colorArgb = stroke.colorArgb,
                                strokeWidthDp = stroke.strokeWidthDp,
                                brushType =
                                    runCatching { BrushType.valueOf(stroke.brushType) }
                                        .getOrDefault(BrushType.INK_PEN),
                            )
                        },
            ),
    )
