package com.example.geburah.data.api

import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

interface CobaltApiService {
    @Headers("Accept: application/json", "Content-Type: application/json")
    @POST("/")
    suspend fun getDownloadLink(@Body request: CobaltRequest): CobaltResponse
}
