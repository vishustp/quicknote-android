# QuickNote Android App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build QuickNote, a fast, offline-first personal Android note app supporting both typing and live on-device voice-to-text dictation in the same editable note.

**Architecture:** Single-module (`app`) MVVM Android project using Kotlin, Jetpack Compose (Material 3), Hilt DI, Room persistence, and a `VoiceTranscriber` interface wrapping Android's `SpeechRecognizer`. Pure business logic (`TranscriptMerger`, ViewModels, error mapping) is decoupled from Android framework callbacks so it runs in fast JVM unit tests.

**Tech Stack:** Kotlin, Gradle Kotlin DSL, Jetpack Compose, Material 3, Navigation Compose, Hilt, Room (KSP), Coroutines/Flow, JUnit4, `kotlinx-coroutines-test`, AndroidX Room Testing.

**Spec:** [2026-12-29-quicknote-android-design.md](file:///c:/Users/Kallol%20Bera/Downloads/Backups/Note%20app/docs/superpowers/specs/2026-12-29-quicknote-android-design.md)

## Global Constraints

- Single Gradle module (`app`) under package `com.example.quicknote`.
- `minSdk = 26` (Android 8.0); `compileSdk = 35`, `targetSdk = 35` (or latest stable installed).
- Offline-first local Room storage; no accounts, no cloud sync, no raw audio recording or storage.
- On API 31+ prefer `SpeechRecognizer.createOnDeviceSpeechRecognizer(context)` when `isOnDeviceRecognitionAvailable(context)` is true; otherwise fall back to `createSpeechRecognizer(context)` with `RecognizerIntent.EXTRA_PREFER_OFFLINE = true`.
- `AndroidManifest.xml` must declare `android.permission.RECORD_AUDIO` and `<queries><intent><action android:name="android.speech.RecognitionService" /></intent></queries>`.
- Auto-save debounce is `500 ms`, with immediate flush on `ON_STOP` and Back navigation.
- Active dictation must stop automatically on `Lifecycle.Event.ON_STOP`.
- Follow system light/dark theme with Material 3 (dynamic colors on Android 12+).

## Review Focus

1. **SQL wildcard characters in search (`%`, `_`):** Searching for literal `%` or `_` must not match unrelated notes — pinned in Task 2 (`NoteDaoTest.searchEscapesWildcards`).
2. **Repeated/padded voice segments & cursor placement:** Final segments with leading/trailing spaces or inserted mid-sentence must not create double spaces or leave the cursor behind the inserted text — pinned in Task 1 (`TranscriptMergerTest.insertSegmentMidTextAndTrimmed`).
3. **Consecutive deletes before Undo:** Deleting note A then note B must undo note B cleanly without restoring A by mistake — pinned in Task 4 (`NotesListViewModelTest.undoRestoresMostRecentlyDeletedNote`).
4. **Clearing an already-saved note:** Opening an existing note (`id != 0L`), erasing both title and body, and flushing must delete the row rather than leaving a blank note in the list (while an unsaved blank draft `id == 0L` is simply discarded) — pinned in Task 5 (`NoteEditorViewModelTest.flushDeletesClearedExistingNote`).
5. **Stale `FinalResult` after stopping dictation:** A `FinalResult` arriving while not actively listening must not restart listening or throw — pinned in Task 5 (`NoteEditorViewModelTest.ignoresRestartWhenStopped`).

---

### Task 1: Project Scaffolding & `TranscriptMerger`

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`
- Create: `app/build.gradle.kts`, `app/proguard-rules.pro`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/example/quicknote/QuickNoteApp.kt`
- Create: `app/src/main/java/com/example/quicknote/data/local/InputMode.kt`
- Create: `app/src/main/java/com/example/quicknote/voice/TranscriptMerger.kt`
- Test: `app/src/test/java/com/example/quicknote/voice/TranscriptMergerTest.kt`

**Interfaces:**
- Produces:
  - `enum class InputMode { TYPED, VOICE, MIXED }`
  - `data class MergeResult(val newBody: String, val newCursorIndex: Int)`
  - `object TranscriptMerger`:
    - `fun insertSegment(currentBody: String, cursorIndex: Int, segment: String): MergeResult`
    - `fun nextInputMode(current: InputMode, hasExistingContent: Boolean, addedVia: InputMode): InputMode`

- [ ] **Step 1: Scaffold the Gradle Android project (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `app/build.gradle.kts`, `AndroidManifest.xml`, `QuickNoteApp.kt`)**
  - Configure Compose, Material 3, Navigation Compose, Hilt + KSP, Room + KSP, Lifecycle Compose, Coroutines, JUnit4, `kotlinx-coroutines-test`, Room testing.
  - Set `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, namespace/applicationId `com.example.quicknote`.
  - In `AndroidManifest.xml`, add `RECORD_AUDIO` permission and `<queries>` entry for `android.speech.RecognitionService`.
  - Annotate `QuickNoteApp : Application()` with `@HiltAndroidApp`.

- [ ] **Step 2: Write failing tests in `app/src/test/java/com/example/quicknote/voice/TranscriptMergerTest.kt`**
  - `insertSegmentIntoEmptyBody()`: `("", 0, "hello world")` -> `MergeResult("hello world", 11)`
  - `insertSegmentAppendsWithSingleSpace()`: `("Hello", 5, "world")` -> `MergeResult("Hello world", 11)`
  - `insertSegmentAfterNewlineDoesNotAddSpace()`: `("Line 1\n", 7, "Line 2")` -> `MergeResult("Line 1\nLine 2", 13)`
  - `insertSegmentAfterSpaceDoesNotDoubleSpace()`: `("Hello ", 6, "world")` -> `MergeResult("Hello world", 11)`
  - `insertSegmentMidTextAndTrimmed()`: `("Hello world", 5, "  there  ")` -> `MergeResult("Hello there world", 11)`
  - `insertBlankSegmentLeavesBodyUnchanged()`: `("Keep", 4, "   ")` -> `MergeResult("Keep", 4)`
  - `nextInputModeTracksTransitions()`:
    - `(TYPED, hasExistingContent = false, VOICE)` -> `VOICE`
    - `(TYPED, hasExistingContent = true, VOICE)` -> `MIXED`
    - `(VOICE, hasExistingContent = true, VOICE)` -> `VOICE`
    - `(MIXED, hasExistingContent = true, TYPED)` -> `MIXED`

- [ ] **Step 3: Run unit test to verify it fails**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.voice.TranscriptMergerTest"`
  - Expected: FAIL (unresolved `TranscriptMerger` / `InputMode`).

- [ ] **Step 4: Implement `InputMode.kt` and `TranscriptMerger.kt`**
  - Clamp `cursorIndex` to `0..currentBody.length`.
  - Trim `segment`; return unchanged `MergeResult(currentBody, clamped)` if blank.
  - Prepend `" "` only when `clamped > 0 && !currentBody[clamped - 1].isWhitespace()`.
  - Append `" "` only when `clamped < currentBody.length && !currentBody[clamped].isWhitespace()`.
  - Advance `newCursorIndex` to the end of the inserted text (before any trailing space added for separation from following text).

- [ ] **Step 5: Run unit test to verify it passes**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.voice.TranscriptMergerTest"`
  - Expected: PASS.

- [ ] **Step 6: Commit**
  - `git add . && git commit -m "chore: scaffold QuickNote app and add TranscriptMerger"` (if git is initialized).

---

### Task 2: Local Persistence Layer (Room + Repository + Hilt)

**Files:**
- Create: `app/src/main/java/com/example/quicknote/data/local/NoteEntity.kt`
- Create: `app/src/main/java/com/example/quicknote/data/local/InputModeConverter.kt`
- Create: `app/src/main/java/com/example/quicknote/data/local/NoteDao.kt`
- Create: `app/src/main/java/com/example/quicknote/data/local/AppDatabase.kt`
- Create: `app/src/main/java/com/example/quicknote/data/repository/NoteRepository.kt`
- Create: `app/src/main/java/com/example/quicknote/data/repository/RoomNoteRepository.kt`
- Create: `app/src/main/java/com/example/quicknote/di/AppModule.kt`
- Test: `app/src/androidTest/java/com/example/quicknote/data/local/NoteDaoTest.kt`

**Interfaces:**
- Consumes: `InputMode`
- Produces:
  - `NoteEntity(id: Long = 0L, title: String = "", body: String = "", isPinned: Boolean = false, createdAt: Long, updatedAt: Long, lastInputMode: InputMode = InputMode.TYPED)`
  - `interface NoteDao`:
    - `fun observeNotes(escapedQuery: String): Flow<List<NoteEntity>>`
    - `suspend fun getNoteById(id: Long): NoteEntity?`
    - `suspend fun upsert(note: NoteEntity): Long`
    - `suspend fun deleteById(id: Long)`
    - `suspend fun setPinned(id: Long, isPinned: Boolean)`
  - `interface NoteRepository`:
    - `fun observeNotes(query: String): Flow<List<NoteEntity>>`
    - `suspend fun getNoteById(id: Long): NoteEntity?`
    - `suspend fun upsert(note: NoteEntity): Long`
    - `suspend fun deleteById(id: Long)`
    - `suspend fun setPinned(id: Long, isPinned: Boolean)`

- [ ] **Step 1: Write failing instrumented test `app/src/androidTest/java/com/example/quicknote/data/local/NoteDaoTest.kt`**
  - `upsertAndGetById()`: inserts note, verifies returned ID and fields including `InputMode.VOICE`.
  - `observeNotesOrdersPinnedFirstThenUpdatedAtDesc()`: verifies pinned older note appears before unpinned newer note.
  - `observeNotesFiltersTitleAndBodyCaseInsensitive()`: verifies partial match hits title and body.
  - `searchEscapesWildcards()`: inserts notes `"100% done"` and `"other"`, searches escaped `100\%`, asserts only `"100% done"` is returned.
  - `setPinnedAndDeleteById()`: verifies toggling pin and deletion.

- [ ] **Step 2: Implement `NoteEntity`, `InputModeConverter`, `NoteDao`, `AppDatabase`, `NoteRepository`, `RoomNoteRepository`, and `AppModule`**
  - Use SQL `WHERE :escapedQuery = '' OR title LIKE '%' || :escapedQuery || '%' ESCAPE '\' OR body LIKE '%' || :escapedQuery || '%' ESCAPE '\' ORDER BY isPinned DESC, updatedAt DESC`.
  - `RoomNoteRepository.observeNotes(query)` trims `query` and escapes `\`, `%`, and `_` with `\` before passing to `NoteDao.observeNotes`.
  - `AppModule` provides singleton `AppDatabase` (`"quicknote.db"`), `NoteDao`, and binds `RoomNoteRepository` to `NoteRepository`.

- [ ] **Step 3: Compile androidTest and run JVM build check**
  - Run: `.\gradlew.bat :app:compileDebugKotlin :app:compileDebugAndroidTestKotlin`
  - Expected: BUILD SUCCESSFUL.
  - When an emulator/device is attached, run `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.example.quicknote.data.local.NoteDaoTest"` and verify PASS.

- [ ] **Step 4: Commit**
  - `git add . && git commit -m "feat: add Room persistence layer and NoteRepository"`

---

### Task 3: Voice-to-Text Layer (`VoiceTranscriber` & `AndroidVoiceTranscriber`)

**Files:**
- Create: `app/src/main/java/com/example/quicknote/voice/VoiceState.kt`
- Create: `app/src/main/java/com/example/quicknote/voice/VoiceError.kt`
- Create: `app/src/main/java/com/example/quicknote/voice/VoiceTranscriber.kt`
- Create: `app/src/main/java/com/example/quicknote/voice/AndroidVoiceTranscriber.kt`
- Modify: `app/src/main/java/com/example/quicknote/di/AppModule.kt` (bind `AndroidVoiceTranscriber` to `VoiceTranscriber`)
- Test: `app/src/test/java/com/example/quicknote/voice/VoiceErrorMapperTest.kt`

**Interfaces:**
- Produces:
  - `sealed interface VoiceState { Idle; Listening(partialText: String = "", rmsDb: Float = 0f); FinalResult(text: String); Error(error: VoiceError) }`
  - `enum class VoiceError { PERMISSION_DENIED, OFFLINE_UNAVAILABLE, RECOGNIZER_BUSY, AUDIO_ERROR, NO_MATCH, UNKNOWN }`
  - `fun mapSpeechErrorCode(errorCode: Int): VoiceError`
  - `interface VoiceTranscriber`:
    - `val state: StateFlow<VoiceState>`
    - `fun isOnDeviceAvailable(): Boolean`
    - `fun startListening()`
    - `fun stopListening()`

- [ ] **Step 1: Write failing test `app/src/test/java/com/example/quicknote/voice/VoiceErrorMapperTest.kt`**
  - Verify mappings:
    - `SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS` -> `PERMISSION_DENIED`
    - `SpeechRecognizer.ERROR_RECOGNIZER_BUSY` -> `RECOGNIZER_BUSY`
    - `SpeechRecognizer.ERROR_AUDIO` -> `AUDIO_ERROR`
    - `SpeechRecognizer.ERROR_NO_MATCH` -> `NO_MATCH`
    - `SpeechRecognizer.ERROR_SPEECH_TIMEOUT` -> `NO_MATCH`
    - `SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED` / `ERROR_LANGUAGE_UNAVAILABLE` -> `OFFLINE_UNAVAILABLE`
    - unknown code `-1` -> `UNKNOWN`

- [ ] **Step 2: Run unit test to verify it fails**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.voice.VoiceErrorMapperTest"`
  - Expected: FAIL.

- [ ] **Step 3: Implement `VoiceState.kt`, `VoiceError.kt`, `VoiceTranscriber.kt`, `AndroidVoiceTranscriber.kt`, and Hilt binding in `AppModule.kt`**
  - Dispatch all `SpeechRecognizer` calls to `Handler(Looper.getMainLooper())`.
  - Track `private var keepListening = false`.
  - In `startListening()`: set `keepListening = true`, create recognizer (prefer API 31+ on-device when available), start listening with `EXTRA_LANGUAGE_MODEL`, `EXTRA_PARTIAL_RESULTS = true`, `EXTRA_PREFER_OFFLINE = true`, `EXTRA_LANGUAGE = Locale.getDefault().toLanguageTag()`.
  - On `onResults`: extract first non-blank result, emit `VoiceState.FinalResult(text)`, and if `keepListening` is still `true`, restart listening cleanly.
  - On `onError`: if mapped error is `NO_MATCH` and `keepListening` is `true`, restart quietly; otherwise set `keepListening = false`, destroy recognizer, and emit `VoiceState.Error(mapped)`.
  - In `stopListening()`: set `keepListening = false`, cancel & destroy recognizer, emit `VoiceState.Idle`.

- [ ] **Step 4: Run unit test to verify it passes**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.voice.VoiceErrorMapperTest"`
  - Expected: PASS.

- [ ] **Step 5: Commit**
  - `git add . && git commit -m "feat: add VoiceTranscriber and AndroidVoiceTranscriber"`

---

### Task 4: Notes List State & ViewModel

**Files:**
- Create: `app/src/main/java/com/example/quicknote/ui/notes/NotesListUiState.kt`
- Create: `app/src/main/java/com/example/quicknote/ui/notes/NotesListViewModel.kt`
- Create: `app/src/test/java/com/example/quicknote/fakes/FakeNoteRepository.kt`
- Test: `app/src/test/java/com/example/quicknote/ui/notes/NotesListViewModelTest.kt`

**Interfaces:**
- Consumes: `NoteRepository`, `NoteEntity`
- Produces:
  - `data class NotesListUiState(val query: String = "", val pinnedNotes: List<NoteEntity> = emptyList(), val otherNotes: List<NoteEntity> = emptyList(), val isLoading: Boolean = true, val undoAvailable: Boolean = false)`
  - `@HiltViewModel class NotesListViewModel(repository: NoteRepository)`:
    - `val uiState: StateFlow<NotesListUiState>`
    - `fun onQueryChange(query: String)`
    - `fun onTogglePin(note: NoteEntity)`
    - `fun onDeleteNote(note: NoteEntity)`
    - `fun onUndoDelete()`
    - `fun onUndoDismissed()`

- [ ] **Step 1: Create `FakeNoteRepository.kt` and failing `NotesListViewModelTest.kt`**
  - `splitsPinnedAndOtherNotes()`
  - `filtersNotesByQuery()`
  - `togglePinUpdatesRepository()`
  - `undoRestoresMostRecentlyDeletedNote()` (delete A, then delete B, undo -> B restored, A stays deleted)

- [ ] **Step 2: Run unit test to verify it fails**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.ui.notes.NotesListViewModelTest"`
  - Expected: FAIL.

- [ ] **Step 3: Implement `NotesListUiState.kt` and `NotesListViewModel.kt`**
  - Use `flatMapLatest` on `queryFlow` calling `repository.observeNotes(it)`.
  - Partition results into `pinnedNotes` (`isPinned == true`) and `otherNotes` (`isPinned == false`).
  - Store `private var lastDeletedNote: NoteEntity? = null` for undo; clear on `onUndoDelete()` or `onUndoDismissed()`.

- [ ] **Step 4: Run unit test to verify it passes**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.ui.notes.NotesListViewModelTest"`
  - Expected: PASS.

- [ ] **Step 5: Commit**
  - `git add . && git commit -m "feat: add NotesListViewModel with search, pin, and undo delete"`

---

### Task 5: Note Editor State & ViewModel

**Files:**
- Create: `app/src/main/java/com/example/quicknote/ui/editor/NoteEditorUiState.kt`
- Create: `app/src/main/java/com/example/quicknote/ui/editor/NoteEditorViewModel.kt`
- Create: `app/src/test/java/com/example/quicknote/fakes/FakeVoiceTranscriber.kt`
- Test: `app/src/test/java/com/example/quicknote/ui/editor/NoteEditorViewModelTest.kt`

**Interfaces:**
- Consumes: `NoteRepository`, `VoiceTranscriber`, `VoiceState`, `VoiceError`, `TranscriptMerger`, `InputMode`
- Produces:
  - `data class NoteEditorUiState(val noteId: Long = 0L, val title: String = "", val bodyField: TextFieldValue = TextFieldValue(""), val isPinned: Boolean = false, val lastInputMode: InputMode = InputMode.TYPED, val isListening: Boolean = false, val partialTranscript: String = "", val rmsDb: Float = 0f, val voiceError: VoiceError? = null, val isOnDeviceAvailable: Boolean = true, val isLoaded: Boolean = false)`
  - `@HiltViewModel class NoteEditorViewModel(savedStateHandle: SavedStateHandle, repository: NoteRepository, voiceTranscriber: VoiceTranscriber)`:
    - `val uiState: StateFlow<NoteEditorUiState>`
    - `fun onTitleChange(title: String)`
    - `fun onBodyChange(value: TextFieldValue)`
    - `fun onTogglePin()`
    - `fun startDictation()`
    - `fun stopDictation()`
    - `fun onPermissionDenied(permanentlyDenied: Boolean)`
    - `fun dismissVoiceError()`
    - `fun flushSave()`
    - `fun deleteCurrentNote(onDeleted: () -> Unit)`
    - `fun buildShareText(): String`

- [ ] **Step 1: Create `FakeVoiceTranscriber.kt` and failing `NoteEditorViewModelTest.kt`**
  - `autoSavesAfter500msDebounce()`
  - `discardsUnsavedBlankDraftOnFlush()`
  - `flushDeletesClearedExistingNote()` (load saved note id=1, clear title & body, `flushSave()`, verify `repository.getNoteById(1)` is `null`)
  - `partialTranscriptDoesNotMutateBody()`
  - `finalResultCommitsAtCursorAndSetsMixedMode()`
  - `ignoresRestartWhenStopped()` (stop dictation, emit stale `FinalResult`, assert `isListening` stays `false`)
  - `buildShareTextFormatsTitleAndBody()`

- [ ] **Step 2: Run unit test to verify it fails**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.ui.editor.NoteEditorViewModelTest"`
  - Expected: FAIL.

- [ ] **Step 3: Implement `NoteEditorUiState.kt` and `NoteEditorViewModel.kt`**
  - Read `noteId` (default `0L`) from `SavedStateHandle`.
  - Distinguish text changes vs selection-only cursor moves in `onBodyChange` so moving the cursor does not mark `lastInputMode = TYPED` or trigger unnecessary saves.
  - Debounce auto-save by `500 ms` using a cancellable `saveJob`.
  - `flushSave()`: cancels pending debounce; if `title.isBlank() && body.isBlank()`, delete when `noteId != 0L` or do nothing when `noteId == 0L`; otherwise `upsert` and store returned `noteId`.
  - Collect `voiceTranscriber.state` in `viewModelScope`; commit `FinalResult` only into body via `TranscriptMerger.insertSegment` and update `lastInputMode` via `TranscriptMerger.nextInputMode`. Do not restart listening if `isListening` is already `false`.
  - Stop voice transcriber in `onCleared()`.

- [ ] **Step 4: Run unit test to verify it passes**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.example.quicknote.ui.editor.NoteEditorViewModelTest"`
  - Expected: PASS.

- [ ] **Step 5: Commit**
  - `git add . && git commit -m "feat: add NoteEditorViewModel with auto-save and voice integration"`

---

### Task 6: Material 3 Theme, Navigation & Notes List UI

**Files:**
- Create: `app/src/main/java/com/example/quicknote/ui/theme/Theme.kt`
- Create: `app/src/main/java/com/example/quicknote/ui/navigation/AppNavHost.kt`
- Create: `app/src/main/java/com/example/quicknote/ui/notes/NotesListScreen.kt`
- Create: `app/src/main/java/com/example/quicknote/MainActivity.kt`

**Interfaces:**
- Consumes: `NotesListViewModel`, `NotesListUiState`, `NoteEntity`, `InputMode`
- Produces:
  - Routes: `"notes"`, `"editor/{noteId}?startVoice={startVoice}"`
  - `NotesListScreen(viewModel: NotesListViewModel, onOpenNote: (Long, Boolean) -> Unit)`

- [ ] **Step 1: Implement `Theme.kt`, `AppNavHost.kt`, and `MainActivity.kt`**
  - `QuickNoteTheme` uses Material 3 dynamic colors on API 31+ and falls back to clean light/dark color schemes on API 26–30.
  - `MainActivity` annotated with `@AndroidEntryPoint`, calls `enableEdgeToEdge()`, hosts `QuickNoteTheme { AppNavHost() }`.

- [ ] **Step 2: Implement `NotesListScreen.kt`**
  - Top app bar titled **QuickNote** + inline `OutlinedTextField` / `SearchBar` bound to `onQueryChange`.
  - `LazyColumn` with **Pinned** and **Others** headers when `pinnedNotes` is non-empty.
  - Note card displays title (fallback first non-blank line of body or `"Untitled note"`), 2-line body preview, formatted timestamp, pin icon toggle, and subtle mic icon badge when `lastInputMode != InputMode.TYPED`.
  - `SwipeToDismissBox` for swipe-to-delete showing Snackbar with **Undo** action wired to `onUndoDelete()` / `onUndoDismissed()`.
  - Dual FAB column in bottom-right: secondary **Voice note** FAB (`Icons.Rounded.Mic`, calls `onOpenNote(0L, true)`) and primary **New note** FAB (`Icons.Rounded.Add`, calls `onOpenNote(0L, false)`).
  - Friendly empty states for no notes yet vs no search matches.

- [ ] **Step 3: Build debug APK to verify compilation**
  - Run: `.\gradlew.bat :app:compileDebugKotlin`
  - Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**
  - `git add . && git commit -m "feat: add Material 3 theme, navigation, and NotesListScreen"`

---

### Task 7: Note Editor UI, Permissions, Lifecycle & Final Verification

**Files:**
- Create: `app/src/main/java/com/example/quicknote/ui/editor/NoteEditorScreen.kt`
- Modify: `app/src/main/java/com/example/quicknote/ui/navigation/AppNavHost.kt` (wire `NoteEditorScreen` and `startVoice` nav arg)

**Interfaces:**
- Consumes: `NoteEditorViewModel`, `NoteEditorUiState`, `VoiceError`
- Produces:
  - `NoteEditorScreen(viewModel: NoteEditorViewModel, startVoiceOnLaunch: Boolean, onNavigateBack: () -> Unit)`

- [ ] **Step 1: Implement `NoteEditorScreen.kt`**
  - Top app bar: Back (`flushSave()` + `onNavigateBack()`), Pin toggle, Share (`Intent.ACTION_SEND` `text/plain` chooser with `buildShareText()`), Delete.
  - Borderless title `BasicTextField` / `TextField` and multi-line cursor-tracked body field (`TextFieldValue`).
  - Bottom dictation bar:
    - Live status text (`"Tap mic to dictate"`, `"Listening…"`, or mapped `VoiceError` message).
    - Animated audio-level ring/bars driven by `uiState.rmsDb`.
    - Live `partialTranscript` preview chip while listening.
    - Prominent **Mic / Stop** button.
  - Runtime `RECORD_AUDIO` permission via `rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission())`:
    - Triggered automatically once when `startVoiceOnLaunch` is `true`, or when tapping Mic.
    - Shows inline rationale + **Try again** if denied once, and **Open settings** (`ACTION_APPLICATION_DETAILS_SETTINGS`) if permanently denied.
  - Non-blocking banner if `!uiState.isOnDeviceAvailable` explaining on-device recognition isn't available while keeping typing active.
  - `LifecycleEventEffect(Lifecycle.Event.ON_STOP)` calling `viewModel.stopDictation()` and `viewModel.flushSave()`.

- [ ] **Step 2: Wire `NoteEditorScreen` into `AppNavHost.kt`**
  - Pass `startVoiceOnLaunch` boolean from route query param `startVoice`.

- [ ] **Step 3: Run full unit test suite and assemble debug APK**
  - Run: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
  - Expected: All JVM unit tests PASS and `assembleDebug` succeeds.

- [ ] **Step 4: Complete manual device verification checklist (from Spec Section 7)**
  - Test mic permission grant / deny once / permanently deny.
  - Start a Voice Note directly from the list FAB.
  - Mix typing and live voice dictation, including mid-text insertion.
  - Pause between sentences to verify continuous dictation restarts smoothly.
  - Rotate screen and background the app during dictation.
  - Share note, pin/unpin, search (including `%`), delete and undo.
  - Check light and dark themes.

- [ ] **Step 5: Commit**
  - `git add . && git commit -m "feat: add NoteEditorScreen with voice dictation and permissions"`

---

## Self-Review Check

- **Spec coverage:** Every section of the spec (package layout, Room entity/DAO/undo, `VoiceTranscriber` + API 31+ on-device preference + continuous dictation, `TranscriptMerger`, both screens & dual FABs, `RECORD_AUDIO` + `<queries>` + lifecycle safety, unit + instrumented tests + manual checklist) maps to Tasks 1–7.
- **Type consistency:** `InputMode`, `MergeResult`, `NoteEntity`, `NoteRepository`, `VoiceState`, `VoiceError`, `VoiceTranscriber`, `NotesListUiState`, and `NoteEditorUiState` signatures match across all tasks.
- **Review Focus:** All 5 edge cases are pinned to concrete unit/instrumented tests in Tasks 1, 2, 4, and 5.
