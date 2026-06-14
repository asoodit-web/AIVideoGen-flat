package com.example.aivideogen.network

/**
 * Request body for creating an image-to-video generation task.
 * Matches the Runway ML "image_to_video" endpoint shape.
 */
data class ImageToVideoRequest(
    val promptImage: String,
    val promptText: String,
    val model: String = "gen3a_turbo",
    val duration: Int = 5,
    val ratio: String = "1280:768"
)

/** Response returned right after a task is created. */
data class TaskCreatedResponse(
    val id: String
)

/** Response returned while polling a task's status. */
data class TaskStatusResponse(
    val id: String,
    val status: String,
    val progress: Double? = null,
    val output: List<String>? = null,
    val failure: String? = null,
    val failureCode: String? = null
)

/** Generic error envelope some APIs return. */
data class ApiErrorResponse(
    val error: String? = null,
    val message: String? = null
)
