package com.railguard.app.data.remote

import com.railguard.app.data.model.CreateTripRequest
import com.railguard.app.data.model.HealthResponse
import com.railguard.app.data.model.LegAlternativesResponse
import com.railguard.app.data.model.ListTripsResponse
import com.railguard.app.data.model.SelectRouteRequest
import com.railguard.app.data.model.SimulateDelayRequest
import com.railguard.app.data.model.TrainScheduleResponse
import com.railguard.app.data.model.TripDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface RailGuardApiService {

    @GET("health")
    suspend fun getHealth(): Response<HealthResponse>

    @GET("trains/{train_number}")
    suspend fun validateTrain(
        @Path("train_number") trainNumber: String
    ): Response<TrainScheduleResponse>

    @GET("trips")
    suspend fun listTrips(): Response<ListTripsResponse>

    @POST("trips")
    suspend fun createTrip(
        @Body request: CreateTripRequest
    ): Response<TripDto>

    @GET("trips/{trip_id}")
    suspend fun getTrip(
        @Path("trip_id") tripId: String
    ): Response<TripDto>

    @POST("trips/{trip_id}/simulate-delay")
    suspend fun simulateDelay(
        @Path("trip_id") tripId: String,
        @Body request: SimulateDelayRequest = SimulateDelayRequest(delayMinutes = 90)
    ): Response<TripDto>

    @POST("trips/{trip_id}/select-route")
    suspend fun selectRoute(
        @Path("trip_id") tripId: String,
        @Body request: SelectRouteRequest
    ): Response<TripDto>

    @GET("trips/{trip_id}/legs/{leg_index}/alternatives")
    suspend fun getLegAlternatives(
        @Path("trip_id") tripId: String,
        @Path("leg_index") legIndex: Int
    ): Response<LegAlternativesResponse>
}
