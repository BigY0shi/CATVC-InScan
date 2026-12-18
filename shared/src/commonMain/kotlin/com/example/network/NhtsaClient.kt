package com.example.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NhtsaResponse(
    @SerialName("Count") val count: Int,
    @SerialName("Message") val message: String,
    @SerialName("SearchCriteria") val searchCriteria: String? = null,
    @SerialName("Results") val results: List<NhtsaVinDetails>
)

@Serializable
data class NhtsaVinDetails(
    @SerialName("Make") val make: String? = null,
    @SerialName("Model") val model: String? = null,
    @SerialName("ModelYear") val modelYear: String? = null,
    @SerialName("VehicleType") val vehicleType: String? = null,
    @SerialName("BodyClass") val bodyClass: String? = null,
    @SerialName("DisplacementCC") val displacementCC: String? = null,
    @SerialName("EngineHP") val engineHP: String? = null,
    @SerialName("DriveType") val driveType: String? = null,
    @SerialName("ErrorCode") val errorCode: String? = null,
    @SerialName("ErrorText") val errorText: String? = null
)

// NHTSA's free VIN decoder (vPIC). Network and server failures are thrown, not swallowed, so the
// caller can tell "no connection" (an IOException) apart from "NHTSA doesn't know this VIN" (null).
object NhtsaClient {
    private const val BASE_URL = "https://vpic.nhtsa.dot.gov/"
    private val json = Json { ignoreUnknownKeys = true }
    private val http by lazy {
        HttpClient(platformHttpEngine()) {
            install(HttpTimeout) { connectTimeoutMillis = 15_000; requestTimeoutMillis = 30_000; socketTimeoutMillis = 15_000 }
            expectSuccess = false
        }
    }

    suspend fun decodeVinDetails(vin: String): NhtsaVinDetails? {
        val response = http.get(BASE_URL + "api/vehicles/DecodeVinValues/" + vin.encodeURLPathPart()) { parameter("format", "json") }
        if (!response.status.isSuccess()) throw IllegalStateException("NHTSA answered ${response.status.value}")
        return json.decodeFromString(NhtsaResponse.serializer(), response.bodyAsText()).results.firstOrNull()
    }
}
