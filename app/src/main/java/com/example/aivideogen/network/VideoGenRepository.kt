package com.example.aivideogen.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Talks to an AI image-to-video generation API.
 *
 * This is wired up for Runway ML's API (https://docs.dev.runwayml.com/).
 * If you use a different provider (e.g. Luma, Kling, Pika), update:
 *  - BASE_URL
 *  - the headers in [authorizedRequestBuilder]
 *  - the JSON field names in [ImageToVideoRequest] / [TaskStatusResponse]
 *
 * Always check the provider's current docs - generation APIs change often.
 */
class VideoGenRepository(private val apiKey: String) {

    companion object {
        private const val BASE_URL = "https://api.dev.runwayml.com/v1"
        private const val API_VERSION = "2024-11-06"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private fun authorizedRequestBuilder(url: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("X-Runway-Version", API_VERSION)
    }

    /**
     * Submits an image + text prompt to the API and returns the generation task ID.
     *
     * @param imageDataUri a data URI like "data:image/jpeg;base64,...."
     * @param prompt the text prompt describing how the video should look/move
     */
    fun createImageToVideoTask(imageDataUri: String, prompt: String): Result<String> {
        return try {
            val requestAdapter = moshi.adapter(ImageToVideoRequest::class.java)
            val json = requestAdapter.toJson(
                ImageToVideoRequest(promptImage = imageDataUri, promptText = prompt)
            )

            val request = authorizedRequestBuilder("$BASE_URL/image_to_video")
                .addHeader("Content-Type", "application/json")
                .post(json.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(
                        Exception("API error (${response.code}): ${extractErrorMessage(bodyString)}")
                    )
                }
                val adapter = moshi.adapter(TaskCreatedResponse::class.java)
                val parsed = adapter.fromJson(bodyString)
                    ?: return Result.failure(Exception("Unexpected response: $bodyString"))
                Result.success(parsed.id)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Polls the status of a previously created task. */
    fun pollTask(taskId: String): Result<TaskStatusResponse> {
        return try {
            val request = authorizedRequestBuilder("$BASE_URL/tasks/$taskId").build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(
                        Exception("API error (${response.code}): ${extractErrorMessage(bodyString)}")
                    )
                }
                val adapter = moshi.adapter(TaskStatusResponse::class.java)
                val parsed = adapter.fromJson(bodyString)
                    ?: return Result.failure(Exception("Unexpected response: $bodyString"))
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Downloads the finished video file's bytes from its URL. */
    fun downloadVideo(url: String): Result<ByteArray> {
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(Exception("Download failed (${response.code})"))
                }
                val bytes = response.body?.bytes()
                    ?: return Result.failure(Exception("Empty video response"))
                Result.success(bytes)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractErrorMessage(bodyString: String): String {
        return try {
            val adapter = moshi.adapter(ApiErrorResponse::class.java)
            val parsed = adapter.fromJson(bodyString)
            parsed?.message ?: parsed?.error ?: bodyString
        } catch (e: Exception) {
            bodyString
        }
    }
}
