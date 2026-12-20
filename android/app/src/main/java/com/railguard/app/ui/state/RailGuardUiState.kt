package com.railguard.app.ui.state

import com.railguard.app.data.model.AlternativeRouteDto
import com.railguard.app.data.model.TrainStopDto
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.model.TripLegDto
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException

enum class RailGuardScreen {
    ADD_TRIP,
    TRIP_STATUS,
    PLAN_DETAIL
}

enum class AddTripTab {
    ADD_TRIP,
    SAVED_TRIPS
}

data class LegFormDraft(
    val trainNumber: String = "",
    val trainName: String? = null,
    val runningDays: List<String> = emptyList(),
    val stops: List<TrainStopDto> = emptyList(),
    val isCheckingTrain: Boolean = false,
    val trainValidationError: String? = null,
    val fromStation: String = "",
    val toStation: String = "",
    val journeyDate: String = LocalDate.now().toString()
) {
    val isTrainVerified: Boolean
        get() = !trainName.isNullOrBlank() && stops.isNotEmpty()

    fun stopDisplayName(code: String): String {
        val stop = stops.firstOrNull { it.code.equals(code, ignoreCase = true) }
        return if (stop != null) "${stop.code} · ${stop.name}" else code
    }

    fun validBoardingDaysForFrom(): List<String> {
        if (fromStation.isBlank() || stops.isEmpty()) return emptyList()
        val stop = stops.firstOrNull { it.code.equals(fromStation, ignoreCase = true) }
            ?: return emptyList()
        val stopValidDays = stop.validBoardingDays.orEmpty()
        if (stopValidDays.isNotEmpty()) {
            return stopValidDays
        }
        val safeRunningDays = runningDays.orEmpty()
        if (safeRunningDays.isEmpty()) return emptyList()
        val shift = (stop.day - 1).coerceAtLeast(0)
        return safeRunningDays.mapNotNull { day ->
            val idx = SHORT_WEEKDAYS.indexOfFirst { it.equals(day.take(3), ignoreCase = true) }
            if (idx >= 0) SHORT_WEEKDAYS[(idx + shift) % 7] else null
        }.distinct()
    }

    fun weekdayErrorOrNull(): String? {
        val validDays = validBoardingDaysForFrom().orEmpty()
        if (validDays.isEmpty() || validDays.size == 7) return null
        val trimmedDate = journeyDate.trim()
        if (trimmedDate.isEmpty()) return null
        val parsed = try {
            LocalDate.parse(trimmedDate)
        } catch (_: DateTimeParseException) {
            return null
        }
        val dayShort = dayOfWeekToShort(parsed.dayOfWeek)
        if (validDays.any { it.equals(dayShort, ignoreCase = true) }) {
            return null
        }
        val dayFull = dayOfWeekToFull(parsed.dayOfWeek)
        return "Train $trainNumber does not stop at $fromStation on $dayFull. Valid: ${validDays.joinToString(", ")}."
    }

    fun nextValidDateSuggestion(fromDate: LocalDate = LocalDate.now()): String? {
        val validDays = validBoardingDaysForFrom().orEmpty()
        if (validDays.isEmpty()) return null
        for (offset in 0..7L) {
            val candidate = fromDate.plusDays(offset)
            val shortDay = dayOfWeekToShort(candidate.dayOfWeek)
            if (validDays.any { it.equals(shortDay, ignoreCase = true) }) {
                return candidate.toString()
            }
        }
        return null
    }

    private companion object {
        val SHORT_WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        fun dayOfWeekToShort(dow: DayOfWeek): String = when (dow) {
            DayOfWeek.MONDAY -> "Mon"
            DayOfWeek.TUESDAY -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY -> "Thu"
            DayOfWeek.FRIDAY -> "Fri"
            DayOfWeek.SATURDAY -> "Sat"
            DayOfWeek.SUNDAY -> "Sun"
        }

        fun dayOfWeekToFull(dow: DayOfWeek): String = when (dow) {
            DayOfWeek.MONDAY -> "Monday"
            DayOfWeek.TUESDAY -> "Tuesday"
            DayOfWeek.WEDNESDAY -> "Wednesday"
            DayOfWeek.THURSDAY -> "Thursday"
            DayOfWeek.FRIDAY -> "Friday"
            DayOfWeek.SATURDAY -> "Saturday"
            DayOfWeek.SUNDAY -> "Sunday"
        }
    }
}

data class RailGuardUiState(
    val activeScreen: RailGuardScreen = RailGuardScreen.ADD_TRIP,
    val addTripTab: AddTripTab = AddTripTab.ADD_TRIP,
    val tripName: String = "",
    val legDrafts: List<LegFormDraft> = listOf(LegFormDraft()),
    val savedTrips: List<TripDto> = emptyList(),
    val isLoadingSavedTrips: Boolean = false,
    val currentTrip: TripDto? = null,
    val activeLegIndex: Int = 0,
    val activePlan: AlternativeRouteDto? = null,
    val isCreatingTrip: Boolean = false,
    val isRefreshingTrip: Boolean = false,
    val isChoosingPlan: Boolean = false,
    val loadingAlternativesLegIndex: Int? = null,
    val alternativesLoadedTick: Int = 0,
    val errorMessage: String? = null
) {
    val isBusy: Boolean
        get() = isCreatingTrip || isRefreshingTrip || isChoosingPlan || loadingAlternativesLegIndex != null
}

fun remainingAlternativeLegs(
    legs: List<TripLegDto>,
    selectedLegIndex: Int
): List<TripLegDto> = legs.filter { leg ->
    leg.legIndex > 0 && leg.legIndex != selectedLegIndex
}
