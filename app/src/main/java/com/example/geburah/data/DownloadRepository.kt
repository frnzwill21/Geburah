package com.example.geburah.data

import com.example.geburah.data.api.CobaltApiService
import com.example.geburah.data.api.CobaltRequest
import com.example.geburah.data.api.CobaltResponse
import com.example.geburah.data.db.DownloadDao
import com.example.geburah.data.db.DownloadEntity
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json

class DownloadRepository(private val downloadDao: DownloadDao) {

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.getAllDownloads()

    suspend fun insertDownload(download: DownloadEntity): Long {
        return downloadDao.insertDownload(download)
    }

    suspend fun updateDownload(download: DownloadEntity) {
        downloadDao.updateDownload(download)
    }

    suspend fun updateProgress(id: Int, progress: Int, status: String) {
        downloadDao.updateProgress(id, progress, status)
    }

    suspend fun deleteDownload(id: Int) {
        downloadDao.deleteDownloadById(id)
    }

    // Dynamic API client builder based on user-configured API base URL
    fun getApiService(baseUrl: String): CobaltApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()

        val json = Json { ignoreUnknownKeys = true }
        
        // Ensure base URL starts with http:// or https://, and ends with a slash
        var formattedUrl = baseUrl.trim()
        if (!formattedUrl.startsWith("http://") && !formattedUrl.startsWith("https://")) {
            formattedUrl = "https://$formattedUrl"
        }
        if (!formattedUrl.endsWith("/")) {
            formattedUrl = "$formattedUrl/"
        }

        return Retrofit.Builder()
            .baseUrl(formattedUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CobaltApiService::class.java)
    }

    suspend fun fetchCobaltLink(apiUrl: String, request: CobaltRequest): CobaltResponse {
        val apiService = getApiService(apiUrl)
        return apiService.getDownloadLink(request)
    }
}
