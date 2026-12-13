package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FolkTaleDraft
import com.example.data.ai.LoreAiRepository
import com.example.data.ai.TaleStreamEvent
import com.example.data.document.DocumentPayload
import com.example.data.document.DocumentReader
import com.example.data.firebase.LoreFirestoreRepository
import com.example.data.model.FolkTale
import com.example.data.model.FolkloreTradition
import com.example.data.model.LiteraryWorld
import com.example.data.model.StoryCharacter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "LoreViewModel"

sealed interface WorldsUiState {
    data object Loading : WorldsUiState
    data class Success(val worlds: List<LiteraryWorld>) : WorldsUiState
    data class Error(val message: String) : WorldsUiState
}

sealed interface AnalyzeUiState {
    data object Idle : AnalyzeUiState
    data class Analyzing(val stage: String) : AnalyzeUiState
    data class Created(val worldId: String) : AnalyzeUiState
    data class Error(val message: String) : AnalyzeUiState
}

sealed interface TaleWeaveUiState {
    data object Idle : TaleWeaveUiState
    data object Preparing : TaleWeaveUiState
    data class Streaming(val preview: FolkTaleDraft, val selectedCharacters: List<String>) : TaleWeaveUiState
    data class Saved(val taleId: String, val worldId: String) : TaleWeaveUiState
    data class Error(val message: String) : TaleWeaveUiState
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LoreViewModel(
    private val firestoreRepository: LoreFirestoreRepository,
    private val aiRepository: LoreAiRepository,
    private val currentUserId: String
) : ViewModel() {

    val worldsState: StateFlow<WorldsUiState> = firestoreRepository.observeWorlds(currentUserId)
        .map<List<LiteraryWorld>, WorldsUiState> { WorldsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing worlds", rootError)
            emit(WorldsUiState.Error(rootError.message ?: "Failed to load your literary worlds."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = WorldsUiState.Loading
        )

    private val _selectedWorldId = MutableStateFlow<String?>(null)

    val selectedWorld: StateFlow<LiteraryWorld?> = _selectedWorldId
        .flatMapLatest { worldId ->
            if (worldId.isNullOrBlank()) flowOf(null)
            else firestoreRepository.observeWorld(currentUserId, worldId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing selected world", firestoreError ?: error)
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val selectedWorldTales: StateFlow<List<FolkTale>> = _selectedWorldId
        .flatMapLatest { worldId ->
            if (worldId.isNullOrBlank()) flowOf(emptyList())
            else firestoreRepository.observeTales(currentUserId, worldId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing world tales", firestoreError ?: error)
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _selectedDocumentPayload = MutableStateFlow<DocumentPayload?>(null)
    val selectedDocumentPayload: StateFlow<DocumentPayload?> = _selectedDocumentPayload.asStateFlow()

    private val _fileReadError = MutableStateFlow<String?>(null)
    val fileReadError: StateFlow<String?> = _fileReadError.asStateFlow()

    private val _analyzeState = MutableStateFlow<AnalyzeUiState>(AnalyzeUiState.Idle)
    val analyzeState: StateFlow<AnalyzeUiState> = _analyzeState.asStateFlow()

    private val _weaveState = MutableStateFlow<TaleWeaveUiState>(TaleWeaveUiState.Idle)
    val weaveState: StateFlow<TaleWeaveUiState> = _weaveState.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    fun selectWorld(worldId: String) {
        _selectedWorldId.value = worldId
    }

    fun clearFileSelection() {
        _selectedDocumentPayload.value = null
        _fileReadError.value = null
    }

    fun clearAnalyzeState() {
        _analyzeState.value = AnalyzeUiState.Idle
    }

    fun clearWeaveState() {
        _weaveState.value = TaleWeaveUiState.Idle
    }

    fun dismissActionError() {
        _actionError.value = null
    }

    fun loadPickedDocument(context: Context, uri: Uri) {
        _fileReadError.value = null
        viewModelScope.launch {
            val result = DocumentReader.readFromUri(context.applicationContext, uri)
            result.onSuccess { payload ->
                _selectedDocumentPayload.value = payload
            }.onFailure { err ->
                Log.w(TAG, "Failed to load document from Uri", err)
                _fileReadError.value = err.localizedMessage ?: "Unable to read the selected document."
            }
        }
    }

    fun analyzeAndForgeWorld(
        pastedText: String,
        pastedTitle: String,
        tradition: FolkloreTradition,
        focusNote: String
    ) {
        val payload = _selectedDocumentPayload.value ?: run {
            if (pastedText.isBlank()) {
                _analyzeState.value = AnalyzeUiState.Error("Please paste text or attach a PDF/document file first.")
                return
            }
            DocumentReader.fromPastedText(pastedText, pastedTitle)
        }

        viewModelScope.launch {
            _analyzeState.value = AnalyzeUiState.Analyzing("Opening manuscript...")
            try {
                val draft = aiRepository.analyzeDocumentToWorld(
                    payload = payload,
                    preferredTradition = tradition,
                    focusNote = focusNote,
                    onStageChanged = { stage ->
                        _analyzeState.value = AnalyzeUiState.Analyzing(stage)
                    }
                )
                _analyzeState.value = AnalyzeUiState.Analyzing("Preserving world in your archive...")

                val saveResult = firestoreRepository.createWorld(
                    userId = currentUserId,
                    title = draft.title,
                    sourceName = payload.displayName,
                    sourceType = payload.sourceType.name,
                    sourceExcerpt = payload.excerpt,
                    mainPlotBasis = draft.mainPlotBasis,
                    settingAndPlace = draft.settingAndPlace,
                    timeAndEra = draft.timeAndEra,
                    folkloreVoice = tradition.label,
                    themes = draft.themes,
                    characters = draft.characters
                )

                saveResult.onSuccess { worldId ->
                    _selectedWorldId.value = worldId
                    _selectedDocumentPayload.value = null
                    _analyzeState.value = AnalyzeUiState.Created(worldId)
                }.onFailure { err ->
                    _analyzeState.value = AnalyzeUiState.Error(
                        err.localizedMessage ?: "World was analyzed, but saving to your archive failed."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Literary analysis timed out", e)
                _analyzeState.value = AnalyzeUiState.Error(
                    "Analysis timed out on this manuscript. Try a shorter excerpt or try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Literary analysis failed", e)
                _analyzeState.value = AnalyzeUiState.Error(
                    e.localizedMessage ?: "Failed to analyze document."
                )
            }
        }
    }

    fun weaveFolkTale(
        world: LiteraryWorld,
        selectedCharacters: List<StoryCharacter>,
        tradition: FolkloreTradition,
        sideQuestPrompt: String
    ) {
        val chosenNames = if (selectedCharacters.isEmpty()) {
            world.characters.take(2).map { it.name }
        } else {
            selectedCharacters.map { it.name }
        }

        viewModelScope.launch {
            _weaveState.value = TaleWeaveUiState.Preparing
            try {
                var finalDraft: FolkTaleDraft? = null
                aiRepository.weaveFolkTaleStream(
                    world = world,
                    selectedCharacters = selectedCharacters,
                    tradition = tradition,
                    sideQuestPrompt = sideQuestPrompt
                ).collect { event ->
                    when (event) {
                        TaleStreamEvent.Starting -> {
                            _weaveState.value = TaleWeaveUiState.Preparing
                        }
                        is TaleStreamEvent.Streaming -> {
                            _weaveState.value = TaleWeaveUiState.Streaming(
                                preview = event.parsedPreview,
                                selectedCharacters = chosenNames
                            )
                        }
                        is TaleStreamEvent.Completed -> {
                            finalDraft = event.draft
                        }
                    }
                }

                val draft = finalDraft ?: throw IllegalStateException("No folk tale was woven.")
                val saveResult = firestoreRepository.saveFolkTale(
                    userId = currentUserId,
                    worldId = world.id,
                    title = draft.title,
                    epigraph = draft.epigraph,
                    storyBody = draft.storyBody,
                    moralProverb = draft.moralProverb,
                    traditionStyle = tradition.label,
                    featuredCharacters = chosenNames
                )

                saveResult.onSuccess { taleId ->
                    _weaveState.value = TaleWeaveUiState.Saved(taleId = taleId, worldId = world.id)
                }.onFailure { err ->
                    _weaveState.value = TaleWeaveUiState.Error(
                        err.localizedMessage ?: "The tale was woven, but saving it failed."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Folktale weaving timed out", e)
                _weaveState.value = TaleWeaveUiState.Error(
                    "Story weaving timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Folktale weaving failed", e)
                _weaveState.value = TaleWeaveUiState.Error(
                    e.localizedMessage ?: "Failed to weave folk tale."
                )
            }
        }
    }

    fun deleteWorld(worldId: String) {
        viewModelScope.launch {
            firestoreRepository.deleteWorld(currentUserId, worldId)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Could not delete world."
                }
        }
    }

    fun deleteTale(worldId: String, taleId: String, currentCount: Long) {
        viewModelScope.launch {
            firestoreRepository.deleteTale(currentUserId, worldId, taleId, currentCount)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Could not delete folk tale."
                }
        }
    }
}
