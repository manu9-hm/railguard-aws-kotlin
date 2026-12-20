package com.railguard.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.railguard.app.data.model.AlternativeRouteDto
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.model.TripLegDto
import com.railguard.app.data.model.TripStatus
import com.railguard.app.ui.components.ErrorNoticeCard
import com.railguard.app.ui.components.OliveGradientButton
import com.railguard.app.ui.components.SageCard
import com.railguard.app.ui.components.SageTonalButton
import com.railguard.app.ui.components.StatItem
import com.railguard.app.ui.components.StatusBadgePill
import com.railguard.app.ui.components.ThreeStatCard
import com.railguard.app.ui.components.sageCreamBackground
import com.railguard.app.ui.state.RailGuardUiState
import com.railguard.app.ui.state.remainingAlternativeLegs
import com.railguard.app.ui.theme.AppType
import com.railguard.app.ui.theme.CardWhite
import com.railguard.app.ui.theme.CriticalInk
import com.railguard.app.ui.theme.CriticalSurface
import com.railguard.app.ui.theme.DelayedInk
import com.railguard.app.ui.theme.DelayedSurface
import com.railguard.app.ui.theme.MutedTerracotta
import com.railguard.app.ui.theme.OliveDark
import com.railguard.app.ui.theme.OliveInk
import com.railguard.app.ui.theme.OlivePrimary
import com.railguard.app.ui.theme.OnTimeInk
import com.railguard.app.ui.theme.OnTimeSurface
import com.railguard.app.ui.theme.ReroutedInk
import com.railguard.app.ui.theme.ReroutedSurface
import com.railguard.app.ui.theme.SageBorder
import com.railguard.app.ui.theme.SageCream
import com.railguard.app.ui.theme.SageMuted
import com.railguard.app.ui.theme.SoftSage
import com.railguard.app.ui.theme.TerracottaSoft

@Composable
fun TripStatusScreen(
    trip: TripDto,
    uiState: RailGuardUiState,
    onBack: () -> Unit,
    onSelectLeg: (Int) -> Unit,
    onRefresh: () -> Unit,
    onLoadAlternativesForLeg: (Int) -> Unit,
    onOpenPlanDetail: (AlternativeRouteDto) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val legs = trip.resolvedLegs
    val activeLeg = legs.firstOrNull { it.legIndex == uiState.activeLegIndex } ?: legs.first()
    val alternatives = activeLeg.alternativeRoutes.orEmpty()
    val emptyMessage = activeLeg.recoveryMessage
        ?: if (activeLeg.legIndex == 0) trip.recoveryMessage else null
    val isFutureScheduled = activeLeg.displayStatus == TripStatus.SCHEDULED
    val hasActualLiveDelay = !isFutureScheduled &&
        (activeLeg.displayStatus == TripStatus.DELAYED ||
            activeLeg.displayStatus == TripStatus.CRITICAL ||
            activeLeg.delayMinutes > 0)

    val scrollState = rememberScrollState()
    var alternativesSectionY by remember { mutableIntStateOf(0) }
    var lastHandledScrollTick by remember { mutableIntStateOf(uiState.alternativesLoadedTick) }

    LaunchedEffect(uiState.alternativesLoadedTick) {
        if (uiState.alternativesLoadedTick > lastHandledScrollTick) {
            lastHandledScrollTick = uiState.alternativesLoadedTick
            scrollState.animateScrollTo((alternativesSectionY - 24).coerceAtLeast(0))
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SageCream,
        topBar = {
            Column(modifier = Modifier.background(CardWhite)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = OliveDark
                            )
                        }
                        Column {
                            Text(
                                text = trip.sequenceLabel,
                                style = AppType.CardTitle.copy(fontSize = 17.sp),
                                maxLines = 1
                            )
                            Text(
                                text = trip.tripName ?: "Trip Overview",
                                style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted),
                                maxLines = 1
                            )
                        }
                    }

                    StatusBadgePill(
                        status = trip.displayStatus,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
                HorizontalDivider(color = SageBorder, thickness = 1.dp)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .sageCreamBackground()
                .padding(innerPadding)
                .verticalScroll(scrollState)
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "JOURNEY LEGS · TAP TO INSPECT",
                        style = AppType.Eyebrow
                    )
                    legs.forEachIndexed { idx, leg ->
                        LegTimelineRow(
                            leg = leg,
                            isSelected = leg.legIndex == activeLeg.legIndex,
                            showConnector = idx < legs.lastIndex,
                            onClick = { onSelectLeg(leg.legIndex) }
                        )
                    }
                }
            }

            Text(
                text = "LEG ${activeLeg.legIndex + 1} · TRAIN ${activeLeg.trainNumber} (${activeLeg.fromStation} -> ${activeLeg.toStation})",
                style = AppType.Eyebrow
            )

            ThreeStatCard(
                stats = listOf(
                    StatItem(
                        value = activeLeg.currentDelayDisplay,
                        label = "CURRENT DELAY"
                    ),
                    StatItem(
                        value = activeLeg.boardingDelayDisplay,
                        label = "EST. AT ${activeLeg.fromStation.uppercase()}"
                    ),
                    StatItem(
                        value = activeLeg.displayStatus.shortLabel,
                        label = "STATUS"
                    )
                )
            )

            if (isFutureScheduled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SoftSage,
                    border = BorderStroke(1.dp, SageBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = OlivePrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "SCHEDULED · ${activeLeg.journeyDate}",
                                style = AppType.Eyebrow.copy(color = OlivePrimary)
                            )
                            Text(
                                text = "Tracking starts automatically on ${activeLeg.journeyDate}",
                                style = AppType.Body.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = OliveInk
                                )
                            )
                        }
                    }
                }
            } else {
                SageTonalButton(
                    text = if (uiState.isRefreshingTrip) "Refreshing..." else "Refresh Live Status",
                    onClick = onRefresh,
                    isLoading = uiState.isRefreshingTrip,
                    enabled = !uiState.isBusy,
                    leadingIcon = Icons.Rounded.Refresh,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (activeLeg.displayStatus == TripStatus.REROUTED && activeLeg.selectedRoute != null) {
                ActiveLegRerouteBanner(
                    route = activeLeg.selectedRoute,
                    onClick = { onOpenPlanDetail(activeLeg.selectedRoute) }
                )
            } else if (hasActualLiveDelay && !activeLeg.disruptionReason.isNullOrBlank()) {
                DisruptionNoticeBanner(
                    reason = activeLeg.disruptionReason,
                    isCritical = activeLeg.displayStatus == TripStatus.CRITICAL
                )
            }

            val isLoadingActiveLegAlternatives =
                uiState.loadingAlternativesLegIndex == activeLeg.legIndex

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        alternativesSectionY = coords.positionInParent().y.toInt()
                    },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Suggested Connecting Journeys",
                            style = AppType.CardTitle
                        )
                        Text(
                            text = "Leg ${activeLeg.legIndex + 1} · ${activeLeg.fromStation} → ${activeLeg.toStation}",
                            style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted),
                            maxLines = 1
                        )
                    }

                    TextButton(
                        onClick = { onLoadAlternativesForLeg(activeLeg.legIndex) },
                        enabled = !uiState.isBusy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        if (isLoadingActiveLegAlternatives) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = OlivePrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Checking",
                                style = AppType.Button.copy(fontSize = 13.sp, color = OlivePrimary),
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh alternatives",
                                tint = OlivePrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Refresh",
                                style = AppType.Button.copy(fontSize = 13.sp, color = OlivePrimary),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                when {
                    isLoadingActiveLegAlternatives -> {
                        SageCard {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = OlivePrimary
                                )
                                Text(
                                    text = "Checking upcoming trains for Leg ${activeLeg.legIndex + 1}...",
                                    style = AppType.Body.copy(color = OliveInk)
                                )
                            }
                        }
                    }

                    alternatives.isNotEmpty() -> {
                        alternatives.forEachIndexed { index, route ->
                            val isActivePlan = activeLeg.displayStatus == TripStatus.REROUTED &&
                                activeLeg.selectedRoute?.routeId == route.routeId
                            FastestAlternativeCard(
                                isTopFastest = index == 0,
                                route = route,
                                isActivePlan = isActivePlan,
                                onClick = { onOpenPlanDetail(route) }
                            )
                        }
                    }

                    !emptyMessage.isNullOrBlank() -> {
                        SageCard {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = SageMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = emptyMessage,
                                    style = AppType.Body.copy(color = SageMuted)
                                )
                            }
                        }
                    }

                    else -> {
                        SageCard {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = SageMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Tap Refresh to check upcoming trains for Leg ${activeLeg.legIndex + 1}.",
                                    style = AppType.Body.copy(color = SageMuted)
                                )
                            }
                        }
                    }
                }
            }

            val remainingLegsForButtons = remainingAlternativeLegs(legs, activeLeg.legIndex)
            if (remainingLegsForButtons.isNotEmpty()) {
                SageCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Check Alternatives",
                            style = AppType.CardTitle
                        )
                        Text(
                            text = "Find upcoming trains for another connecting leg timed after the previous leg arrives.",
                            style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
                        )

                        remainingLegsForButtons.forEach { leg ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OliveGradientButton(
                                    text = "Alternatives for Leg ${leg.legIndex + 1}",
                                    onClick = { onLoadAlternativesForLeg(leg.legIndex) },
                                    isLoading = uiState.loadingAlternativesLegIndex == leg.legIndex,
                                    enabled = !uiState.isBusy,
                                    leadingIcon = Icons.Rounded.DirectionsTransit,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "${leg.fromStation} → ${leg.toStation} · ${leg.journeyDate}",
                                    style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LegTimelineRow(
    leg: TripLegDto,
    isSelected: Boolean,
    showConnector: Boolean,
    onClick: () -> Unit
) {
    val dotColor = when (leg.displayStatus) {
        TripStatus.SCHEDULED -> OlivePrimary
        TripStatus.ON_TIME -> if (leg.legIndex == 0) OnTimeInk else MutedTerracotta
        TripStatus.DELAYED -> DelayedInk
        TripStatus.CRITICAL -> CriticalInk
        TripStatus.REROUTED -> ReroutedInk
        TripStatus.UNKNOWN -> SageMuted
    }

    val statusText = when {
        leg.displayStatus == TripStatus.SCHEDULED -> "Scheduled (${leg.journeyDate})"
        leg.displayStatus == TripStatus.REROUTED -> "Rerouted"
        leg.displayStatus == TripStatus.CRITICAL -> "Delayed +${leg.delayMinutes}m"
        leg.displayStatus == TripStatus.DELAYED -> "Delayed +${leg.delayMinutes}m"
        leg.legIndex > 0 && !leg.simulated -> "Upcoming"
        else -> "On Time"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(18.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .then(
                        if (leg.displayStatus != TripStatus.SCHEDULED && (leg.legIndex == 0 || leg.displayStatus != TripStatus.ON_TIME)) {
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

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isSelected) SoftSage else CardWhite,
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) OlivePrimary else SageBorder
            ),
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (showConnector) 8.dp else 0.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Leg ${leg.legIndex + 1}: $statusText",
                        style = AppType.Button.copy(fontSize = 14.sp, color = OliveInk)
                    )
                    Text(
                        text = "Train ${leg.trainNumber} · ${leg.fromStation} -> ${leg.toStation}",
                        style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted)
                    )
                }
                StatusBadgePill(status = leg.displayStatus)
            }
        }
    }
}

@Composable
private fun DisruptionNoticeBanner(
    reason: String,
    isCritical: Boolean
) {
    val bgColor = if (isCritical) CriticalSurface else DelayedSurface
    val inkColor = if (isCritical) CriticalInk else DelayedInk

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = inkColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = reason,
                style = AppType.Body.copy(fontSize = 13.sp, color = inkColor)
            )
        }
    }
}

@Composable
private fun ActiveLegRerouteBanner(
    route: AlternativeRouteDto,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ReroutedSurface,
        border = BorderStroke(1.dp, ReroutedInk.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = ReroutedInk,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ACTIVE PLAN SELECTED",
                    style = AppType.Eyebrow.copy(color = ReroutedInk)
                )
                Text(
                    text = "${route.serviceName} · Saves ${route.estimatedTimeSavedMinutes} min",
                    style = AppType.Body.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = OliveInk
                    )
                )
            }
            Text(
                text = "View ->",
                style = AppType.Button.copy(fontSize = 13.sp, color = ReroutedInk)
            )
        }
    }
}

@Composable
private fun FastestAlternativeCard(
    isTopFastest: Boolean,
    route: AlternativeRouteDto,
    isActivePlan: Boolean,
    onClick: () -> Unit
) {
    val border = when {
        isActivePlan -> BorderStroke(1.5.dp, OlivePrimary)
        isTopFastest -> BorderStroke(1.5.dp, MutedTerracotta.copy(alpha = 0.6f))
        else -> BorderStroke(1.dp, SageBorder)
    }

    val routeTag = if (!route.viaHub.isNullOrBlank()) {
        "Via ${route.viaHub}"
    } else {
        "Direct"
    }

    SageCard(
        border = border,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isTopFastest && !isActivePlan) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = TerracottaSoft
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MutedTerracotta,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "FASTEST OPTION",
                            style = AppType.StatLabel.copy(color = MutedTerracotta)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = route.serviceName,
                        style = AppType.CardTitle.copy(fontSize = 16.sp)
                    )
                    Text(
                        text = "Train ${route.trainNumber ?: ""} · $routeTag · ${route.estimatedDurationMinutes}m",
                        style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isActivePlan) ReroutedSurface else OnTimeSurface
                ) {
                    Text(
                        text = if (isActivePlan) {
                            "Active Plan"
                        } else {
                            "Save ${route.estimatedTimeSavedMinutes} min"
                        },
                        style = AppType.StatLabel.copy(
                            fontSize = 11.sp,
                            color = if (isActivePlan) ReroutedInk else OnTimeInk
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            val basisText = route.displayBasis
            if (!basisText.isNullOrBlank()) {
                Text(
                    text = basisText,
                    style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted)
                )
            }

            HorizontalDivider(color = SageBorder.copy(alpha = 0.7f), thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Departs in ${route.departureInMinutes} min",
                    style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
                )
                Text(
                    text = "View Plan ->",
                    style = AppType.Button.copy(fontSize = 14.sp, color = OlivePrimary),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
