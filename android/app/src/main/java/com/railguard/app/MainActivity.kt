package com.railguard.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.railguard.app.ui.screens.AddTripScreen
import com.railguard.app.ui.screens.PlanDetailScreen
import com.railguard.app.ui.screens.TripStatusScreen
import com.railguard.app.ui.state.RailGuardScreen
import com.railguard.app.ui.theme.RailGuardTheme
import com.railguard.app.ui.theme.SageCream
import com.railguard.app.ui.viewmodel.RailGuardViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.parseColor("#F8FAF6"),
                Color.parseColor("#F8FAF6")
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.parseColor("#F4F6F1"),
                Color.parseColor("#F4F6F1")
            )
        )
        setContent {
            RailGuardTheme {
                Surface(
                    color = SageCream,
                    modifier = Modifier.fillMaxSize()
                ) {
                    RailGuardApp()
                }
            }
        }
    }
}

@Composable
fun RailGuardApp(
    viewModel: RailGuardViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentTrip = uiState.currentTrip
    val activePlan = uiState.activePlan

    when {
        uiState.activeScreen == RailGuardScreen.PLAN_DETAIL &&
            currentTrip != null &&
            activePlan != null -> {
            PlanDetailScreen(
                trip = currentTrip,
                plan = activePlan,
                uiState = uiState,
                onBackToOverview = viewModel::backToTripOverview,
                onChoosePlan = viewModel::chooseCurrentPlan,
                onDismissError = viewModel::clearError,
                modifier = Modifier.safeDrawingPadding()
            )
        }

        uiState.activeScreen == RailGuardScreen.TRIP_STATUS && currentTrip != null -> {
            TripStatusScreen(
                trip = currentTrip,
                uiState = uiState,
                onBack = viewModel::backToAddTrip,
                onSelectLeg = viewModel::selectLeg,
                onRefresh = viewModel::refreshTrip,
                onLoadAlternativesForLeg = viewModel::loadAlternativesForLeg,
                onOpenPlanDetail = viewModel::openPlanDetail,
                onDismissError = viewModel::clearError,
                modifier = Modifier.safeDrawingPadding()
            )
        }

        else -> {
            AddTripScreen(
                uiState = uiState,
                onSelectTab = viewModel::selectAddTripTab,
                onTripNameChange = viewModel::onTripNameChange,
                onLegTrainNumberChange = viewModel::onLegTrainNumberChange,
                onCheckTrain = viewModel::checkTrain,
                onSelectLegFromStation = viewModel::selectLegFromStation,
                onSelectLegToStation = viewModel::selectLegToStation,
                onLegJourneyDateChange = viewModel::onLegJourneyDateChange,
                onAddNextLeg = viewModel::addNextLeg,
                onRemoveLeg = viewModel::removeLeg,
                onSaveAndTrackTrip = viewModel::saveAndTrackTrip,
                onRefreshSavedTrips = viewModel::loadSavedTrips,
                onOpenSavedTrip = viewModel::openSavedTrip,
                onDismissError = viewModel::clearError,
                modifier = Modifier.safeDrawingPadding()
            )
        }
    }
}
