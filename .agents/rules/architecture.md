---
trigger: model_decision
description: "Load when creating, moving, or editing SnapNote Kotlin packages, ViewModels, UI state, Navigation 3 keys/entries, Hilt modules, Room entities/DAOs, DataStore, repositories, or anything affecting rotation, process death, drafts, undo, or unsaved-edit handling."
---
# Architecture Rules (`me.azraftaohid.snapnote`)

## Package Boundaries
| Package | Contains | May depend on |
| :--- | :--- | :--- |
| `core.model` | Pure Kotlin data/enums: `Snap`, `AnnotationDoc`, `TextOverlay`, `Stroke`, `Settings` | nothing (no `android.*`, no Compose) |
| `core.common` | Dispatcher qualifiers, `Clock`, `AppResult` | `core.model` |
| `core.database` / `core.datastore` | Room db, entities, DAOs / Preferences DataStore + mappers | `core.model`, `core.common` |
| `core.storage` | `SnapFileStore` (relative UUID files, atomic writes) | `core.common` |
| `core.media` / `core.rendering` | Decoder, EXIF, MediaStore, share / `AnnotationRenderer` (`android.graphics` only) | `core.model`, `core.common`, `core.storage` |
| `core.data` | Repositories (`SnapRepository`, `DraftRepository`, `SettingsRepository`) behind interfaces | non-UI `core.*` |
| `core.designsystem` | Theme, fonts, `@StringRes` label mappers, shared Compose components | `core.model` |
| `feature.{camera,studio,captures,settings}` | `XRoute`, `XScreen`, `XViewModel`, `XUiState` | `core.*` |
| `navigation` | `@Serializable` NavKeys, `NavDisplay` host | `feature.*` |
- DO NOT import one `feature.*` from another; cross-feature flow = NavKey + callback lambdas from the host.
- DO NOT import `androidx.compose.*` in `core.model|common|database|datastore|storage|media|rendering|data`
  (enforced by `ArchitectureBoundaryTest`). `TextFontOption → FontFamily` mapping lives in `core.designsystem`.
- DO keep every new/edited file ≤ 500 lines; split Route / Screen / components / ViewModel.

## UDF & State
- One `@HiltViewModel` per Nav3 entry exposing one immutable `StateFlow<XUiState>`; mutate a private
  `MutableStateFlow` only via `update {}`. UI collects with `collectAsStateWithLifecycle()`.
- UI sends intents (ViewModel functions); no business logic or repository calls in composables.
- One-off effects (navigate, share, snackbar) are UiState fields acknowledged by an `onXHandled()` intent.
  Never pass `Context`, `Activity`, or callbacks into ViewModels; `@ApplicationContext` only inside `core.*`.
- Every async op on a session captures its key (`draftId`) and drops its result if the key changed (C-3 class).
- Repositories return `AppResult`; no I/O exception may escape `viewModelScope.launch` (C-5 class).

## Hilt
- `@HiltAndroidApp SnapNoteApp`; `@AndroidEntryPoint MainActivity` is the only Activity. No `getInstance()`
  singletons or stateful `object`s.
- Repositories/stores are `@Singleton` and `@Binds` to interfaces so tests replace them via `@TestInstallIn`.
- Inject `@IoDispatcher`, `@DefaultDispatcher`, `@ApplicationScope CoroutineScope` (work outliving a screen).
- Parameterized VMs: `@HiltViewModel(assistedFactory = Factory::class)` + `@AssistedInject constructor(@Assisted key:
  StudioKey, savedStateHandle: SavedStateHandle, …)`, obtained with `hiltViewModel<VM, VM.Factory> { it.create(key) }`.

## Navigation 3
- Keys: `@Serializable data object CameraKey|CapturesKey|SettingsKey : NavKey`,
  `@Serializable data class StudioKey(val draftId: String, val snapId: String?) : NavKey`. IDs only, never Bitmaps.
- Host: `rememberNavBackStack(CameraKey)` + `NavDisplay(entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()))`.
- No `Crossfade` stage enums, no extra Activities, no Intents for in-app screens.

## Persistence
- Room via KSP; `room { schemaDirectory("$projectDir/schemas") }`; schemas committed. Version bump ⇒ `Migration`
  + migration test. Never `fallbackToDestructiveMigration*`.
- Snap rows: relative `<uuid>.jpg` names resolved against `filesDir/snaps/`; `createdAtMillis` immutable; list
  ordered `createdAtMillis DESC`; strokes stored as packed float blobs, decimated before insert.
- Saves: write new file (temp + rename) → `@Transaction` DB update → delete superseded file. Deletes are soft
  (`pendingDeleteAtMillis`), finalized after the undo window or at next app start.
- DataStore: `ReplaceFileCorruptionHandler { emptyPreferences() }` and
  `.catch { if (it is IOException) emit(emptyPreferences()) else throw it }`. Sliders persist on `onValueChangeFinished`.

## Rotation, Process Death, Unsaved Edits
- No `android:screenOrientation`, no `configChanges` overrides; each screen passes an `ActivityScenario.recreate()` test.
- `SavedStateHandle` holds only small keys (`draftId`, tool, editing text id). Bitmaps never enter Bundles.
- Drafts: base JPEG at `filesDir/drafts/<uuid>.jpg` + annotation doc in Room `drafts`, autosaved debounced on
  `@IoDispatcher`, restored on ViewModel init; deleted on Discard or successful Save.
- `isDirty = doc != lastSavedDoc`. Back/Retake while dirty ⇒ dialog (Discard / Keep editing). While `isSaving`,
  Back/Retake/Save/Share are disabled.
- Undo: every user-visible mutation (text commit, move, scale, style, delete, stroke) pushes exactly one snapshot;
  continuous gestures push at gesture start; history capped at 50.
- Style controls with no text in edit mode change only the pending style for the next badge, never `lastOrNull()`.
