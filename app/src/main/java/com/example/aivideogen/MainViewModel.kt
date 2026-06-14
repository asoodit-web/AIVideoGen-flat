package com.example.aivideogen

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aivideogen.network.VideoGenRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class UiState(
    val apiKey: String = "",
    val imageUri: Uri? = null,
    val prompt: String = "",
    val isLoading: Boolean = false,
    val statusMessage: String = "",
    val videoFile: File? = null,
    val errorMessage: String? = null
)

class MainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    fun onApiKeyChanged(value: String) {
        _uiState.update { it.copy(apiKey = value) }
    }

    fun onPromptChanged(value: String) {
        _uiState.update { it.copy(prompt = value) }
    }

    fun onImageSelected(uri: Uri) {
        _uiState.update { it.copy(imageUri = uri, videoFile = null, statusMessage = "") }
    }

    /**
     * Runs the full pipeline:
     *  1. Encode the picked image as a base64 data URI
     *  2. Submit it + the prompt to the AI video API
     *  3. Poll until the task finishes
     *  4. Download the resulting video to local storage
     */
    fun generateVideo(context: Context) {
        val state = _uiState.value
        val uri = state.imageUri ?: return

        if (state.apiKey.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter your API key first.") }
            return
        }
        if (state.prompt.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a prompt describing the video.") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, errorMessage = null, videoFile = null, statusMessage = "Preparing image…")
            }

            try {
                val imageDataUri = withContext(Dispatchers.IO) {
                    encodeImageToDataUri(context, uri)
                }

                val repo = VideoGenRepository(state.apiKey)

                _uiState.update { it.copy(statusMessage = "Submitting generation request…") }
                val taskId = withContext(Dispatchers.IO) {
                    repo.createImageToVideoTask(imageDataUri, state.prompt)
                }.getOrThrow()

                _uiState.update { it.copy(statusMessage = "Generating video… this can take a minute or two") }

                var videoUrl: String? = null
                while (videoUrl == null) {
                    delay(5000)
                    val status = withContext(Dispatchers.IO) {
                        repo.pollTask(taskId)
                    }.getOrThrow()

                    when (status.status.uppercase()) {
                        "SUCCEEDED" -> {
                            videoUrl = status.output?.firstOrNull()
                                ?: throw IllegalStateException("Task succeeded but no video was returned.")
                        }
                        "FAILED", "CANCELLED" -> {
                            throw IllegalStateException(status.failure ?: "Generation failed.")
                        }
                        else -> {
                            val progress = status.progress?.let { p -> " (${(p * 100).toInt()}%)" } ?: ""
                            _uiState.update { it.copy(statusMessage = "Status: ${status.status}$progress") }
                        }
                    }
                }

                _uiState.update { it.copy(statusMessage = "Downloading video…") }
                val videoBytes = withContext(Dispatchers.IO) {
                    repo.downloadVideo(videoUrl)
                }.getOrThrow()

                val file = File(context.cacheDir, "generated_${System.currentTimeMillis()}.mp4")
                withContext(Dispatchers.IO) {
                    FileOutputStream(file).use { it.write(videoBytes) }
                }

                _uiState.update {
                    it.copy(isLoading = false, statusMessage = "Done! Tap play to preview.", videoFile = file)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, statusMessage = "", errorMessage = e.message ?: "Something went wrong.")
                }
            }
        }
    }

    private fun encodeImageToDataUri(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:$mimeType;base64,$base64"
    }

    /** Saves the generated video into the device's Movies/AIVideoGen folder. */
    fun saveToGallery(context: Context) {
        val file = _uiState.value.videoFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AIVideoGen")
                    }
                }

                val resolver = context.contentResolver
                val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                val destUri = resolver.insert(collection, values)

                if (destUri == null) {
                    _uiState.update { it.copy(statusMessage = "Could not save video.") }
                    return@launch
                }

                resolver.openOutputStream(destUri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }

                _uiState.update { it.copy(statusMessage = "Saved to Movies/AIVideoGen 🎬") }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Save failed: ${e.message}") }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
