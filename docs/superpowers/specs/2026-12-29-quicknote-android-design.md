# QuickNote Android App — Design Spec

**Date:** 2026-12-29
**Status:** Draft (awaiting user review)
**Goal:** Build a fast, offline-first personal quick-capture Android app that lets the user record notes by typing and by live on-device voice-to-text dictation in the same editable note.

---

## 1. Requirements & Scope

### In Scope (MVP)
- Create, read, edit, and delete notes stored locally on the device (no accounts, no cloud sync).
- Seamless dual input: type text and dictate via live on-device Android `SpeechRecognizer` directly into the same editable note body.
- No raw audio files recorded or stored.
- Real-time search across note titles and body text.
- Pin / unpin important notes so pinned notes stay at the top.
- Share / export any note as plain text via Android's share sheet (`Intent.ACTION_SEND`).
- Undoable delete via Snackbar from the notes list.
- System light/dark theme with Material 3 (dynamic colors on Android 12+).

### Out of Scope (v1)
- Cloud sync, authentication, or backend APIs.
- Raw audio clip saving or playback.
- Folders, tags, reminders, home screen widgets, or rich-text formatting.

### Target Platform & Tech Stack
- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3 + Navigation Compose
- **DI:** Hilt
- **Persistence:** Room (SQLite)
- **Voice-to-Text:** Android `SpeechRecognizer` (on-device preferred)
- **SDK Levels:** `minSdk = 26` (Android 8.0), `compileSdk` / `targetSdk = 35` (or latest stable installed in Android Studio)

---

## 2. Architecture & Package Layout

Single Gradle module (`app`) using clean MVVM separation across four focused packages under `app/src/main/java/com/example/quicknote/`:

```text
com.example.quicknote/
├── QuickNoteApp.kt              # @HiltAndroidApp
├── MainActivity.kt              # Single-activity Compose host
├── data/
│   ├── local/
│   │   ├── AppDatabase.kt       # RoomDatabase (v1)
│   │   ├── InputMode.kt         # Enum: TYPED, VOICE, MIXED
│   │   ├── NoteDao.kt           # Reactive queries & CRUD
│   │   └── NoteEntity.kt        # `notes` table entity
│   └── repository/
│       ├── NoteRepository.kt    # Interface for ViewModels & fakes
│       └── RoomNoteRepository.kt
├── voice/
│   ├── VoiceState.kt            # Idle | Listening | FinalResult | Error
│   ├── VoiceError.kt            # Mapped user-friendly error categories
│   ├── VoiceTranscriber.kt      # Interface wrapping speech recognition
│   ├── AndroidVoiceTranscriber.kt
│   └── TranscriptMerger.kt      # Pure Kotlin spacing/insertion & mode helper
├── di/
│   └── AppModule.kt             # Hilt providers & bindings
└── ui/
    ├── navigation/
    │   └── AppNavHost.kt        # `notes` and `editor/{noteId}?startVoice={startVoice}`
    ├── theme/
    │   └── Theme.kt             # Material 3 dynamic light/dark theme
    ├── notes/
    │   ├── NotesListScreen.kt
    │   ├── NotesListUiState.kt
    │   └── NotesListViewModel.kt
    └── editor/
        ├── NoteEditorScreen.kt
        ├── NoteEditorUiState.kt
        └── NoteEditorViewModel.kt
```

**Design principle:** Each unit has one clear responsibility and depends on interfaces (`NoteRepository`, `VoiceTranscriber`) so ViewModels and text-merging logic can be unit tested on the JVM without Android instrumentation or a microphone.

---

## 3. Data Model & Persistence

### `NoteEntity` (`notes` table)
| Column | Type | Default | Notes |
|--------|------|---------|-------|
| `id` | `Long` (PK, autoGenerate) | `0L` | `0L` represents an unsaved draft |
| `title` | `String` | `""` | Optional short title |
| `body` | `String` | `""` | Main editable note text |
| `isPinned` | `Boolean` | `false` | Pinned notes float to top |
| `createdAt` | `Long` | epoch ms | Set once on first persist |
| `updatedAt` | `Long` | epoch ms | Updated on every content change |
| `lastInputMode` | `InputMode` | `TYPED` | Stored as `String` via Room TypeConverter (`TYPED`, `VOICE`, `MIXED`) |

### `NoteDao`
- `observeNotes(query: String): Flow<List<NoteEntity>>`
  - Returns all notes ordered by `isPinned DESC, updatedAt DESC`.
  - When `query.isNotBlank()`, filters with `title LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%'`.
- `getNoteById(id: Long): NoteEntity?`
- `upsert(note: NoteEntity): Long` (using `@Upsert`, returning the persisted row ID)
- `deleteById(id: Long)`
- `setPinned(id: Long, isPinned: Boolean)`

### Undoable Delete
- Deleting a note from `NotesListScreen` deletes it immediately via `repository.deleteById(id)` and caches the deleted `NoteEntity` in `NotesListViewModel` while the Snackbar is visible.
- Tapping **Undo** re-inserts the cached entity (preserving its original `id`, timestamps, and pin state) via `repository.upsert(note)`.

---

## 4. Voice-to-Text Design

### `VoiceState` & `VoiceError`
```kotlin
sealed interface VoiceState {
    data object Idle : VoiceState
    data class Listening(val partialText: String = "", val rmsDb: Float = 0f) : VoiceState
    data class FinalResult(val text: String) : VoiceState
    data class Error(val error: VoiceError) : VoiceState
}

enum class VoiceError {
    PERMISSION_DENIED,
    OFFLINE_UNAVAILABLE,
    RECOGNIZER_BUSY,
    AUDIO_ERROR,
    NO_MATCH,
    UNKNOWN
}
```

### `AndroidVoiceTranscriber`
- **Engine selection:**
  - API 31+ (`Build.VERSION_CODES.S`): prefer `SpeechRecognizer.createOnDeviceSpeechRecognizer(context)` when `SpeechRecognizer.isOnDeviceRecognitionAvailable(context)` returns `true`.
  - API 26–30 (or when on-device is unavailable): fall back to `SpeechRecognizer.createSpeechRecognizer(context)` with `RecognizerIntent.EXTRA_PREFER_OFFLINE = true`.
- **Intent configuration:** `ACTION_RECOGNIZE_SPEECH`, `EXTRA_LANGUAGE_MODEL = LANGUAGE_MODEL_FREE_FORM`, `EXTRA_PARTIAL_RESULTS = true`, `EXTRA_PREFER_OFFLINE = true`, `EXTRA_LANGUAGE = Locale.getDefault().toLanguageTag()`.
- **Main-thread safety:** All `SpeechRecognizer` creation, `startListening`, `stopListening`, `cancel`, and `destroy` calls are dispatched onto the Android main thread.
- **Continuous dictation:** Android stops a single recognition session after a brief pause of silence. When continuous mode is active:
  - On `onResults`, emit `FinalResult(text)` and immediately restart listening after committing the text.
  - On `ERROR_NO_MATCH` or `ERROR_SPEECH_TIMEOUT`, restart listening quietly without interrupting the user.
  - Hard errors (`ERROR_AUDIO`, `ERROR_RECOGNIZER_BUSY`, `OFFLINE_UNAVAILABLE`) stop continuous mode and emit `Error(...)`.
- **Cleanup:** `stop()` cancels any active session and destroys the `SpeechRecognizer` instance so the microphone is released cleanly.

### `TranscriptMerger` (Pure Kotlin)
- `insertSegment(currentBody: String, cursorIndex: Int, segment: String): MergeResult(newBody, newCursorIndex)`
  - Trims leading/trailing whitespace on `segment`; returns unchanged text if blank.
  - Inserts at `cursorIndex.coerceIn(0, currentBody.length)`.
  - Adds a single leading space when the character immediately before the insertion point is non-whitespace and the insertion point is not index `0`.
  - Adds a single trailing space only if followed immediately by a non-whitespace character.
- `nextInputMode(current: InputMode, addedVia: InputMode): InputMode`
  - If a new draft has no content yet, returns `addedVia`.
  - If `current == addedVia`, keeps `current`; otherwise returns `MIXED`.

---

## 5. Screens, Navigation & UX

### Navigation (`AppNavHost`)
- `notes` — start destination (`NotesListScreen`).
- `editor/{noteId}?startVoice={startVoice}` — `noteId = 0L` creates a new note; `startVoice = true` requests/starts dictation upon opening (`NoteEditorScreen`).

### `NotesListScreen`
- Top app bar with title **QuickNote** and an inline search bar filtering title and body reactively.
- When pinned notes exist, renders **Pinned** and **Others** section headers.
- Note card displays:
  - Title (fallback to first non-blank line of `body`, or `"Untitled note"` if somehow empty).
  - Body snippet (up to 2 lines).
  - Formatted relative/short timestamp.
  - Pin icon button (toggles pinned state directly from list).
  - Subtle mic badge when `lastInputMode` is `VOICE` or `MIXED`.
- Swipe-to-delete (with undo Snackbar).
- Dual FABs in bottom-right:
  - Primary FAB: **New note** (`noteId = 0L, startVoice = false`).
  - Secondary small/extended FAB: **Voice note** (`noteId = 0L, startVoice = true`).
- Empty state for both "No notes yet" and "No matching notes for search query".

### `NoteEditorScreen`
- Top app bar:
  - **Back:** flushes pending auto-save (or discards if both title and body are blank) and pops back.
  - **Pin toggle:** updates `isPinned`.
  - **Share:** launches `Intent.ACTION_SEND` with MIME type `text/plain` (combines title + blank line + body if title is non-blank, otherwise just body).
  - **Delete:** deletes persisted note (if `id != 0L`) and returns to list; unsaved blank draft simply pops back.
- Main editable area: borderless `title` field + multi-line `body` field tracking cursor position (`TextFieldValue`) so voice segments insert cleanly where the user is typing.
- Bottom dictation bar:
  - Shows live status (`"Tap mic to dictate"` / `"Listening…"` / error message).
  - Displays live `partialText` preview chip while listening (does not mutate saved `body` until `FinalResult` arrives).
  - Simple animated audio-level indicator driven by `rmsDb`.
  - Prominent **Mic / Stop** button.
- Auto-save:
  - Debounced `500 ms` after any edit (typing or committed voice segment).
  - Immediate flush on `ON_STOP` and Back navigation.
  - Notes with both `title.isBlank()` and `body.isBlank()` are never inserted into Room.

---

## 6. Permissions, Lifecycle & Error Handling

- **`RECORD_AUDIO` permission:**
  - Requested using `rememberLauncherForActivityResult(RequestPermission())` when the user taps the mic or launches a Voice Note.
  - Declared in `AndroidManifest.xml` along with `<queries>` intent entry for `android.speech.RecognitionService` (required on Android 11+ for package visibility).
  - Denied once: shows inline rationale in the dictation bar with a **Try again** action.
  - Permanently denied: shows inline message with an **Open settings** action (`ACTION_APPLICATION_DETAILS_SETTINGS`).
- **Offline speech pack unavailable:**
  - Non-blocking banner in the editor informing the user that on-device recognition is unavailable; typing continues to work normally (and system keyboard voice input remains available).
- **Lifecycle safety:**
  - Active dictation stops automatically on `Lifecycle.Event.ON_STOP` to prevent background microphone usage.
  - Draft text, cursor, and pin state survive screen rotation via `NoteEditorViewModel`.

---

## 7. Testing Strategy

### Unit Tests (JVM — `app/src/test/`)
- `TranscriptMergerTest`: empty body, append after space, append after newline, mid-text cursor insertion, blank segment ignored, `InputMode` transitions (`TYPED` → `VOICE` → `MIXED`).
- `NotesListViewModelTest`: search filtering, pinned-first ordering, delete + undo restores original note (fake `NoteRepository`).
- `NoteEditorViewModelTest`: debounced auto-save, blank note discarded, final voice result commits at cursor, partial result does not overwrite saved body, error state handling (fake `NoteRepository` + fake `VoiceTranscriber`).

### Instrumented Tests (`app/src/androidTest/`)
- `NoteDaoTest`: in-memory Room database verifying upsert, update, delete, `setPinned`, ordering (`isPinned DESC, updatedAt DESC`), and case-insensitive `LIKE` search across title and body.

### Manual Device Checklist
- Grant, deny once, and permanently deny `RECORD_AUDIO` permission.
- Start a Voice Note directly from the list FAB.
- Mix typing and live voice dictation in the same note, including mid-text insertion.
- Pause between sentences to verify continuous dictation restarts smoothly.
- Rotate screen and background the app during dictation (verify mic stops cleanly and draft persists).
- Share a note via Android share sheet, pin/unpin, search, delete and undo.
- Verify layout and readability in both light and dark themes.
