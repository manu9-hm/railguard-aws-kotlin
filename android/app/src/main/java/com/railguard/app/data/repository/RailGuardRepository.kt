package com.railguard.app.data.repository

import com.google.gson.Gson
import com.railguard.app.data.model.ApiErrorDto
import com.railguard.app.data.model.CreateTripRequest
import com.railguard.app.data.model.HealthResponse
import com.railguard.app.data.model.LegAlternativesResponse
import com.railguard.app.data.model.LegInputDto
import com.railguard.app.data.model.SelectRouteRequest
import com.railguard.app.data.model.SimulateDelayRequest
import com.railguard.app.data.model.TrainScheduleResponse
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.remote.RailGuardApiService
import com.railguard.app.data.remote.RetrofitClient
import retrofit2.Response
import java.io.IOException

sealed interface NetworkResult<out T> {
    data class Success<T>(val data: T) : NetworkResult<T>
    data class Error(val message: String, val code: Int? = null) : NetworkResult<Nothing>
}

interface RailGuardRepository {
    suspend fun checkHealth(): NetworkResult<HealthResponse>
    suspend fun validateTrain(trainNumber: String): NetworkResult<TrainScheduleResponse>
    suspend fun listTrips(): NetworkResult<List<TripDto>>
    suspend fun createTrip(
        tripName: String?,
        legs: List<LegInputDto>
    ): NetworkResult<TripDto>
    suspend fun getTrip(tripId: String): NetworkResult<TripDto>
    suspend fun simulateDelay(
        tripId: String,
        delayMinutes: Int = 90,
        legIndex: Int = 0
    ): NetworkResult<TripDto>
    suspend fun selectRoute(
        tripId: String,
        routeId: String,
        legIndex: Int = 0
    ): NetworkResult<TripDto>
    suspend fun getLegAlternatives(
        tripId: String,
        legIndex: Int
    ): NetworkResult<LegAlternativesResponse>
}

class NetworkRailGuardRepository(
    private val apiService: RailGuardApiService = RetrofitClient.apiService,
    private val gson: Gson = Gson()
) : RailGuardRepository {

    override suspend fun checkHealth(): NetworkResult<HealthResponse> =
        safeApiCall { apiService.getHealth() }

    override suspend fun validateTrain(trainNumber: String): NetworkResult<TrainScheduleResponse> =
        safeApiCall { apiService.validateTrain(trainNumber.trim()) }

    override suspend fun listTrips(): NetworkResult<List<TripDto>> =
        when (val result = safeApiCall { apiService.listTrips() }) {
            is NetworkResult.Success -> NetworkResult.Success(result.data.trips.orEmpty())
            is NetworkResult.Error -> result
        }

    override suspend fun createTrip(
        tripName: String?,
        legs: List<LegInputDto>
    ): NetworkResult<TripDto> = safeApiCall {
        val cleanName = tripName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanLegs = legs.map {
            LegInputDto(
                trainNumber = it.trainNumber.trim(),
                fromStation = it.fromStation.trim().uppercase(),
                toStation = it.toStation.trim().uppercase(),
                journeyDate = it.journeyDate.trim()
            )
        }
        apiService.createTrip(CreateTripRequest(tripName = cleanName, legs = cleanLegs))
    }

    override suspend fun getTrip(tripId: String): NetworkResult<TripDto> =
        safeApiCall { apiService.getTrip(tripId) }

    override suspend fun simulateDelay(
        tripId: String,
        delayMinutes: Int,
        legIndex: Int
    ): NetworkResult<TripDto> = safeApiCall {
        apiService.simulateDelay(
            tripId,
            SimulateDelayRequest(delayMinutes = delayMinutes, legIndex = legIndex)
        )
    }

    override suspend fun selectRoute(
        tripId: String,
        routeId: String,
        legIndex: Int
    ): NetworkResult<TripDto> = safeApiCall {
        apiService.selectRoute(
            tripId,
            SelectRouteRequest(routeId = routeId, legIndex = legIndex)
        )
    }

    override suspend fun getLegAlternatives(
        tripId: String,
        legIndex: Int
    ): NetworkResult<LegAlternativesResponse> = safeApiCall {
        apiService.getLegAlternatives(tripId, legIndex)
    }

    private suspend fun <T> safeApiCall(call: suspend () -> Response<T>): NetworkResult<T> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    NetworkResult.Success(body)
                } else {
                    NetworkResult.Error("Empty response from server", response.code())
                }
            } else {
                val errorText = parseErrorBody(response.errorBody()?.string())
                    ?: "Request failed (${response.code()})"
                NetworkResult.Error(errorText, response.code())
            }
        } catch (_: IOException) {
            NetworkResult.Error("Network error: check your internet connection")
        } catch (e: Exception) {
            NetworkResult.Error(e.localizedMessage ?: "Unexpected error occurred")
        }
    }

    private fun parseErrorBody(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        return try {
            gson.fromJson(rawBody, ApiErrorDto::class.java)?.error?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
