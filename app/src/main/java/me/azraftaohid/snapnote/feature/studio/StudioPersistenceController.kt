package me.azraftaohid.snapnote.feature.studio

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SettingsRepository
import java.util.UUID

internal class StudioPersistenceController(
    private val keySnapId: String?,
    private val savedStateHandle: SavedStateHandle,
    private val settingsRepository: SettingsRepository,
    private val draftWriteQueue: StudioDraftWriteQueue,
    private val mediaCoordinator: StudioMediaCoordinator,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    initialDraftId: String,
) {
    // All mutable session fields below are strictly read and written on the Main thread.
    private var activeDraftId: String = initialDraftId
    private var currentDraftBaseFile: String? = null
    private var currentSavedRenderFile: String? = null
    private var lastSavedAutoStampTimestamp: Boolean? = null
    private var draftDeletedAfterSave: Boolean = false
    private var needsCreateDraftFromSnap: Boolean = false
    private var isSessionActive: Boolean = true

    private var autosaveJob: Job? = null
    private var saveJob: Job? = null
    private var shareJob: Job? = null
    private var hasPendingAutosave: Boolean = false

    fun start() {
        draftWriteQueue.start()
        viewModelScope.launch {
            draftWriteQueue.persistFailures.collect {
                if (isSessionActive) {
                    uiState.update { it.copy(snackbarEvent = StudioSnackbarEvent.DRAFT_SAVE_FAILED) }
                }
            }
        }
    }

    suspend fun loadInitialSession(onSessionApplied: (InitializedSessionState) -> Unit) {
        val wasInitialized = savedStateHandle.get<Boolean>(StudioViewModel.KEY_INITIALIZED) ?: false
        val savedSnapId = savedStateHandle.get<String>(StudioViewModel.KEY_SAVED_SNAP_ID) ?: keySnapId
        val settings = settingsRepository.settings.first()

        when (val payload = mediaCoordinator.loadInitialPayload(activeDraftId, savedSnapId)) {
            is LoadedSessionPayload.LoadedDraft -> {
                currentDraftBaseFile = payload.draft.baseFile
                currentSavedRenderFile = payload.existingSnap?.renderFile
                draftDeletedAfterSave = false
                needsCreateDraftFromSnap = false
                val initialized =
                    buildLoadedDraftSessionState(
                        currentState = uiState.value,
                        draft = payload.draft,
                        existingSnap = payload.existingSnap,
                        bitmap = payload.bitmap,
                        formattedStamp = payload.formattedStamp,
                        settings = settings,
                        wasInitialized = wasInitialized,
                        savedStateHandle = savedStateHandle,
                    )
                onSessionApplied(initialized)
            }

            is LoadedSessionPayload.LoadedSnap -> {
                draftDeletedAfterSave = true
                needsCreateDraftFromSnap = false
                currentSavedRenderFile = payload.snap.renderFile
                val initialized =
                    buildLoadedSnapSessionState(
                        currentState = uiState.value,
                        activeDraftId = activeDraftId,
                        snap = payload.snap,
                        bitmap = payload.bitmap,
                        formattedStamp = payload.formattedStamp,
                        settings = settings,
                        wasInitialized = wasInitialized,
                        savedStateHandle = savedStateHandle,
                    )
                onSessionApplied(initialized)
            }

            LoadedSessionPayload.LoadFailure -> {
                uiState.update {
                    it.copy(
                        isLoading = false,
                        snackbarEvent = StudioSnackbarEvent.LOAD_FAILED,
                        pendingNavigation = StudioNavigationEvent.POP_BACK,
                    )
                }
            }
        }
    }

    fun launchSave(commitActiveText: () -> Unit) {
        val current = uiState.value
        if (current.isSaving || current.isLoading) return
        val baseBitmap = current.baseBitmap ?: return

        if (current.activeEditingTextId != null) {
            commitActiveText()
        }

        val snapshotState = uiState.value
        val capturedDraftId = activeDraftId
        val capturedDraftBaseFile = currentDraftBaseFile
        val docToSave = snapshotState.doc.normalizedForDirtyCheck()
        val stampText = snapshotState.visibleStampText
        val capturedAutoStamp = snapshotState.settings.autoStampTimestamp
        val isNewSnap = snapshotState.savedSnapId == null
        val existingSnapId = snapshotState.savedSnapId
        val createdAtMillis = snapshotState.createdAtMillis

        autosaveJob?.cancel()
        autosaveJob = null
        hasPendingAutosave = false

        uiState.update {
            it.copy(
                isSaving = true,
                activeEditingTextId = null,
                savedBannerVisible = false,
            )
        }

        saveJob =
            viewModelScope.launch {
                try {
                    val saveResult =
                        withContext(ioDispatcher) {
                            mediaCoordinator.renderAndPersistSnap(
                                baseBitmap = baseBitmap,
                                doc = docToSave,
                                stampText = stampText,
                                existingSnapId = existingSnapId,
                                draftBaseFile = capturedDraftBaseFile,
                                createdAtMillis = createdAtMillis,
                            )
                        }

                    if (!isSessionActive || capturedDraftId != activeDraftId) return@launch

                    when (saveResult) {
                        is AppResult.Success -> {
                            val savedSnap = saveResult.value
                            currentSavedRenderFile = savedSnap.renderFile
                            lastSavedAutoStampTimestamp = capturedAutoStamp
                            currentDraftBaseFile = null
                            draftDeletedAfterSave = true
                            needsCreateDraftFromSnap = false
                            savedStateHandle[StudioViewModel.KEY_SAVED_SNAP_ID] = savedSnap.id
                            draftWriteQueue.enqueueDeleteAndAwait(capturedDraftId)

                            val saveConfirmation = mediaCoordinator.exportToGallery(savedSnap)
                            if (!isSessionActive || capturedDraftId != activeDraftId) return@launch

                            uiState.update { state ->
                                state.copy(
                                    isSaving = false,
                                    savedSnapId = savedSnap.id,
                                    lastSavedDoc = docToSave,
                                    savedBannerVisible = true,
                                    saveConfirmation = saveConfirmation,
                                    pendingSnapSavedNotification = isNewSnap,
                                )
                            }
                        }

                        is AppResult.Error -> {
                            uiState.update { state ->
                                state.copy(
                                    isSaving = false,
                                    snackbarEvent = StudioSnackbarEvent.SAVE_FAILED,
                                )
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (isSessionActive && capturedDraftId == activeDraftId) {
                        uiState.update { state ->
                            state.copy(
                                isSaving = false,
                                snackbarEvent = StudioSnackbarEvent.SAVE_FAILED,
                            )
                        }
                    }
                }
            }
    }

    fun launchShare(commitActiveText: () -> Unit) {
        val current = uiState.value
        if (current.isSaving || current.isSharing || current.isLoading) return
        val baseBitmap = current.baseBitmap ?: return

        if (current.activeEditingTextId != null) {
            commitActiveText()
        }

        val snapshotState = uiState.value
        val capturedDraftId = activeDraftId
        val docToShare = snapshotState.doc.normalizedForDirtyCheck()
        val stampText = snapshotState.visibleStampText
        val savedRenderFile = currentSavedRenderFile
        val canReuseSavedRender =
            !snapshotState.isDirty &&
                snapshotState.savedSnapId != null &&
                savedRenderFile != null &&
                lastSavedAutoStampTimestamp == snapshotState.settings.autoStampTimestamp

        uiState.update { it.copy(isSharing = true) }
        shareJob =
            viewModelScope.launch {
                try {
                    val (sharedFile, caption) =
                        withContext(ioDispatcher) {
                            mediaCoordinator.prepareShareFile(
                                baseBitmap = baseBitmap,
                                docToShare = docToShare,
                                stampText = stampText,
                                savedRenderFile = savedRenderFile,
                                canReuseSavedRender = canReuseSavedRender,
                            )
                        }

                    if (!isSessionActive || capturedDraftId != activeDraftId) return@launch
                    uiState.update { state ->
                        state.copy(
                            isSharing = false,
                            pendingShareRequest =
                                StudioShareRequest(
                                    filePath = sharedFile.path,
                                    caption = caption,
                                ),
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (isSessionActive && capturedDraftId == activeDraftId) {
                        uiState.update {
                            it.copy(
                                isSharing = false,
                                snackbarEvent = StudioSnackbarEvent.SHARE_FAILED,
                            )
                        }
                    }
                }
            }
    }

    fun flushOnStop() {
        if (!hasPendingAutosave) return
        val state = uiState.value
        if (state.isLoading || state.isSaving || state.pendingNavigation != null) return

        autosaveJob?.cancel()
        autosaveJob = null
        hasPendingAutosave = false

        val snapshotDoc = state.doc.normalizedForDirtyCheck()
        val draftIdToSave = activeDraftId
        val savedSnapId = state.savedSnapId
        val createFromSnap = needsCreateDraftFromSnap
        needsCreateDraftFromSnap = false

        draftWriteQueue.enqueuePersist(
            draftId = draftIdToSave,
            savedSnapId = savedSnapId,
            createFromSnapIfMissing = createFromSnap,
            doc = snapshotDoc,
        )
    }

    fun scheduleAutosave() {
        val state = uiState.value
        if (state.isLoading || state.isSaving) return
        ensureActiveDraftIdForEdit()
        hasPendingAutosave = true
        autosaveJob?.cancel()
        autosaveJob =
            viewModelScope.launch {
                delay(StudioViewModel.AUTOSAVE_DEBOUNCE_MS)
                val latest = uiState.value
                if (!isSessionActive || latest.isSaving || latest.pendingNavigation != null) {
                    return@launch
                }
                hasPendingAutosave = false
                val snapshotDoc = latest.doc.normalizedForDirtyCheck()
                val draftIdToSave = activeDraftId
                val savedSnapId = latest.savedSnapId
                val createFromSnap = needsCreateDraftFromSnap
                needsCreateDraftFromSnap = false
                draftWriteQueue.enqueuePersist(
                    draftId = draftIdToSave,
                    savedSnapId = savedSnapId,
                    createFromSnapIfMissing = createFromSnap,
                    doc = snapshotDoc,
                )
            }
    }

    fun cleanupUnusedDraftIfNeeded() {
        autosaveJob?.cancel()
        autosaveJob = null
        hasPendingAutosave = false
        val draftIdToDelete = activeDraftId
        if (!draftDeletedAfterSave) {
            draftDeletedAfterSave = true
            needsCreateDraftFromSnap = false
            draftWriteQueue.enqueueDelete(draftIdToDelete)
        }
    }

    fun close() {
        isSessionActive = false
        autosaveJob?.cancel()
        saveJob?.cancel()
        shareJob?.cancel()
        draftWriteQueue.close()
    }

    private fun ensureActiveDraftIdForEdit() {
        if (!draftDeletedAfterSave) return
        val newDraftId = UUID.randomUUID().toString()
        activeDraftId = newDraftId
        currentDraftBaseFile = null
        draftDeletedAfterSave = false
        needsCreateDraftFromSnap = true
        savedStateHandle[StudioViewModel.KEY_DRAFT_ID] = newDraftId
        uiState.update { it.copy(draftId = newDraftId) }
    }
}
