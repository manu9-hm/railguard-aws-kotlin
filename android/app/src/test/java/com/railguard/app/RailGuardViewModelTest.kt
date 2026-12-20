package com.railguard.app

import com.google.gson.Gson
import com.railguard.app.data.model.AlternativeRouteDto
import com.railguard.app.data.model.HealthResponse
import com.railguard.app.data.model.LegAlternativesResponse
import com.railguard.app.data.model.LegInputDto
import com.railguard.app.data.model.LiveStatusDto
import com.railguard.app.data.model.TrainScheduleResponse
import com.railguard.app.data.model.TrainStopDto
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.model.TripLegDto
import com.railguard.app.data.model.TripStatus
import com.railguard.app.data.repository.NetworkResult
import com.railguard.app.data.repository.RailGuardRepository
import com.railguard.app.ui.state.AddTripTab
import com.railguard.app.ui.state.RailGuardScreen
import com.railguard.app.ui.state.remainingAlternativeLegs
import com.railguard.app.ui.viewmodel.RailGuardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalCoroutinesApi::class)
class RailGuardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun boardingWeekdayValidation_rejectsWrongDay_andFutureTripIsScheduled() = runTest(testDispatcher) {
        val fakeRepo = FakeRailGuardRepository()
        val viewModel = RailGuardViewModel(repository = fakeRepo)

        // Check Train 12578 (runs Fri at MYS, reaches BZA on Day 2 = Sat)
        viewModel.onLegTrainNumberChange(0, "12578")
        advanceUntilIdle()

        val draftAfterCheck = viewModel.uiState.value.legDrafts[0]
        assertTrue(draftAfterCheck.isTrainVerified)

        viewModel.selectLegFromStation(0, "BZA")
        viewModel.selectLegToStation(0, "NGP")
        assertEquals(listOf("Sat"), viewModel.uiState.value.legDrafts[0].validBoardingDaysForFrom())

        // Pick a future Monday -> must report weekday error and block creation
        val nextMonday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        viewModel.onLegJourneyDateChange(0, nextMonday.toString())
        assertNotNull(viewModel.uiState.value.legDrafts[0].weekdayErrorOrNull())

        viewModel.saveAndTrackTrip()
        assertEquals(RailGuardScreen.ADD_TRIP, viewModel.uiState.value.activeScreen)
        assertNotNull(viewModel.uiState.value.errorMessage)

        // Pick a future Saturday -> valid, creates SCHEDULED trip
        val nextSaturday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        viewModel.onLegJourneyDateChange(0, nextSaturday.toString())
        assertNull(viewModel.uiState.value.legDrafts[0].weekdayErrorOrNull())

        viewModel.saveAndTrackTrip()
        advanceUntilIdle()

        val afterCreate = viewModel.uiState.value
        assertEquals(RailGuardScreen.TRIP_STATUS, afterCreate.activeScreen)
        assertEquals(TripStatus.SCHEDULED, afterCreate.currentTrip?.displayStatus)
        assertEquals(0, afterCreate.currentTrip?.displayDelayMinutes)
        assertEquals("Upcoming", afterCreate.currentTrip?.resolvedLegs?.get(0)?.displayLocation)
    }

    @Test
    fun todayDelayedTrip_showsLiveAlternatives_andSelectsPlan() = runTest(testDispatcher) {
        val fakeRepo = FakeRailGuardRepository()
        val viewModel = RailGuardViewModel(repository = fakeRepo)

        viewModel.selectAddTripTab(AddTripTab.SAVED_TRIPS)
        advanceUntilIdle()

        val delayedTrip = viewModel.uiState.value.savedTrips.first()
        viewModel.openSavedTrip(delayedTrip)
        advanceUntilIdle()

        val statusState = viewModel.uiState.value
        assertEquals(RailGuardScreen.TRIP_STATUS, statusState.activeScreen)
        assertEquals(TripStatus.CRITICAL, statusState.currentTrip?.displayStatus)
        assertEquals(1, statusState.currentTrip?.resolvedLegs?.get(0)?.alternativeRoutes?.size)

        val plan = statusState.currentTrip!!.resolvedLegs[0].alternativeRoutes!!.first()
        viewModel.openPlanDetail(plan)
        assertEquals(RailGuardScreen.PLAN_DETAIL, viewModel.uiState.value.activeScreen)

        viewModel.chooseCurrentPlan()
        advanceUntilIdle()

        assertEquals(
            TripStatus.REROUTED,
            viewModel.uiState.value.currentTrip?.resolvedLegs?.get(0)?.displayStatus
        )
    }

    @Test
    fun gsonOmittedRunningDaysAndValidBoardingDays_doesNotThrowNpe() {
        val rawJson = """
            {
              "valid": true,
              "train_number": "12723",
              "train_name": "Telangana Express",
              "stops": [
                {"stop_index": 0, "code": "SC", "name": "Secunderabad Jn"},
                {"stop_index": 1, "code": "NDLS", "name": "New Delhi"}
              ]
            }
        """.trimIndent()
        val parsed = Gson().fromJson(rawJson, TrainScheduleResponse::class.java)
        val draft = com.railguard.app.ui.state.LegFormDraft(
            trainNumber = parsed.trainNumber,
            trainName = parsed.trainName,
            runningDays = parsed.runningDays.orEmpty(),
            stops = parsed.stops.orEmpty(),
            fromStation = "SC",
            toStation = "NDLS"
        )
        assertEquals(emptyList<String>(), draft.validBoardingDaysForFrom())
        assertNull(draft.weekdayErrorOrNull())
        assertNull(draft.nextValidDateSuggestion())
    }

    @Test
    fun boardingMetricsAndLeg2Alternatives_loadSelectAndHandleEmptyMessage() = runTest(testDispatcher) {
        val fakeRepo = FakeRailGuardRepository()
        val viewModel = RailGuardViewModel(repository = fakeRepo)

        val legJson = """
            {
              "leg_index": 0,
              "train_number": "12708",
              "from_station": "BZA",
              "to_station": "NGP",
              "journey_date": "${LocalDate.now()}",
              "status": "DELAYED",
              "delay_minutes": 21,
              "current_delay_minutes": 21,
              "boarding_delay_minutes": 21,
              "boarding_delay_estimated": true,
              "estimated_boarding_time": "22:01",
              "current_station": "KMT"
            }
        """.trimIndent()
        val parsedLeg = Gson().fromJson(legJson, TripLegDto::class.java)
        assertEquals("+21m at KMT", parsedLeg.currentDelayDisplay)
        assertEquals("+21m · 22:01", parsedLeg.boardingDelayDisplay)

        val emptyAltsJson = """{"trip_id":"t1","leg_index":1}"""
        val parsedEmptyAlts = Gson().fromJson(emptyAltsJson, LegAlternativesResponse::class.java)
        assertEquals(emptyList<AlternativeRouteDto>(), parsedEmptyAlts.alternativeRoutes.orEmpty())

        viewModel.openSavedTrip(fakeRepo.multiLegTrip)
        advanceUntilIdle()

        viewModel.loadAlternativesForLeg(1)
        advanceUntilIdle()

        val afterLoad = viewModel.uiState.value
        assertEquals(1, afterLoad.activeLegIndex)
        assertNull(afterLoad.loadingAlternativesLegIndex)
        val leg2 = afterLoad.currentTrip?.resolvedLegs?.getOrNull(1)
        assertEquals(1, leg2?.alternativeRoutes?.size)
        assertEquals("ngp-jbp-12190", leg2?.alternativeRoutes?.first()?.routeId)

        viewModel.openPlanDetail(leg2!!.alternativeRoutes!!.first())
        viewModel.chooseCurrentPlan()
        advanceUntilIdle()

        val afterChoose = viewModel.uiState.value
        assertEquals(
            TripStatus.REROUTED,
            afterChoose.currentTrip?.resolvedLegs?.getOrNull(1)?.displayStatus
        )
        assertEquals(1, fakeRepo.lastSelectedLegIndex)

        // Leg 3 returns empty alternatives with explicit recoveryMessage
        viewModel.loadAlternativesForLeg(2)
        advanceUntilIdle()
        val leg3 = viewModel.uiState.value.currentTrip?.resolvedLegs?.getOrNull(2)
        assertTrue(leg3?.alternativeRoutes.orEmpty().isEmpty())
        assertEquals(
            "No upcoming real trains available after Leg 2 arrival on this date.",
            leg3?.recoveryMessage
        )
    }

    @Test
    fun fourLegJourney_alternativesForLeg3FocusesLeg3HidesDuplicateButtonAndSelectsPlan() = runTest(testDispatcher) {
        val fakeRepo = FakeRailGuardRepository()
        val viewModel = RailGuardViewModel(repository = fakeRepo)

        viewModel.openSavedTrip(fakeRepo.fourLegTrip)
        advanceUntilIdle()

        // Initially focused on Leg 1 (delayed): remaining buttons are Leg 2, Leg 3, Leg 4
        assertEquals(0, viewModel.uiState.value.activeLegIndex)
        assertEquals(
            listOf(1, 2, 3),
            remainingAlternativeLegs(
                viewModel.uiState.value.currentTrip!!.resolvedLegs,
                viewModel.uiState.value.activeLegIndex
            ).map { it.legIndex }
        )

        // Tap "Alternatives for Leg 3" (legIndex = 2) -> immediately switches focus to Leg 3
        viewModel.loadAlternativesForLeg(2)
        assertEquals(2, viewModel.uiState.value.activeLegIndex)
        assertEquals(2, viewModel.uiState.value.loadingAlternativesLegIndex)

        // While Leg 3 is focused, duplicate Leg 3 button is excluded; Leg 2 & Leg 4 stay available
        assertEquals(
            listOf(1, 3),
            remainingAlternativeLegs(
                viewModel.uiState.value.currentTrip!!.resolvedLegs,
                viewModel.uiState.value.activeLegIndex
            ).map { it.legIndex }
        )

        advanceUntilIdle()

        val afterLeg3Load = viewModel.uiState.value
        assertNull(afterLeg3Load.loadingAlternativesLegIndex)
        assertEquals(1, afterLeg3Load.alternativesLoadedTick)
        assertEquals(2, afterLeg3Load.activeLegIndex)
        val leg3 = afterLeg3Load.currentTrip?.resolvedLegs?.firstOrNull { it.legIndex == 2 }
        assertEquals(1, leg3?.alternativeRoutes?.size)
        assertEquals("jbp-sta-12167", leg3?.alternativeRoutes?.first()?.routeId)

        // Choose Leg 3 alternative plan
        viewModel.openPlanDetail(leg3!!.alternativeRoutes!!.first())
        viewModel.chooseCurrentPlan()
        advanceUntilIdle()

        assertEquals(2, fakeRepo.lastSelectedLegIndex)
        assertEquals(
            TripStatus.REROUTED,
            viewModel.uiState.value.currentTrip?.resolvedLegs?.firstOrNull { it.legIndex == 2 }?.displayStatus
        )
    }

    private class FakeRailGuardRepository : RailGuardRepository {

        private val todayStr = LocalDate.now().toString()
        var lastSelectedLegIndex: Int? = null
        private val rankedRoutes = listOf(
            AlternativeRouteDto(
                routeId = "bza-ngp-12621",
                serviceName = "Tamil Nadu Express",
                trainNumber = "12621",
                fromStation = "BZA",
                toStation = "NGP",
                viaHub = null,
                mode = "DIRECT_RAIL",
                departureInMinutes = 15,
                estimatedDurationMinutes = 570,
                estimatedTimeSavedMinutes = 105,
                stopsCount = 3,
                confidenceScore = 95,
                basis = "Train 12621 departs 04:20 (+0m), arriving 105 min earlier."
            )
        )
        private val leg2Routes = listOf(
            AlternativeRouteDto(
                routeId = "ngp-jbp-12190",
                serviceName = "Mahakoshal Express",
                trainNumber = "12190",
                fromStation = "NGP",
                toStation = "JBP",
                viaHub = null,
                mode = "DIRECT_RAIL",
                departureInMinutes = 45,
                estimatedDurationMinutes = 310,
                estimatedTimeSavedMinutes = 25,
                stopsCount = 5,
                confidenceScore = 92,
                basis = "Departs NGP at 22:35 after Leg 1 ETA 21:50 (+20m buffer)."
            )
        )
        private val leg3Routes = listOf(
            AlternativeRouteDto(
                routeId = "jbp-sta-12167",
                serviceName = "Vindhyachal Express",
                trainNumber = "12167",
                fromStation = "JBP",
                toStation = "STA",
                viaHub = null,
                mode = "DIRECT_RAIL",
                departureInMinutes = 35,
                estimatedDurationMinutes = 175,
                estimatedTimeSavedMinutes = 40,
                stopsCount = 4,
                confidenceScore = 91,
                basis = "Departs JBP at 23:15 (+0m), timed after Leg 2 ETA 22:55."
            )
        )
        val fourLegTrip = TripDto(
            tripId = "trip-four-1",
            tripName = "BZA -> NGP -> JBP -> STA -> PRYJ",
            trainNumber = "12708",
            fromStation = "BZA",
            toStation = "PRYJ",
            journeyDate = todayStr,
            legs = listOf(
                TripLegDto(
                    legIndex = 0,
                    trainNumber = "12708",
                    trainName = "AP Sampark Kranti Express",
                    fromStation = "BZA",
                    toStation = "NGP",
                    journeyDate = todayStr,
                    status = "DELAYED",
                    delayMinutes = 25,
                    currentDelayMinutes = 25,
                    boardingDelayMinutes = 25,
                    boardingDelayEstimated = true,
                    estimatedBoardingTime = "22:05",
                    currentStation = "KMT"
                ),
                TripLegDto(
                    legIndex = 1,
                    trainNumber = "12159",
                    trainName = "Amravati Jabalpur SF",
                    fromStation = "NGP",
                    toStation = "JBP",
                    journeyDate = todayStr,
                    status = "ON_TIME",
                    delayMinutes = 0,
                    currentStation = "Upcoming"
                ),
                TripLegDto(
                    legIndex = 2,
                    trainNumber = "11705",
                    trainName = "Jabalpur Rewa Shuttle",
                    fromStation = "JBP",
                    toStation = "STA",
                    journeyDate = todayStr,
                    status = "ON_TIME",
                    delayMinutes = 0,
                    currentStation = "Upcoming"
                ),
                TripLegDto(
                    legIndex = 3,
                    trainNumber = "15160",
                    trainName = "Sarnath Express",
                    fromStation = "STA",
                    toStation = "PRYJ",
                    journeyDate = todayStr,
                    status = "ON_TIME",
                    delayMinutes = 0,
                    currentStation = "Upcoming"
                )
            ),
            status = "DELAYED",
            delayMinutes = 25
        )
        val multiLegTrip = TripDto(
            tripId = "trip-multi-1",
            tripName = "BZA -> NGP -> JBP -> STA",
            trainNumber = "12708",
            fromStation = "BZA",
            toStation = "NGP",
            journeyDate = todayStr,
            legs = listOf(
                TripLegDto(
                    legIndex = 0,
                    trainNumber = "12708",
                    trainName = "AP Sampark Kranti Express",
                    fromStation = "BZA",
                    toStation = "NGP",
                    journeyDate = todayStr,
                    status = "DELAYED",
                    delayMinutes = 21,
                    currentDelayMinutes = 21,
                    boardingDelayMinutes = 21,
                    boardingDelayEstimated = true,
                    estimatedBoardingTime = "22:01",
                    currentStation = "KMT"
                ),
                TripLegDto(
                    legIndex = 1,
                    trainNumber = "12159",
                    trainName = "Amravati Jabalpur SF",
                    fromStation = "NGP",
                    toStation = "JBP",
                    journeyDate = todayStr,
                    status = "ON_TIME",
                    delayMinutes = 0,
                    currentDelayMinutes = 0,
                    boardingDelayMinutes = 0,
                    boardingDelayEstimated = true,
                    estimatedBoardingTime = "22:10",
                    currentStation = "Upcoming"
                ),
                TripLegDto(
                    legIndex = 2,
                    trainNumber = "11705",
                    trainName = "Jabalpur Rewa Shuttle",
                    fromStation = "JBP",
                    toStation = "STA",
                    journeyDate = todayStr,
                    status = "ON_TIME",
                    delayMinutes = 0,
                    currentStation = "Upcoming"
                )
            ),
            status = "DELAYED",
            delayMinutes = 21
        )

        private val liveDelayedTrip = TripDto(
            tripId = "trip-today-1",
            tripName = "Vijayawada to Nagpur",
            trainNumber = "12708",
            fromStation = "BZA",
            toStation = "NGP",
            journeyDate = todayStr,
            legs = listOf(
                TripLegDto(
                    legIndex = 0,
                    trainNumber = "12708",
                    trainName = "AP Sampark Kranti Express",
                    fromStation = "BZA",
                    toStation = "NGP",
                    journeyDate = todayStr,
                    status = "CRITICAL",
                    delayMinutes = 75,
                    currentStation = "Warangal",
                    disruptionReason = "Train 12708 (BZA -> NGP) is +75m delayed.",
                    alternativeRoutes = rankedRoutes
                )
            ),
            status = "CRITICAL",
            delayMinutes = 75,
            alternativeRoutes = rankedRoutes
        )

        override suspend fun checkHealth(): NetworkResult<HealthResponse> =
            NetworkResult.Success(HealthResponse(status = "ok", service = "railguard-api"))

        override suspend fun validateTrain(trainNumber: String): NetworkResult<TrainScheduleResponse> =
            when (trainNumber) {
                "12578" -> NetworkResult.Success(
                    TrainScheduleResponse(
                        valid = true,
                        trainNumber = "12578",
                        trainName = "Bagmati Express",
                        runningDays = listOf("Fri"),
                        stops = listOf(
                            TrainStopDto(0, "MYS", "Mysuru Junction", 1, "10:30", "10:30", listOf("Fri")),
                            TrainStopDto(1, "BZA", "Vijayawada Jn", 2, "06:15", "06:25", listOf("Sat")),
                            TrainStopDto(2, "NGP", "Nagpur", 2, "16:40", "16:45", listOf("Sat"))
                        )
                    )
                )
                else -> NetworkResult.Error("Train $trainNumber not found", 404)
            }

        override suspend fun listTrips(): NetworkResult<List<TripDto>> =
            NetworkResult.Success(listOf(liveDelayedTrip))

        override suspend fun createTrip(
            tripName: String?,
            legs: List<LegInputDto>
        ): NetworkResult<TripDto> {
            val leg0 = legs.first()
            return NetworkResult.Success(
                TripDto(
                    tripId = "trip-future-1",
                    tripName = tripName ?: "${leg0.fromStation} to ${leg0.toStation}",
                    trainNumber = leg0.trainNumber,
                    fromStation = leg0.fromStation,
                    toStation = leg0.toStation,
                    journeyDate = leg0.journeyDate,
                    legs = listOf(
                        TripLegDto(
                            legIndex = 0,
                            trainNumber = leg0.trainNumber,
                            fromStation = leg0.fromStation,
                            toStation = leg0.toStation,
                            journeyDate = leg0.journeyDate,
                            status = "SCHEDULED",
                            delayMinutes = 0,
                            currentStation = "Upcoming"
                        )
                    ),
                    status = "SCHEDULED",
                    delayMinutes = 0
                )
            )
        }

        override suspend fun getTrip(tripId: String): NetworkResult<TripDto> =
            when (tripId) {
                "trip-four-1" -> NetworkResult.Success(fourLegTrip)
                "trip-multi-1" -> NetworkResult.Success(multiLegTrip)
                "trip-future-1" -> NetworkResult.Success(
                    TripDto(
                        tripId = "trip-future-1",
                        tripName = "BZA to NGP",
                        trainNumber = "12578",
                        fromStation = "BZA",
                        toStation = "NGP",
                        journeyDate = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).toString(),
                        legs = listOf(
                            TripLegDto(
                                legIndex = 0,
                                trainNumber = "12578",
                                fromStation = "BZA",
                                toStation = "NGP",
                                journeyDate = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).toString(),
                                status = "SCHEDULED",
                                delayMinutes = 0,
                                currentStation = "Upcoming"
                            )
                        ),
                        status = "SCHEDULED",
                        delayMinutes = 0
                    )
                )
                else -> NetworkResult.Success(
                    liveDelayedTrip.copy(
                        liveStatus = LiveStatusDto(
                            trainNumber = "12708",
                            date = todayStr,
                            status = "CRITICAL",
                            delayMinutes = 75,
                            currentStation = "Warangal",
                            message = "Running 75 minutes late",
                            source = "live",
                            fetchedAt = "2026-12-20T11:30:00Z"
                        )
                    )
                )
            }

        override suspend fun simulateDelay(
            tripId: String,
            delayMinutes: Int,
            legIndex: Int
        ): NetworkResult<TripDto> = NetworkResult.Success(liveDelayedTrip)

        override suspend fun selectRoute(
            tripId: String,
            routeId: String,
            legIndex: Int
        ): NetworkResult<TripDto> {
            lastSelectedLegIndex = legIndex
            val allRoutes = rankedRoutes + leg2Routes + leg3Routes
            val chosen = allRoutes.first { it.routeId == routeId }
            val sourceTrip = when (tripId) {
                "trip-four-1" -> fourLegTrip
                "trip-multi-1" -> multiLegTrip
                else -> liveDelayedTrip
            }
            return NetworkResult.Success(
                sourceTrip.copy(
                    legs = sourceTrip.resolvedLegs.map { leg ->
                        if (leg.legIndex == legIndex) {
                            leg.copy(status = "REROUTED", selectedRoute = chosen)
                        } else {
                            leg
                        }
                    },
                    status = "REROUTED",
                    selectedRoute = chosen
                )
            )
        }

        override suspend fun getLegAlternatives(
            tripId: String,
            legIndex: Int
        ): NetworkResult<LegAlternativesResponse> = when (legIndex) {
            1 -> NetworkResult.Success(
                LegAlternativesResponse(
                    tripId = tripId,
                    legIndex = 1,
                    earliestBoardingDate = todayStr,
                    earliestBoardingTime = "22:10",
                    alternativeRoutes = leg2Routes,
                    recoveryMessage = null
                )
            )
            2 -> if (tripId == "trip-four-1") {
                NetworkResult.Success(
                    LegAlternativesResponse(
                        tripId = tripId,
                        legIndex = 2,
                        earliestBoardingDate = todayStr,
                        earliestBoardingTime = "22:55",
                        alternativeRoutes = leg3Routes,
                        recoveryMessage = null
                    )
                )
            } else {
                NetworkResult.Success(
                    LegAlternativesResponse(
                        tripId = tripId,
                        legIndex = 2,
                        earliestBoardingDate = todayStr,
                        earliestBoardingTime = "23:55",
                        alternativeRoutes = emptyList(),
                        recoveryMessage = "No upcoming real trains available after Leg 2 arrival on this date."
                    )
                )
            }
            else -> NetworkResult.Success(
                LegAlternativesResponse(
                    tripId = tripId,
                    legIndex = legIndex,
                    earliestBoardingDate = todayStr,
                    earliestBoardingTime = "22:01",
                    alternativeRoutes = rankedRoutes,
                    recoveryMessage = null
                )
            )
        }
    }
}
