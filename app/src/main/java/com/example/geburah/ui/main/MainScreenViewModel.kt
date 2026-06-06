package com.example.geburah.ui.main

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.geburah.data.DownloadRepository
import com.example.geburah.data.api.CobaltPickerItem
import com.example.geburah.data.api.CobaltRequest
import com.example.geburah.data.db.DownloadEntity
import com.example.geburah.data.worker.DownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class PickerState(
    val downloadId: Int,
    val items: List<CobaltPickerItem>
)

class MainScreenViewModel(
    application: Application,
    private val repository: DownloadRepository
) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val sharedPrefs = context.getSharedPreferences("geburah_prefs", Context.MODE_PRIVATE)

    // UI state streams
    val allDownloads: StateFlow<List<DownloadEntity>> = repository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _urlInput = MutableStateFlow("")
    val urlInput = _urlInput.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage = _errorMessage.asStateFlow()

    private val _pickerState = MutableStateFlow<PickerState?>(null)
    val pickerState = _pickerState.asStateFlow()

    // Settings state streams
    private val _apiUrl = MutableStateFlow(sharedPrefs.getString("api_url", "https://api.cobalt.tools") ?: "https://api.cobalt.tools")
    val apiUrl = _apiUrl.asStateFlow()

    private val _videoQuality = MutableStateFlow(sharedPrefs.getString("video_quality", "1080") ?: "1080")
    val videoQuality = _videoQuality.asStateFlow()

    private val _audioOnly = MutableStateFlow(sharedPrefs.getBoolean("audio_only", false))
    val audioOnly = _audioOnly.asStateFlow()

    fun updateUrlInput(url: String) {
        _urlInput.value = url
    }

    fun setApiUrl(url: String) {
        _apiUrl.value = url
        sharedPrefs.edit().putString("api_url", url).apply()
    }

    fun setVideoQuality(quality: String) {
        _videoQuality.value = quality
        sharedPrefs.edit().putString("video_quality", quality).apply()
    }

    fun setAudioOnly(audioOnly: Boolean) {
        _audioOnly.value = audioOnly
        sharedPrefs.edit().putBoolean("audio_only", audioOnly).apply()
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun startDownload(url: String) {
        if (url.isBlank()) {
            _errorMessage.value = "URL cannot be empty!"
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            _errorMessage.value = null
            _pickerState.value = null

            val platform = extractPlatform(url)
            val downloadMode = if (_audioOnly.value) "audio" else "auto"

            // Insert temporary pending item to database to get a unique download ID
            val initialEntity = DownloadEntity(
                sourceUrl = url,
                downloadUrl = "",
                title = "Parsing URL...",
                filePath = "",
                fileSize = 0L,
                status = "PENDING",
                progress = 0,
                mimeType = if (_audioOnly.value) "audio/mp3" else "video/mp4",
                platform = platform
            )
            val dbId = repository.insertDownload(initialEntity).toInt()

            try {
                val cobaltRequest = CobaltRequest(
                    url = url,
                    videoQuality = _videoQuality.value,
                    downloadMode = downloadMode
                )

                val response = repository.fetchCobaltLink(_apiUrl.value, cobaltRequest)

                when (response.status) {
                    "redirect", "tunnel" -> {
                        val downloadUrl = response.url
                        if (downloadUrl != null) {
                            val mimeType = if (_audioOnly.value) "audio/mp3" else "video/mp4"
                            val fileName = generateFileName(platform, mimeType)
                            
                            // Update details and start work
                            val updatedEntity = initialEntity.copy(
                                id = dbId,
                                downloadUrl = downloadUrl,
                                title = fileName,
                                mimeType = mimeType,
                                status = "DOWNLOADING"
                            )
                            repository.updateDownload(updatedEntity)
                            enqueueDownload(dbId, downloadUrl, fileName, mimeType)
                            
                            // Clear input on success
                            _urlInput.value = ""
                        } else {
                            repository.updateProgress(dbId, 0, "FAILED")
                            _errorMessage.value = "No media URL returned by API."
                        }
                        _isLoading.value = false
                    }
                    "picker" -> {
                        val items = response.picker ?: emptyList()
                        if (items.isNotEmpty()) {
                            _pickerState.value = PickerState(dbId, items)
                            // Update UI state in database
                            val updatedEntity = initialEntity.copy(
                                id = dbId,
                                title = "Select media from options",
                                status = "PENDING"
                            )
                            repository.updateDownload(updatedEntity)
                        } else {
                            repository.updateProgress(dbId, 0, "FAILED")
                            _errorMessage.value = "Option list is empty."
                        }
                        _isLoading.value = false
                    }
                    "error" -> {
                        val errorText = response.text ?: "Unknown Cobalt error."
                        val updatedEntity = initialEntity.copy(
                            id = dbId,
                            title = "Error: $errorText",
                            status = "FAILED"
                        )
                        repository.updateDownload(updatedEntity)
                        _errorMessage.value = errorText
                        _isLoading.value = false
                    }
                    else -> {
                        repository.updateProgress(dbId, 0, "FAILED")
                        _errorMessage.value = "Unhandled API response status: ${response.status}"
                        _isLoading.value = false
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val updatedEntity = initialEntity.copy(
                    id = dbId,
                    title = "Connection Error",
                    status = "FAILED"
                )
                repository.updateDownload(updatedEntity)
                _errorMessage.value = "Failed to connect to API server: ${e.message}"
                _isLoading.value = false
            }
        }
    }

    fun selectPickerItem(item: CobaltPickerItem) {
        val picker = _pickerState.value ?: return
        val dbId = picker.downloadId
        _pickerState.value = null

        viewModelScope.launch(Dispatchers.IO) {
            val platform = extractPlatform(item.url)
            val mimeType = if (item.type == "photo") "image/jpeg" else "video/mp4"
            val fileName = generateFileName(platform, mimeType)

            // Update record in Room Database
            repository.updateProgress(dbId, 0, "DOWNLOADING")
            val record = DownloadEntity(
                id = dbId,
                sourceUrl = item.url,
                downloadUrl = item.url,
                title = fileName,
                filePath = "",
                fileSize = 0L,
                status = "DOWNLOADING",
                progress = 0,
                mimeType = mimeType,
                platform = platform,
                thumbnailUrl = item.thumb
            )
            repository.updateDownload(record)

            // Start Worker
            enqueueDownload(dbId, item.url, fileName, mimeType)
            
            // Clear input on success
            _urlInput.value = ""
        }
    }

    fun cancelPickerSelection() {
        val picker = _pickerState.value ?: return
        val dbId = picker.downloadId
        _pickerState.value = null

        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteDownload(dbId)
        }
    }

    fun deleteDownload(id: Int, filePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteDownload(id)
            if (filePath.isNotEmpty()) {
                val file = File(filePath)
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    private fun enqueueDownload(id: Int, downloadUrl: String, fileName: String, mimeType: String) {
        val workRequest = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_DOWNLOAD_ID to id,
                    DownloadWorker.KEY_DOWNLOAD_URL to downloadUrl,
                    DownloadWorker.KEY_FILE_NAME to fileName,
                    DownloadWorker.KEY_MIME_TYPE to mimeType
                )
            )
            .build()
        WorkManager.getInstance(context).enqueue(workRequest)
    }

    private fun extractPlatform(url: String): String {
        return when {
            url.contains("youtube.com") || url.contains("youtu.be") -> "youtube"
            url.contains("instagram.com") -> "instagram"
            url.contains("tiktok.com") -> "tiktok"
            else -> "other"
        }
    }

    private fun generateFileName(platform: String, mimeType: String): String {
        val extension = when {
            mimeType.contains("video") -> "mp4"
            mimeType.contains("image") || mimeType.contains("photo") -> "jpg"
            mimeType.contains("audio") -> "mp3"
            else -> "mp4"
        }
        return "geburah_${platform}_${System.currentTimeMillis()}.$extension"
    }
}
