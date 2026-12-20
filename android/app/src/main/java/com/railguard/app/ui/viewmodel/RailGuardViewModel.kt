package com.railguard.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.railguard.app.data.model.AlternativeRouteDto
import com.railguard.app.data.model.LegInputDto
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.repository.NetworkRailGuardRepository
import com.railguard.app.data.repository.NetworkResult
import com.railguard.app.data.repository.RailGuardRepository
import com.railguard.app.ui.state.AddTripTab
import com.railguard.app.ui.state.LegFormDraft
import com.railguard.app.ui.state.RailGuardScreen
import com.railguard.app.ui.state.RailGuardUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RailGuardViewModel(
    private val repository: RailGuardRepository = NetworkRailGuardRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(RailGuardUiState())
    val uiState: StateFlow<RailGuardUiState> = _uiState.asStateFlow()

    fun onTripNameChange(value: String) {
        _uiState.update { it.copy(tripName = value, errorMessage = null) }
    }

    fun onLegTrainNumberChange(index: Int, value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(5)
        var shouldAutoCheck = false

        updateLegDraft(index) { current ->
            val changed = current.trainNumber != digitsOnly
            if (changed) {
                shouldAutoCheck = digitsOnly.length == 5
                current.copy(
                    trainNumber = digitsOnly,
                    trainName = null,
                    runningDays = emptyList(),
                    stops = emptyList(),
                    trainValidationError = null,
                    fromStation = if (index > 0) current.fromStation else "",
                    toStation = ""
                )
            } else {
                current
            }
        }

        if (shouldAutoCheck) {
            checkTrain(index)
        }
    }

    fun checkTrain(index: Int) {
        val draft = _uiState.value.legDrafts.getOrNull(index) ?: return
        val trainNumber = draft.trainNumber.trim()
        if (trainNumber.length < 4) {
            updateLegDraft(index) {
                it.copy(trainValidationError = "Enter a valid 5-digit train number.")
            }
            return
        }
        if (draft.isCheckingTrain) return

        updateLegDraft(index) {
            it.copy(isCheckingTrain = true, trainValidationError = null)
        }

        viewModelScope.launch {
            when (val result = repository.validateTrain(trainNumber)) {
                is NetworkResult.Success -> {
                    val schedule = result.data
                    val safeStops = schedule.stops.orEmpty()
                    val safeRunningDays = schedule.runningDays.orEmpty()
                    if (!schedule.valid || safeStops.isEmpty()) {
                        updateLegDraft(index) {
                            it.copy(
                                isCheckingTrain = false,
                                trainName = null,
                                runningDays = emptyList(),
                                stops = emptyList(),
                                trainValidationError = schedule.error ?: "Train $trainNumber not found."
                            )
                        }
                        return@launch
                    }

                    updateLegDraft(index) { current ->
                        val stopCodes = safeStops.map { it.code.uppercase() }
                        val preservedFrom = current.fromStation.uppercase()
                            .takeIf { it in stopCodes }
                            ?: ""
                        val fromIdx = stopCodes.indexOf(preservedFrom)
                        val preservedTo = current.toStation.uppercase()
                            .takeIf { toCode ->
                                val toIdx = stopCodes.indexOf(toCode)
                                toIdx > fromIdx && fromIdx >= 0
                            }
                            ?: ""
                        val prefillError = if (
                            index > 0 &&
                            current.fromStation.isNotBlank() &&
                            preservedFrom.isEmpty()
                        ) {
                            "Train ${schedule.trainNumber} does not stop at ${current.fromStation}."
                        } else {
                            null
                        }

                        current.copy(
                            isCheckingTrain = false,
                            trainNumber = schedule.trainNumber,
                            trainName = schedule.trainName,
                            runningDays = safeRunningDays,
                            stops = safeStops,
                            fromStation = preservedFrom,
                            toStation = preservedTo,
                            trainValidationError = prefillError
                        )
                    }
                }

                is NetworkResult.Error -> {
                    updateLegDraft(index) {
                        it.copy(
                            isCheckingTrain = false,
                            trainName = null,
                            runningDays = emptyList(),
                            stops = emptyList(),
                            trainValidationError = result.message
                        )
                    }
                }
            }
        }
    }

    fun selectLegFromStation(index: Int, stationCode: String) {
        updateLegDraft(index) { current ->
            val cleanFrom = stationCode.trim().uppercase()
            val fromIdx = current.stops.indexOfFirst { it.code.equals(cleanFrom, ignoreCase = true) }
            val toIdx = current.stops.indexOfFirst { it.code.equals(current.toStation, ignoreCase = true) }
            val updatedTo = if (fromIdx >= 0 && toIdx > fromIdx) current.toStation else ""
            current.copy(
                fromStation = cleanFrom,
                toStation = updatedTo,
                trainValidationError = null
            )
        }
    }

    fun selectLegToStation(index: Int, stationCode: String) {
        updateLegDraft(index) { current ->
            val cleanTo = stationCode.trim().uppercase()
            val fromIdx = current.stops.indexOfFirst { it.code.equals(current.fromStation, ignoreCase = true) }
            val toIdx = current.stops.indexOfFirst { it.code.equals(cleanTo, ignoreCase = true) }
            if (fromIdx >= 0 && toIdx in 0..fromIdx) {
                current.copy(
                    trainValidationError = "Destination $cleanTo must come after ${current.fromStation}."
                )
            } else {
                current.copy(
                    toStation = cleanTo,
                    trainValidationError = null
                )
            }
        }
    }

    fun onLegJourneyDateChange(index: Int, value: String) {
        updateLegDraft(index) { it.copy(journeyDate = value) }
    }

    fun addNextLeg() {
        _uiState.update { state ->
            val lastLeg = state.legDrafts.lastOrNull()
            val nextDraft = LegFormDraft(
                fromStation = lastLeg?.toStation?.trim()?.uppercase().orEmpty(),
                journeyDate = lastLeg?.journeyDate?.takeIf { it.isNotBlank() }
                    ?: LegFormDraft().journeyDate
            )
            state.copy(
                legDrafts = state.legDrafts + nextDraft,
                errorMessage = null
            )
        }
    }

    fun removeLeg(index: Int) {
        _uiState.update { state ->
            if (state.legDrafts.size <= 1 || index !in state.legDrafts.indices) {
                return@update state
            }
            val updated = state.legDrafts.toMutableList().apply { removeAt(index) }
            state.copy(legDrafts = updated, errorMessage = null)
        }
    }

    fun selectAddTripTab(tab: AddTripTab) {
        _uiState.update { it.copy(addTripTab = tab, errorMessage = null) }
        if (tab == AddTripTab.SAVED_TRIPS) {
            loadSavedTrips()
        }
    }

    fun loadSavedTrips() {
        if (_uiState.value.isLoadingSavedTrips) return
        _uiState.update { it.copy(isLoadingSavedTrips = true, errorMessage = null) }

        viewModelScope.launch {
            when (val result = repository.listTrips()) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingSavedTrips = false,
                            savedTrips = result.data
                        )
                    }
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingSavedTrips = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun saveAndTrackTrip() {
        val state = _uiState.value
        if (state.isCreatingTrip) return

        val drafts = state.legDrafts
        for ((idx, leg) in drafts.withIndex()) {
            val legLabel = "Leg ${idx + 1}"
            val weekdayErr = leg.weekdayErrorOrNull()
            val err = when {
                leg.trainNumber.trim().isEmpty() -> "$legLabel: Enter a train number."
                !leg.isTrainVerified -> "$legLabel: Check and verify Train ${leg.trainNumber} first."
                leg.fromStation.trim().isEmpty() -> "$legLabel: Choose a boarding station."
                leg.toStation.trim().isEmpty() -> "$legLabel: Choose a destination station."
                !DATE_REGEX.matches(leg.journeyDate.trim()) ->
                    "$legLabel: Enter date as YYYY-MM-DD."
                weekdayErr != null -> "$legLabel: $weekdayErr"
                else -> {
                    val fromIdx = leg.stops.indexOfFirst {
                        it.code.equals(leg.fromStation, ignoreCase = true)
                    }
                    val toIdx = leg.stops.indexOfFirst {
                        it.code.equals(leg.toStation, ignoreCase = true)
                    }
                    if (fromIdx < 0 || toIdx <= fromIdx) {
                        "$legLabel: Destination must come after boarding station."
                    } else {
                        null
                    }
                }
            }
            if (err != null) {
                _uiState.update { it.copy(errorMessage = err) }
                return
            }
        }

        val legInputs = drafts.map {
            LegInputDto(
                trainNumber = it.trainNumber.trim(),
                fromStation = it.fromStation.trim().uppercase(),
                toStation = it.toStation.trim().uppercase(),
                journeyDate = it.journeyDate.trim()
            )
        }

        _uiState.update { it.copy(isCreatingTrip = true, errorMessage = null) }

        viewModelScope.launch {
            when (val result = repository.createTrip(state.tripName, legInputs)) {
                is NetworkResult.Success -> {
                    val created = result.data
                    _uiState.update { current ->
                        current.copy(
                            isCreatingTrip = false,
                            currentTrip = created,
                            activeLegIndex = created.defaultFocusLegIndex,
                            activePlan = null,
                            alternativesLoadedTick = 0,
                            savedTrips = upsertTrip(current.savedTrips, created),
                            activeScreen = RailGuardScreen.TRIP_STATUS,
                            errorMessage = null
                        )
                    }
                    refreshTrip()
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCreatingTrip = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun openSavedTrip(trip: TripDto) {
        _uiState.update {
            it.copy(
                activeScreen = RailGuardScreen.TRIP_STATUS,
                currentTrip = trip,
                activeLegIndex = trip.defaultFocusLegIndex,
                activePlan = null,
                alternativesLoadedTick = 0,
                errorMessage = null
            )
        }
        refreshTrip()
    }

    fun selectLeg(legIndex: Int) {
        val legs = _uiState.value.currentTrip?.resolvedLegs.orEmpty()
        if (legs.none { it.legIndex == legIndex }) return
        _uiState.update {
            it.copy(
                activeLegIndex = legIndex,
                activePlan = null,
                errorMessage = null
            )
        }
    }

    fun loadAlternativesForLeg(legIndex: Int) {
        val trip = _uiState.value.currentTrip ?: return
        val legs = trip.resolvedLegs
        if (legs.none { it.legIndex == legIndex }) return
        if (_uiState.value.loadingAlternativesLegIndex != null) return

        _uiState.update {
            it.copy(
                activeLegIndex = legIndex,
                loadingAlternativesLegIndex = legIndex,
                activePlan = null,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            when (val result = repository.getLegAlternatives(trip.tripId, legIndex)) {
                is NetworkResult.Success -> {
                    val payload = result.data
                    val routes = payload.alternativeRoutes.orEmpty()
                    _uiState.update { current ->
                        val baseTrip = current.currentTrip ?: trip
                        val updatedLegs = baseTrip.resolvedLegs.map { leg ->
                            if (leg.legIndex == legIndex) {
                                leg.copy(
                                    alternativeRoutes = routes,
                                    recoveryMessage = payload.recoveryMessage
                                )
                            } else {
                                leg
                            }
                        }
                        val updatedTrip = baseTrip.copy(
                            legs = updatedLegs,
                            alternativeRoutes = if (legIndex == 0) routes else baseTrip.alternativeRoutes,
                            recoveryMessage = if (legIndex == 0) payload.recoveryMessage else baseTrip.recoveryMessage
                        )
                        current.copy(
                            loadingAlternativesLegIndex = null,
                            alternativesLoadedTick = current.alternativesLoadedTick + 1,
                            currentTrip = updatedTrip,
                            activeLegIndex = legIndex,
                            savedTrips = upsertTrip(current.savedTrips, updatedTrip),
                            errorMessage = null
                        )
                    }
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            loadingAlternativesLegIndex = null,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun refreshTrip() {
        val tripId = _uiState.value.currentTrip?.tripId ?: return
        if (_uiState.value.isRefreshingTrip) return

        _uiState.update { it.copy(isRefreshingTrip = true, errorMessage = null) }

        viewModelScope.launch {
            when (val result = repository.getTrip(tripId)) {
                is NetworkResult.Success -> {
                    val refreshed = result.data
                    _uiState.update { current ->
                        val resolvedLegs = refreshed.resolvedLegs
                        val focusedLeg = resolvedLegs.firstOrNull { it.legIndex == current.activeLegIndex }
                            ?: resolvedLegs.firstOrNull()
                        val clampedIndex = focusedLeg?.legIndex ?: 0
                        val legRoutes = focusedLeg?.alternativeRoutes.orEmpty()
                        val updatedPlan = current.activePlan?.let { existingPlan ->
                            legRoutes.firstOrNull { it.routeId == existingPlan.routeId }
                                ?: existingPlan
                        }
                        current.copy(
                            isRefreshingTrip = false,
                            currentTrip = refreshed,
                            activeLegIndex = clampedIndex,
                            activePlan = updatedPlan,
                            savedTrips = upsertTrip(current.savedTrips, refreshed),
                            errorMessage = null
                        )
                    }
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRefreshingTrip = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun openPlanDetail(route: AlternativeRouteDto) {
        _uiState.update {
            it.copy(
                activePlan = route,
                activeScreen = RailGuardScreen.PLAN_DETAIL,
                errorMessage = null
            )
        }
    }

    fun chooseCurrentPlan() {
        val state = _uiState.value
        val tripId = state.currentTrip?.tripId ?: return
        val plan = state.activePlan ?: return
        if (state.isChoosingPlan) return
        val legIndex = state.activeLegIndex

        _uiState.update { it.copy(isChoosingPlan = true, errorMessage = null) }

        viewModelScope.launch {
            when (val result = repository.selectRoute(tripId, plan.routeId, legIndex)) {
                is NetworkResult.Success -> {
                    val existingLiveStatus = _uiState.value.currentTrip?.liveStatus
                    val updatedTrip = result.data.copy(
                        liveStatus = result.data.liveStatus ?: existingLiveStatus
                    )
                    val chosenLeg = updatedTrip.resolvedLegs.firstOrNull { it.legIndex == legIndex }
                    _uiState.update { current ->
                        current.copy(
                            isChoosingPlan = false,
                            currentTrip = updatedTrip,
                            activePlan = chosenLeg?.selectedRoute
                                ?: updatedTrip.selectedRoute
                                ?: plan,
                            savedTrips = upsertTrip(current.savedTrips, updatedTrip),
                            errorMessage = null
                        )
                    }
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isChoosingPlan = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun backToTripOverview() {
        _uiState.update {
            it.copy(
                activeScreen = RailGuardScreen.TRIP_STATUS,
                activePlan = null,
                errorMessage = null
            )
        }
    }

    fun backToAddTrip() {
        _uiState.update {
            it.copy(
                activeScreen = RailGuardScreen.ADD_TRIP,
                activePlan = null,
                errorMessage = null
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun updateLegDraft(index: Int, transform: (LegFormDraft) -> LegFormDraft) {
        _uiState.update { state ->
            if (index !in state.legDrafts.indices) return@update state
            val updated = state.legDrafts.toMutableList()
            updated[index] = transform(updated[index])
            state.copy(legDrafts = updated, errorMessage = null)
        }
    }

    private fun upsertTrip(list: List<TripDto>, trip: TripDto): List<TripDto> {
        val remaining = list.filterNot { it.tripId == trip.tripId }
        return listOf(trip) + remaining
    }

    private companion object {
        val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }
}
