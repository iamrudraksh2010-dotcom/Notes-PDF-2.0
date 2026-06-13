package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.Note
import com.example.data.NoteRepository
import com.example.utils.Content
import com.example.utils.GenerateContentRequest
import com.example.utils.Part
import com.example.utils.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteViewModel(private val repository: NoteRepository) : ViewModel() {

    val uiState: StateFlow<List<Note>> = repository.allNotes
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _isEnhancing = MutableStateFlow(false)
    val isEnhancing = _isEnhancing.asStateFlow()

    fun getNote(id: Int): Flow<Note?> {
        return repository.getNoteById(id)
    }

    fun addOrUpdateNote(id: Int = 0, title: String, content: String) {
        viewModelScope.launch {
            repository.insert(Note(id = id, title = title, content = content))
        }
    }

    fun deleteNote(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    suspend fun enhanceText(text: String): String {
        return withContext(Dispatchers.IO) {
            if (text.isBlank()) return@withContext text
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                val request = GenerateContentRequest(
                    contents = listOf(Content(parts = listOf(Part(text)))),
                    systemInstruction = Content(parts = listOf(Part("You are an expert editor. Improve the grammar, vocabulary, and flow of the following note. Return ONLY the improved text exactly.")))
                )
                val response = RetrofitClient.service.generateContent(apiKey, request)
                response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: text
            } catch (e: Exception) {
                text
            }
        }
    }

    fun enhanceAllNotes() {
        viewModelScope.launch {
            _isEnhancing.value = true
            val notes = uiState.value
            for (note in notes) {
                if (note.content.isNotBlank()) {
                    val enhanced = enhanceText(note.content)
                    if (enhanced != note.content) {
                        addOrUpdateNote(note.id, note.title, enhanced)
                    }
                }
            }
            _isEnhancing.value = false
        }
    }
}

class NoteViewModelFactory(private val repository: NoteRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NoteViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return NoteViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
