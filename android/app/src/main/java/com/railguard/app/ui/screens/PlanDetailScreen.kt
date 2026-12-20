package com.railguard.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.railguard.app.data.model.AlternativeRouteDto
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.model.TripStatus
import com.railguard.app.ui.components.ErrorNoticeCard
import com.railguard.app.ui.components.OliveGradientButton
import com.railguard.app.ui.components.SageCard
import com.railguard.app.ui.components.SageOutlinedButton
import com.railguard.app.ui.components.StatItem
import com.railguard.app.ui.components.ThreeStatCard
import com.railguard.app.ui.components.sageCreamBackground
import com.railguard.app.ui.state.RailGuardUiState
import com.railguard.app.ui.theme.AppType
import com.railguard.app.ui.theme.CardWhite
import com.railguard.app.ui.theme.MutedTerracotta
import com.railguard.app.ui.theme.OliveDark
import com.railguard.app.ui.theme.OliveInk
import com.railguard.app.ui.theme.OlivePrimary
import com.railguard.app.ui.theme.OnTimeInk
import com.railguard.app.ui.theme.OnTimeSurface
import com.railguard.app.ui.theme.SageBorder
import com.railguard.app.ui.theme.SageCream
import com.railguard.app.ui.theme.SageMuted
import com.railguard.app.ui.theme.TerracottaSoft

@Composable
fun PlanDetailScreen(
    trip: TripDto,
    plan: AlternativeRouteDto,
    uiState: RailGuardUiState,
    onBackToOverview: () -> Unit,
    onChoosePlan: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLeg = trip.resolvedLegs.firstOrNull { it.legIndex == uiState.activeLegIndex }
        ?: trip.resolvedLegs.first()
    val isPlanSelected = activeLeg.displayStatus == TripStatus.REROUTED &&
        activeLeg.selectedRoute?.routeId == plan.routeId

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SageCream,
        topBar = {
            Column(modifier = Modifier.background(CardWhite)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackToOverview) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Trip Overview",
                            tint = OliveDark
                        )
                    }
                    Column {
                        Text(
                            text = "Plan Details",
                            style = AppType.CardTitle
                        )
                        Text(
                            text = "Leg ${activeLeg.legIndex + 1} · ${plan.fromStation} -> ${plan.toStation}",
                            style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted)
                        )
                    }
                }
                HorizontalDivider(color = SageBorder, thickness = 1.dp)
            }
        },
        bottomBar = {
            Column(modifier = Modifier.background(CardWhite)) {
                HorizontalDivider(color = SageBorder, thickness = 1.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isPlanSelected) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OnTimeSurface,
                            border = BorderStroke(1.dp, OnTimeInk.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = OnTimeInk,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Active Plan Selected",
                                    style = AppType.Button.copy(color = OnTimeInk)
                                )
                            }
                        }

                        SageOutlinedButton(
                            text = "Back to Trip Overview",
                            onClick = onBackToOverview,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OliveGradientButton(
                            text = if (uiState.isChoosingPlan) "Saving Plan..." else "Choose This Plan",
                            onClick = onChoosePlan,
                            isLoading = uiState.isChoosingPlan,
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .sageCreamBackground()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.errorMessage != null) {
                ErrorNoticeCard(
                    message = uiState.errorMessage,
                    onDismiss = onDismissError
                )
            }

            SageCard {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TRAIN ${plan.trainNumber ?: activeLeg.trainNumber}",
                            style = AppType.Eyebrow
                        )

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = TerracottaSoft
                        ) {
                            Text(
                                text = "${plan.confidenceScore}% Match",
                                style = AppType.StatLabel.copy(
                                    fontSize = 11.sp,
                                    color = MutedTerracotta
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Text(
                        text = plan.serviceName,
                        style = AppType.DisplayTitle.copy(fontSize = 24.sp)
                    )

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = OnTimeSurface
                    ) {
                        Text(
                            text = "Save ${plan.estimatedTimeSavedMinutes} min vs delayed train",
                            style = AppType.Body.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnTimeInk
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            SageCard {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "CONNECTING JOURNEY",
                        style = AppType.Eyebrow
                    )

                    val hasTransfer = plan.mode == "TRANSFER_RAIL" || !plan.viaHub.isNullOrBlank()

                    DetailTimelineStep(
                        title = "${plan.fromStation} · Origin",
                        subtitle = "Departs in ${plan.departureInMinutes} min",
                        dotColor = OlivePrimary,
                        isFilled = true,
                        showConnector = true
                    )

                    if (hasTransfer && !plan.viaHub.isNullOrBlank()) {
                        DetailTimelineStep(
                            title = "Via ${plan.viaHub} · Hub Transfer",
                            subtitle = "Connecting junction transfer",
                            dotColor = MutedTerracotta,
                            isFilled = false,
                            showConnector = true
                        )
                    }

                    DetailTimelineStep(
                        title = "${plan.toStation} · Destination",
                        subtitle = "Total travel time ${plan.estimatedDurationMinutes} min",
                        dotColor = OnTimeInk,
                        isFilled = true,
                        showConnector = false
                    )
                }
            }

            ThreeStatCard(
                stats = listOf(
                    StatItem(
                        value = "${plan.estimatedDurationMinutes} min",
                        label = "DURATION"
                    ),
                    StatItem(
                        value = "${plan.stopsCount} stops",
                        label = "STOPS"
                    ),
                    StatItem(
                        value = "${plan.confidenceScore}%",
                        label = "CONF."
                    )
                )
            )

            val basisText = plan.displayBasis
            if (!basisText.isNullOrBlank()) {
                SageCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsTransit,
                            contentDescription = null,
                            tint = OlivePrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "SUGGESTION BASIS",
                                style = AppType.Eyebrow
                            )
                            Text(
                                text = basisText,
                                style = AppType.Body.copy(color = OliveInk)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DetailTimelineStep(
    title: String,
    subtitle: String,
    dotColor: Color,
    isFilled: Boolean,
    showConnector: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(18.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .then(
                        if (isFilled) {
                            Modifier.background(dotColor, CircleShape)
                        } else {
                            Modifier
                                .background(CardWhite, CircleShape)
                                .border(2.5.dp, dotColor, CircleShape)
                        }
                    )
            )
            if (showConnector) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .padding(top = 4.dp)
                        .background(SageBorder)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (showConnector) 16.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = AppType.CardTitle.copy(fontSize = 16.sp)
            )
            Text(
                text = subtitle,
                style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
            )
        }
    }
}
