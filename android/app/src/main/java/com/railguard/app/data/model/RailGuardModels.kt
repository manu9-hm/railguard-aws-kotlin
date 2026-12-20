package com.railguard.app.data.model

import com.google.gson.annotations.SerializedName
import java.time.LocalDate

enum class TripStatus {
    SCHEDULED,
    ON_TIME,
    DELAYED,
    CRITICAL,
    REROUTED,
    UNKNOWN;

    val shortLabel: String
        get() = when (this) {
            SCHEDULED -> "Scheduled"
            ON_TIME -> "On Time"
            DELAYED -> "Delayed"
            CRITICAL -> "Critical"
            REROUTED -> "Rerouted"
            UNKNOWN -> "Tracking"
        }

    companion object {
        fun fromRaw(raw: String?): TripStatus = when (raw?.uppercase()) {
            "SCHEDULED" -> SCHEDULED
            "ON_TIME" -> ON_TIME
            "DELAYED" -> DELAYED
            "CRITICAL" -> CRITICAL
            "REROUTED" -> REROUTED
            else -> UNKNOWN
        }
    }
}

data class HealthResponse(
    @SerializedName("status") val status: String,
    @SerializedName("service") val service: String
)

data class TrainStopDto(
    @SerializedName("stop_index") val stopIndex: Int = 0,
    @SerializedName("code") val code: String,
    @SerializedName("name") val name: String,
    @SerializedName("day") val day: Int = 1,
    @SerializedName("arrival_time") val arrivalTime: String? = null,
    @SerializedName("departure_time") val departureTime: String? = null,
    @SerializedName("valid_boarding_days") val validBoardingDays: List<String>? = emptyList()
)

data class TrainScheduleResponse(
    @SerializedName("valid") val valid: Boolean = false,
    @SerializedName("train_number") val trainNumber: String = "",
    @SerializedName("train_name") val trainName: String = "",
    @SerializedName("running_days") val runningDays: List<String>? = emptyList(),
    @SerializedName("stops") val stops: List<TrainStopDto>? = emptyList(),
    @SerializedName("error") val error: String? = null
)

data class LegInputDto(
    @SerializedName("train_number") val trainNumber: String,
    @SerializedName("from_station") val fromStation: String,
    @SerializedName("to_station") val toStation: String,
    @SerializedName("journey_date") val journeyDate: String
)

data class CreateTripRequest(
    @SerializedName("trip_name") val tripName: String? = null,
    @SerializedName("legs") val legs: List<LegInputDto>,
    @SerializedName("user_id") val userId: String? = null
)

data class SimulateDelayRequest(
    @SerializedName("delay_minutes") val delayMinutes: Int = 90,
    @SerializedName("leg_index") val legIndex: Int = 0
)

data class SelectRouteRequest(
    @SerializedName("route_id") val routeId: String,
    @SerializedName("leg_index") val legIndex: Int = 0
)

data class ListTripsResponse(
    @SerializedName("trips") val trips: List<TripDto>? = emptyList(),
    @SerializedName("count") val count: Int = 0
)

data class LiveStatusDto(
    @SerializedName("train_number") val trainNumber: String,
    @SerializedName("date") val date: String,
    @SerializedName("status") val status: String,
    @SerializedName("delay_minutes") val delayMinutes: Int,
    @SerializedName("current_station") val currentStation: String?,
    @SerializedName("message") val message: String?,
    @SerializedName("source") val source: String?,
    @SerializedName("fetched_at") val fetchedAt: String?
)

data class AlternativeRouteDto(
    @SerializedName("route_id") val routeId: String,
    @SerializedName("service_name") val serviceName: String,
    @SerializedName("train_number") val trainNumber: String? = null,
    @SerializedName("from_station") val fromStation: String,
    @SerializedName("to_station") val toStation: String,
    @SerializedName("via_hub") val viaHub: String? = null,
    @SerializedName("mode") val mode: String,
    @SerializedName("departure_in_minutes") val departureInMinutes: Int,
    @SerializedName("estimated_duration_minutes") val estimatedDurationMinutes: Int,
    @SerializedName("estimated_time_saved_minutes") val estimatedTimeSavedMinutes: Int,
    @SerializedName("stops_count") val stopsCount: Int = 0,
    @SerializedName("confidence_score") val confidenceScore: Int = 0,
    @SerializedName("basis") val basis: String? = null,
    @SerializedName("reason") val reason: String? = null
) {
    val displayBasis: String?
        get() = basis?.takeIf { it.isNotBlank() } ?: reason?.takeIf { it.isNotBlank() }
}

data class TripLegDto(
    @SerializedName("leg_index") val legIndex: Int = 0,
    @SerializedName("train_number") val trainNumber: String,
    @SerializedName("train_name") val trainName: String? = null,
    @SerializedName("from_station") val fromStation: String,
    @SerializedName("to_station") val toStation: String,
    @SerializedName("journey_date") val journeyDate: String,
    @SerializedName("valid_boarding_days") val validBoardingDays: List<String>? = emptyList(),
    @SerializedName("status") val status: String = "ON_TIME",
    @SerializedName("delay_minutes") val delayMinutes: Int = 0,
    @SerializedName("current_delay_minutes") val currentDelayMinutes: Int? = null,
    @SerializedName("boarding_delay_minutes") val boardingDelayMinutes: Int? = null,
    @SerializedName("boarding_delay_estimated") val boardingDelayEstimated: Boolean? = null,
    @SerializedName("estimated_boarding_time") val estimatedBoardingTime: String? = null,
    @SerializedName("current_station") val currentStation: String? = null,
    @SerializedName("simulated") val simulated: Boolean = false,
    @SerializedName("disruption_reason") val disruptionReason: String? = null,
    @SerializedName("recovery_message") val recoveryMessage: String? = null,
    @SerializedName("alternative_routes") val alternativeRoutes: List<AlternativeRouteDto>? = null,
    @SerializedName("selected_route") val selectedRoute: AlternativeRouteDto? = null
) {
    val isFutureDated: Boolean
        get() = try {
            LocalDate.parse(journeyDate).isAfter(LocalDate.now())
        } catch (_: Exception) {
            false
        }

    val displayStatus: TripStatus
        get() {
            val parsed = TripStatus.fromRaw(status)
            if (isFutureDated && parsed != TripStatus.REROUTED) {
                return TripStatus.SCHEDULED
            }
            return parsed
        }

    val displayLocation: String
        get() = when {
            displayStatus == TripStatus.SCHEDULED -> "Upcoming"
            displayStatus == TripStatus.REROUTED && !selectedRoute?.viaHub.isNullOrBlank() ->
                "Via ${selectedRoute!!.viaHub}"
            displayStatus == TripStatus.REROUTED -> "Direct"
            !currentStation.isNullOrBlank() -> currentStation
            legIndex > 0 -> "Upcoming"
            else -> "In Transit"
        }

    val resolvedCurrentDelayMinutes: Int
        get() = if (displayStatus == TripStatus.SCHEDULED) {
            0
        } else {
            currentDelayMinutes ?: delayMinutes
        }

    val resolvedBoardingDelayMinutes: Int
        get() = if (displayStatus == TripStatus.SCHEDULED) {
            0
        } else {
            boardingDelayMinutes ?: delayMinutes
        }

    val currentDelayDisplay: String
        get() {
            if (displayStatus == TripStatus.SCHEDULED) return "Scheduled"
            val delay = resolvedCurrentDelayMinutes
            val station = currentStation?.trim().takeIf {
                !it.isNullOrBlank() && it != "Upcoming" && it != "In Transit"
            }
            return when {
                delay > 0 && station != null -> "+${delay}m at $station"
                delay > 0 -> "+${delay}m"
                station != null -> "0m at $station"
                else -> "On time"
            }
        }

    val boardingDelayDisplay: String
        get() {
            val eta = estimatedBoardingTime?.trim()?.takeIf { it.isNotBlank() }
            if (displayStatus == TripStatus.SCHEDULED) {
                return eta ?: "Scheduled"
            }
            val delay = resolvedBoardingDelayMinutes
            return when {
                delay > 0 && eta != null -> "+${delay}m · $eta"
                delay > 0 -> "+${delay}m"
                eta != null -> "On time · $eta"
                else -> "On time"
            }
        }
}

data class TripDto(
    @SerializedName("trip_id") val tripId: String,
    @SerializedName("trip_name") val tripName: String? = null,
    @SerializedName("train_number") val trainNumber: String = "",
    @SerializedName("train_name") val trainName: String? = null,
    @SerializedName("from_station") val fromStation: String = "",
    @SerializedName("to_station") val toStation: String = "",
    @SerializedName("journey_date") val journeyDate: String = "",
    @SerializedName("legs") val legs: List<TripLegDto>? = null,
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("status") val status: String = "ON_TIME",
    @SerializedName("delay_minutes") val delayMinutes: Int = 0,
    @SerializedName("simulated") val simulated: Boolean = false,
    @SerializedName("disruption_reason") val disruptionReason: String? = null,
    @SerializedName("recovery_message") val recoveryMessage: String? = null,
    @SerializedName("selected_route") val selectedRoute: AlternativeRouteDto? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("last_checked_at") val lastCheckedAt: String? = null,
    @SerializedName("live_status") val liveStatus: LiveStatusDto? = null,
    @SerializedName("alternative_routes") val alternativeRoutes: List<AlternativeRouteDto>? = null
) {
    val resolvedLegs: List<TripLegDto>
        get() = if (!legs.isNullOrEmpty()) {
            legs.sortedBy { it.legIndex }
        } else {
            listOf(
                TripLegDto(
                    legIndex = 0,
                    trainNumber = trainNumber,
                    trainName = trainName,
                    fromStation = fromStation,
                    toStation = toStation,
                    journeyDate = journeyDate,
                    status = status,
                    delayMinutes = delayMinutes,
                    currentStation = liveStatus?.currentStation,
                    simulated = simulated,
                    disruptionReason = disruptionReason,
                    recoveryMessage = recoveryMessage,
                    alternativeRoutes = alternativeRoutes,
                    selectedRoute = selectedRoute
                )
            )
        }

    val sequenceLabel: String
        get() {
            val ordered = resolvedLegs
            if (ordered.isEmpty()) return "$fromStation → $toStation"
            val stations = mutableListOf(ordered.first().fromStation)
            ordered.forEach { leg ->
                if (stations.lastOrNull() != leg.fromStation) {
                    stations.add(leg.fromStation)
                }
                stations.add(leg.toStation)
            }
            return stations.joinToString(" → ")
        }

    val displayStatus: TripStatus
        get() {
            val ordered = resolvedLegs
            if (ordered.isNotEmpty() && ordered.all { it.displayStatus == TripStatus.SCHEDULED }) {
                return TripStatus.SCHEDULED
            }
            val parsedStatus = TripStatus.fromRaw(status)
            if (parsedStatus == TripStatus.REROUTED || simulated) {
                return parsedStatus
            }
            return TripStatus.fromRaw(liveStatus?.status ?: status)
        }

    val displayDelayMinutes: Int
        get() = when {
            displayStatus == TripStatus.SCHEDULED -> 0
            simulated || displayStatus == TripStatus.REROUTED -> delayMinutes
            else -> liveStatus?.delayMinutes ?: delayMinutes
        }

    val delayedLeg: TripLegDto?
        get() = resolvedLegs.firstOrNull {
            it.displayStatus == TripStatus.CRITICAL || it.displayStatus == TripStatus.DELAYED
        }

    val defaultFocusLegIndex: Int
        get() = delayedLeg?.legIndex
            ?: resolvedLegs.firstOrNull { it.displayStatus != TripStatus.REROUTED }?.legIndex
            ?: 0

    val fastestAlternative: AlternativeRouteDto?
        get() = (delayedLeg ?: resolvedLegs.getOrNull(defaultFocusLegIndex))
            ?.alternativeRoutes
            ?.firstOrNull()
            ?: alternativeRoutes?.firstOrNull()
}

data class LegAlternativesResponse(
    @SerializedName("trip_id") val tripId: String,
    @SerializedName("leg_index") val legIndex: Int = 0,
    @SerializedName("earliest_boarding_date") val earliestBoardingDate: String? = null,
    @SerializedName("earliest_boarding_time") val earliestBoardingTime: String? = null,
    @SerializedName("alternative_routes") val alternativeRoutes: List<AlternativeRouteDto>? = emptyList(),
    @SerializedName("recovery_message") val recoveryMessage: String? = null
)

data class ApiErrorDto(
    @SerializedName("error") val error: String?
)
