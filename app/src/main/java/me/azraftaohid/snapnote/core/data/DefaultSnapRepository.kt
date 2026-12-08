package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.database.SnapDao
import me.azraftaohid.snapnote.core.database.SnapEntity
import me.azraftaohid.snapnote.core.database.SnapWithAnnotations
import me.azraftaohid.snapnote.core.database.StrokeEntity
import me.azraftaohid.snapnote.core.database.TextOverlayEntity
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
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
class DefaultSnapRepository
    @Inject
    constructor(
        private val snapDao: SnapDao,
        private val fileStore: SnapFileStore,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val storageLock: SnapStorageLock = SnapStorageLock(),
    ) : SnapRepository {
        override val snaps: Flow<List<Snap>> =
            snapDao.observeActiveSnaps().map { rows ->
                rows.map { it.toDomain() }
            }

        override suspend fun getSnap(snapId: String): AppResult<Snap?> =
            withContext(ioDispatcher) {
                runAppCatching {
                    snapDao.getSnapWithAnnotations(snapId)?.toDomain()
                }
            }

        override suspend fun saveSnap(
            snapId: String?,
            baseFileWriter: ((OutputStream) -> Unit)?,
            existingBaseFile: String?,
            renderFileWriter: (OutputStream) -> Unit,
            width: Int,
            height: Int,
            caption: String,
            annotations: AnnotationDoc,
            galleryUri: String?,
            createdAtMillis: Long?,
        ): AppResult<Snap> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        val now = clock.nowMillis()
                        val existing = snapId?.let { snapDao.getSnapEntity(it) }
                        val resolvedId = existing?.id ?: snapId ?: UUID.randomUUID().toString()
                        val resolvedCreatedAt = existing?.createdAtMillis ?: createdAtMillis ?: now

                        var newlyCreatedBaseFile: String? = null
                        val resolvedBaseFile =
                            resolveBaseFile(
                                existing = existing,
                                existingBaseFile = existingBaseFile,
                                baseFileWriter = baseFileWriter,
                                onNewBaseFileWritten = { newlyCreatedBaseFile = it },
                            )

                        val newRenderFile = fileStore.newSnapFileName()
                        try {
                            fileStore.writeSnapFile(newRenderFile, renderFileWriter)

                            val nonEmptyOverlays = annotations.textOverlays.filter { it.text.isNotBlank() }
                            val simplifiedStrokes =
                                annotations.strokes.map { stroke ->
                                    stroke.copy(points = StrokeSimplifier.simplify(stroke.points))
                                }

                            val snapEntity =
                                SnapEntity(
                                    id = resolvedId,
                                    baseFile = resolvedBaseFile,
                                    renderFile = newRenderFile,
                                    createdAtMillis = resolvedCreatedAt,
                                    updatedAtMillis = now,
                                    galleryUri = galleryUri ?: existing?.galleryUri,
                                    width = width,
                                    height = height,
                                    caption = caption,
                                    pendingDeleteAtMillis = null,
                                )

                            val overlayEntities =
                                nonEmptyOverlays.mapIndexed { idx, item ->
                                    TextOverlayEntity(
                                        id = item.id,
                                        snapId = resolvedId,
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

                            val strokeEntities =
                                simplifiedStrokes.mapIndexed { idx, stroke ->
                                    StrokeEntity(
                                        id = stroke.id,
                                        snapId = resolvedId,
                                        orderIndex = idx,
                                        pointsBlob = StrokeCodec.encode(stroke.points),
                                        colorArgb = stroke.colorArgb,
                                        strokeWidthDp = stroke.strokeWidthDp,
                                        brushType = stroke.brushType.name,
                                    )
                                }

                            snapDao.upsertSnapWithAnnotations(
                                snap = snapEntity,
                                overlays = overlayEntities,
                                strokes = strokeEntities,
                            )

                            val oldRenderFile = existing?.renderFile
                            if (oldRenderFile != null && oldRenderFile != newRenderFile) {
                                fileStore.deleteSnapFile(oldRenderFile)
                            }
                            val oldBaseFile = existing?.baseFile
                            if (oldBaseFile != null && oldBaseFile != resolvedBaseFile) {
                                fileStore.deleteSnapFile(oldBaseFile)
                            }

                            Snap(
                                id = resolvedId,
                                baseFile = resolvedBaseFile,
                                renderFile = newRenderFile,
                                createdAtMillis = resolvedCreatedAt,
                                updatedAtMillis = now,
                                galleryUri = snapEntity.galleryUri,
                                width = width,
                                height = height,
                                caption = caption,
                                annotations =
                                    AnnotationDoc(
                                        textOverlays = nonEmptyOverlays,
                                        strokes = simplifiedStrokes,
                                    ),
                            )
                        } catch (t: Throwable) {
                            fileStore.deleteSnapFile(newRenderFile)
                            newlyCreatedBaseFile?.let { fileStore.deleteSnapFile(it) }
                            throw t
                        }
                    }
                }
            }

        override suspend fun updateGalleryUri(
            snapId: String,
            galleryUri: String,
        ): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        snapDao.updateGalleryUri(snapId = snapId, galleryUri = galleryUri)
                    }
                }
            }

        override suspend fun markPendingDelete(snapId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        snapDao.markPendingDelete(snapId = snapId, deletedAtMillis = clock.nowMillis())
                    }
                }
            }

        override suspend fun undoPendingDelete(snapId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        snapDao.clearPendingDelete(snapId = snapId)
                    }
                }
            }

        override suspend fun finalizePendingDelete(snapId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        val entity = snapDao.getSnapEntity(snapId) ?: return@withLock
                        if (entity.pendingDeleteAtMillis == null) return@withLock
                        snapDao.deleteSnapById(snapId)
                        fileStore.deleteSnapFile(entity.renderFile)
                        fileStore.deleteSnapFile(entity.baseFile)
                    }
                }
            }

        override suspend fun deleteSnapImmediately(snapId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        val entity = snapDao.getSnapEntity(snapId) ?: return@withLock
                        snapDao.deleteSnapById(snapId)
                        fileStore.deleteSnapFile(entity.renderFile)
                        fileStore.deleteSnapFile(entity.baseFile)
                    }
                }
            }

        override suspend fun clearAllSnaps(): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        snapDao.deleteAllSnaps()
                        fileStore.listSnapFiles().forEach { fileName ->
                            fileStore.deleteSnapFile(fileName)
                        }
                    }
                }
            }

        override suspend fun runStartupMaintenance(): AppResult<Unit> =
            withContext(ioDispatcher) {
                runAppCatching {
                    storageLock.withLock {
                        val pendingDeletes = snapDao.getPendingDeleteSnaps()
                        for (entity in pendingDeletes) {
                            snapDao.deleteSnapById(entity.id)
                            fileStore.deleteSnapFile(entity.renderFile)
                            fileStore.deleteSnapFile(entity.baseFile)
                        }

                        val referenced = snapDao.getAllReferencedFiles().toSet()
                        val diskFiles = fileStore.listSnapFiles()
                        for (fileName in diskFiles) {
                            if (fileName !in referenced) {
                                fileStore.deleteSnapFile(fileName)
                            }
                        }
                        fileStore.purgeExpiredTempFiles(clock.nowMillis() - DEFAULT_TEMP_FILE_MAX_AGE_MILLIS)
                        Unit
                    }
                }
            }

        private companion object {
            const val DEFAULT_TEMP_FILE_MAX_AGE_MILLIS: Long = 60L * 60L * 1000L
        }

        private fun resolveBaseFile(
            existing: SnapEntity?,
            existingBaseFile: String?,
            baseFileWriter: ((OutputStream) -> Unit)?,
            onNewBaseFileWritten: (String) -> Unit,
        ): String {
            // If a backup restored a snap with the same UUID, reusing existing.baseFile is
            // intentional: matching UUIDs identify the same original snap and base images are immutable.
            if (existing != null && fileStore.resolveSnapFile(existing.baseFile).isFile) {
                return existing.baseFile
            }
            if (existingBaseFile != null) {
                val resolved = fileStore.resolveSnapFile(existingBaseFile)
                require(resolved.isFile) { "Referenced base file does not exist: $existingBaseFile" }
                return existingBaseFile
            }
            requireNotNull(baseFileWriter) { "baseFile is required when saving a snap (no render-as-base fallback)" }
            val newBaseFile = fileStore.newSnapFileName()
            fileStore.writeSnapFile(newBaseFile, baseFileWriter)
            onNewBaseFileWritten(newBaseFile)
            return newBaseFile
        }
    }

internal fun SnapWithAnnotations.toDomain(): Snap =
    Snap(
        id = snap.id,
        baseFile = snap.baseFile,
        renderFile = snap.renderFile,
        createdAtMillis = snap.createdAtMillis,
        updatedAtMillis = snap.updatedAtMillis,
        galleryUri = snap.galleryUri,
        width = snap.width,
        height = snap.height,
        caption = snap.caption,
        annotations =
            AnnotationDoc(
                textOverlays =
                    textOverlays
                        .sortedBy { it.orderIndex }
                        .map { overlay ->
                            TextOverlayItem(
                                id = overlay.id,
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
                                id = stroke.id,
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
