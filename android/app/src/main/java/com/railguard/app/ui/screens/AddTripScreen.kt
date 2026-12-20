package com.railguard.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.railguard.app.data.model.TrainStopDto
import com.railguard.app.data.model.TripDto
import com.railguard.app.data.model.TripStatus
import com.railguard.app.ui.components.ErrorNoticeCard
import com.railguard.app.ui.components.OliveGradientButton
import com.railguard.app.ui.components.SageCard
import com.railguard.app.ui.components.SageOutlinedButton
import com.railguard.app.ui.components.SageTonalButton
import com.railguard.app.ui.components.StatusBadgePill
import com.railguard.app.ui.components.sageCreamBackground
import com.railguard.app.ui.state.AddTripTab
import com.railguard.app.ui.state.LegFormDraft
import com.railguard.app.ui.state.RailGuardUiState
import com.railguard.app.ui.theme.AppType
import com.railguard.app.ui.theme.CardWhite
import com.railguard.app.ui.theme.CriticalInk
import com.railguard.app.ui.theme.DelayedInk
import com.railguard.app.ui.theme.DelayedSurface
import com.railguard.app.ui.theme.MutedTerracotta
import com.railguard.app.ui.theme.OliveDark
import com.railguard.app.ui.theme.OliveInk
import com.railguard.app.ui.theme.OlivePrimary
import com.railguard.app.ui.theme.OnTimeInk
import com.railguard.app.ui.theme.OnTimeSurface
import com.railguard.app.ui.theme.PureWhiteText
import com.railguard.app.ui.theme.SageBorder
import com.railguard.app.ui.theme.SageCream
import com.railguard.app.ui.theme.SageMuted
import com.railguard.app.ui.theme.SoftSage
import com.railguard.app.ui.theme.TerracottaSoft

private data class StopPickerTarget(
    val legIndex: Int,
    val isOrigin: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTripScreen(
    uiState: RailGuardUiState,
    onSelectTab: (AddTripTab) -> Unit,
    onTripNameChange: (String) -> Unit,
    onLegTrainNumberChange: (Int, String) -> Unit,
    onCheckTrain: (Int) -> Unit,
    onSelectLegFromStation: (Int, String) -> Unit,
    onSelectLegToStation: (Int, String) -> Unit,
    onLegJourneyDateChange: (Int, String) -> Unit,
    onAddNextLeg: () -> Unit,
    onRemoveLeg: (Int) -> Unit,
    onSaveAndTrackTrip: () -> Unit,
    onRefreshSavedTrips: () -> Unit,
    onOpenSavedTrip: (TripDto) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pickerTarget by remember { mutableStateOf<StopPickerTarget?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SageCream
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .sageCreamBackground()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "RailGuard",
                    style = AppType.DisplayTitle
                )
                Text(
                    text = "Verified train schedules & connecting recovery",
                    style = AppType.Body.copy(color = SageMuted)
                )
            }

            AddTripSegmentedTabs(
                selectedTab = uiState.addTripTab,
                onSelectTab = onSelectTab
            )

            if (uiState.errorMessage != null) {
                ErrorNoticeCard(
                    message = uiState.errorMessage,
                    onDismiss = onDismissError
                )
            }

            when (uiState.addTripTab) {
                AddTripTab.ADD_TRIP -> {
                    MultiLegTripBuilder(
                        tripName = uiState.tripName,
                        legDrafts = uiState.legDrafts,
                        isCreatingTrip = uiState.isCreatingTrip,
                        onTripNameChange = onTripNameChange,
                        onLegTrainNumberChange = onLegTrainNumberChange,
                        onCheckTrain = onCheckTrain,
                        onOpenFromPicker = { idx ->
                            pickerTarget = StopPickerTarget(legIndex = idx, isOrigin = true)
                        },
                        onOpenToPicker = { idx ->
                            pickerTarget = StopPickerTarget(legIndex = idx, isOrigin = false)
                        },
                        onLegJourneyDateChange = onLegJourneyDateChange,
                        onAddNextLeg = onAddNextLeg,
                        onRemoveLeg = onRemoveLeg,
                        onSaveAndTrackTrip = onSaveAndTrackTrip
                    )
                }

                AddTripTab.SAVED_TRIPS -> {
                    SavedTripsSection(
                        trips = uiState.savedTrips,
                        isLoading = uiState.isLoadingSavedTrips,
                        onRefresh = onRefreshSavedTrips,
                        onOpenTrip = onOpenSavedTrip,
                        onSwitchToAddTrip = { onSelectTab(AddTripTab.ADD_TRIP) }
                    )
                }
            }
        }
    }

    val activeTarget = pickerTarget
    if (activeTarget != null) {
        val draft = uiState.legDrafts.getOrNull(activeTarget.legIndex)
        if (draft != null && draft.stops.isNotEmpty()) {
            val candidateStops = remember(draft.stops, draft.fromStation, activeTarget) {
                if (activeTarget.isOrigin) {
                    if (draft.stops.size > 1) draft.stops.dropLast(1) else draft.stops
                } else {
                    val fromIdx = draft.stops.indexOfFirst {
                        it.code.equals(draft.fromStation, ignoreCase = true)
                    }
                    if (fromIdx >= 0) {
                        draft.stops.drop(fromIdx + 1)
                    } else {
                        if (draft.stops.size > 1) draft.stops.drop(1) else draft.stops
                    }
                }
            }

            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { pickerTarget = null },
                sheetState = sheetState,
                containerColor = CardWhite,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                SearchableStopPickerSheet(
                    title = if (activeTarget.isOrigin) {
                        "Select Boarding Station"
                    } else {
                        "Select Destination Station"
                    },
                    subtitle = "Train ${draft.trainNumber} · ${draft.trainName.orEmpty()}",
                    stops = candidateStops,
                    isOrigin = activeTarget.isOrigin,
                    selectedCode = if (activeTarget.isOrigin) draft.fromStation else draft.toStation,
                    onSelectStop = { code ->
                        if (activeTarget.isOrigin) {
                            onSelectLegFromStation(activeTarget.legIndex, code)
                        } else {
                            onSelectLegToStation(activeTarget.legIndex, code)
                        }
                        pickerTarget = null
                    }
                )
            }
        }
    }
}

@Composable
private fun AddTripSegmentedTabs(
    selectedTab: AddTripTab,
    onSelectTab: (AddTripTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SoftSage,
        border = BorderStroke(1.dp, SageBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentTabButton(
                label = "Add Trip",
                selected = selectedTab == AddTripTab.ADD_TRIP,
                onClick = { onSelectTab(AddTripTab.ADD_TRIP) },
                modifier = Modifier.weight(1f)
            )
            SegmentTabButton(
                label = "Saved Trips",
                selected = selectedTab == AddTripTab.SAVED_TRIPS,
                onClick = { onSelectTab(AddTripTab.SAVED_TRIPS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabModifier = if (selected) {
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(OlivePrimary, OliveDark)))
    } else {
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SoftSage)
    }

    Box(
        modifier = tabModifier
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = AppType.Button.copy(
                fontSize = 14.sp,
                color = if (selected) PureWhiteText else SageMuted
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun MultiLegTripBuilder(
    tripName: String,
    legDrafts: List<LegFormDraft>,
    isCreatingTrip: Boolean,
    onTripNameChange: (String) -> Unit,
    onLegTrainNumberChange: (Int, String) -> Unit,
    onCheckTrain: (Int) -> Unit,
    onOpenFromPicker: (Int) -> Unit,
    onOpenToPicker: (Int) -> Unit,
    onLegJourneyDateChange: (Int, String) -> Unit,
    onAddNextLeg: () -> Unit,
    onRemoveLeg: (Int) -> Unit,
    onSaveAndTrackTrip: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = OlivePrimary,
        unfocusedBorderColor = SageBorder,
        focusedLabelColor = OlivePrimary,
        unfocusedLabelColor = SageMuted,
        cursorColor = OlivePrimary,
        focusedContainerColor = CardWhite,
        unfocusedContainerColor = CardWhite
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SageCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "TRIP TITLE (OPTIONAL)",
                    style = AppType.Eyebrow
                )
                OutlinedTextField(
                    value = tripName,
                    onValueChange = onTripNameChange,
                    label = { Text("Trip Name") },
                    placeholder = { Text("e.g. Vijayawada to Jabalpur") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    enabled = !isCreatingTrip,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        legDrafts.forEachIndexed { index, leg ->
            SageCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = TerracottaSoft
                            ) {
                                Text(
                                    text = "LEG ${index + 1}",
                                    style = AppType.StatLabel.copy(color = MutedTerracotta),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (index > 0) {
                                Text(
                                    text = "Connecting train",
                                    style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted)
                                )
                            }
                        }

                        if (index > 0) {
                            IconButton(
                                onClick = { onRemoveLeg(index) },
                                enabled = !isCreatingTrip,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove Leg ${index + 1}",
                                    tint = SageMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = leg.trainNumber,
                            onValueChange = { onLegTrainNumberChange(index, it) },
                            label = { Text("Train No.") },
                            placeholder = { Text("e.g. 12723") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Train,
                                    contentDescription = null,
                                    tint = SageMuted
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = { onCheckTrain(index) }
                            ),
                            enabled = !isCreatingTrip,
                            modifier = Modifier.weight(1.15f)
                        )

                        SageTonalButton(
                            text = if (leg.isCheckingTrain) "Checking" else "Check Train",
                            onClick = { onCheckTrain(index) },
                            isLoading = leg.isCheckingTrain,
                            enabled = !isCreatingTrip && leg.trainNumber.isNotBlank(),
                            modifier = Modifier
                                .weight(0.85f)
                                .padding(top = 6.dp)
                        )
                    }

                    if (!leg.trainValidationError.isNullOrBlank()) {
                        Text(
                            text = leg.trainValidationError,
                            style = AppType.Body.copy(fontSize = 12.sp, color = CriticalInk)
                        )
                    }

                    if (leg.isTrainVerified) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OnTimeSurface,
                            border = BorderStroke(1.dp, OnTimeInk.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = OnTimeInk,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${leg.trainName} · ${leg.stops.size} stops",
                                    style = AppType.Body.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OnTimeInk
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StopSelectorField(
                            label = "From Station",
                            value = if (leg.fromStation.isNotBlank()) {
                                leg.stopDisplayName(leg.fromStation)
                            } else {
                                if (leg.isTrainVerified) "Choose stop" else "Check train first"
                            },
                            hasSelection = leg.fromStation.isNotBlank(),
                            enabled = leg.isTrainVerified && !isCreatingTrip,
                            onClick = { onOpenFromPicker(index) },
                            modifier = Modifier.weight(1f)
                        )

                        StopSelectorField(
                            label = "To Station",
                            value = if (leg.toStation.isNotBlank()) {
                                leg.stopDisplayName(leg.toStation)
                            } else {
                                if (leg.isTrainVerified) "Choose stop" else "Check train first"
                            },
                            hasSelection = leg.toStation.isNotBlank(),
                            enabled = leg.isTrainVerified && !isCreatingTrip,
                            onClick = { onOpenToPicker(index) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val validDays = leg.validBoardingDaysForFrom()
                    if (leg.fromStation.isNotBlank() && validDays.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SoftSage,
                            border = BorderStroke(1.dp, SageBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Runs at ${leg.fromStation} on: ${validDays.joinToString(", ")}",
                                style = AppType.Body.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = OliveDark
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = leg.journeyDate,
                        onValueChange = { onLegJourneyDateChange(index, it) },
                        label = { Text("Date (YYYY-MM-DD)") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = SageMuted
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        isError = leg.weekdayErrorOrNull() != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done
                        ),
                        enabled = !isCreatingTrip,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val weekdayErr = leg.weekdayErrorOrNull()
                    if (weekdayErr != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = weekdayErr,
                                style = AppType.Body.copy(fontSize = 12.sp, color = CriticalInk)
                            )
                            val nextValidDate = leg.nextValidDateSuggestion()
                            if (nextValidDate != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = TerracottaSoft,
                                    border = BorderStroke(1.dp, MutedTerracotta.copy(alpha = 0.4f)),
                                    modifier = Modifier.clickable {
                                        onLegJourneyDateChange(index, nextValidDate)
                                    }
                                ) {
                                    Text(
                                        text = "Use next valid date ($nextValidDate)",
                                        style = AppType.StatLabel.copy(
                                            fontSize = 11.sp,
                                            color = MutedTerracotta
                                        ),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SageOutlinedButton(
            text = "+ Add Next Train",
            onClick = onAddNextLeg,
            enabled = !isCreatingTrip,
            leadingIcon = Icons.Rounded.Add,
            accentColor = MutedTerracotta,
            modifier = Modifier.fillMaxWidth()
        )

        val hasWeekdayConflict = legDrafts.any { it.weekdayErrorOrNull() != null }
        OliveGradientButton(
            text = if (isCreatingTrip) "Saving Trip..." else "Save & Track Trip",
            onClick = onSaveAndTrackTrip,
            isLoading = isCreatingTrip,
            enabled = !hasWeekdayConflict,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun StopSelectorField(
    label: String,
    value: String,
    hasSelection: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) CardWhite else SoftSage.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, if (hasSelection) OlivePrimary else SageBorder),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = AppType.StatLabel
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = if (hasSelection) OlivePrimary else SageMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = value,
                        style = AppType.Body.copy(
                            fontSize = 13.sp,
                            fontWeight = if (hasSelection) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (hasSelection) OliveInk else SageMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Choose",
                    tint = SageMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchableStopPickerSheet(
    title: String,
    subtitle: String,
    stops: List<TrainStopDto>,
    isOrigin: Boolean,
    selectedCode: String,
    onSelectStop: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(stops, query) {
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) {
            stops
        } else {
            stops.filter {
                it.code.lowercase().contains(clean) || it.name.lowercase().contains(clean)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = subtitle.uppercase(), style = AppType.Eyebrow)
            Text(text = title, style = AppType.CardTitle)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search station code or name") },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = SageMuted)
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = OlivePrimary,
                unfocusedBorderColor = SageBorder,
                cursorColor = OlivePrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (filtered.isEmpty()) {
            Text(
                text = "No matching stops on this train.",
                style = AppType.Body.copy(color = SageMuted),
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filtered,
                    key = { "${it.stopIndex}_${it.code}" }
                ) { stop ->
                    val isSelected = stop.code.equals(selectedCode, ignoreCase = true)
                    val timeLabel = if (isOrigin) {
                        stop.departureTime?.takeIf { it.isNotBlank() }?.let { "Dep $it" }
                    } else {
                        stop.arrivalTime?.takeIf { it.isNotBlank() }?.let { "Arr $it" }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) SoftSage else CardWhite,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) OlivePrimary else SageBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectStop(stop.code) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${stop.code} · ${stop.name}",
                                    style = AppType.Button.copy(fontSize = 14.sp, color = OliveInk)
                                )
                                if (timeLabel != null) {
                                    Text(
                                        text = timeLabel,
                                        style = AppType.Body.copy(fontSize = 12.sp, color = SageMuted)
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = OlivePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SavedTripsSection(
    trips: List<TripDto>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenTrip: (TripDto) -> Unit,
    onSwitchToAddTrip: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OliveGradientButton(
            text = "+ Add Trip",
            onClick = onSwitchToAddTrip,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SAVED JOURNEYS (${trips.size})",
                style = AppType.Eyebrow
            )
            IconButton(onClick = onRefresh, enabled = !isLoading) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = OlivePrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh saved trips",
                        tint = OliveDark
                    )
                }
            }
        }

        if (trips.isEmpty() && !isLoading) {
            SageCard {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No saved trips yet",
                        style = AppType.CardTitle
                    )
                    Text(
                        text = "Verify a real train number and pick valid stops to begin tracking.",
                        style = AppType.Body.copy(color = SageMuted)
                    )
                }
            }
        } else {
            trips.forEach { trip ->
                SavedTripSummaryCard(
                    trip = trip,
                    onClick = { onOpenTrip(trip) }
                )
            }
        }
    }
}

@Composable
private fun SavedTripSummaryCard(
    trip: TripDto,
    onClick: () -> Unit
) {
    val legs = trip.resolvedLegs
    val delayedLeg = trip.delayedLeg
    val upcomingLegs = if (delayedLeg != null) {
        legs.filter { it.legIndex > delayedLeg.legIndex }
    } else {
        legs.drop(1)
    }
    val fastestAlt = trip.fastestAlternative

    SageCard(onClick = onClick) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!trip.tripName.isNullOrBlank()) {
                        Text(
                            text = trip.tripName,
                            style = AppType.Eyebrow
                        )
                    }
                    Text(
                        text = trip.sequenceLabel,
                        style = AppType.CardTitle
                    )
                }
                StatusBadgePill(status = trip.displayStatus)
            }

            if (delayedLeg != null) {
                val isCrit = delayedLeg.displayStatus == TripStatus.CRITICAL
                val ink = if (isCrit) CriticalInk else DelayedInk
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DelayedSurface,
                    border = BorderStroke(1.dp, ink.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Leg ${delayedLeg.legIndex + 1} · Train ${delayedLeg.trainNumber} (+${delayedLeg.delayMinutes}m delay)",
                            style = AppType.Body.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ink
                            )
                        )
                    }
                }
            }

            if (upcomingLegs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    upcomingLegs.forEach { leg ->
                        Text(
                            text = "Upcoming: Leg ${leg.legIndex + 1} · Train ${leg.trainNumber} (${leg.fromStation} -> ${leg.toStation})",
                            style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
                        )
                    }
                }
            } else if (trip.displayStatus == TripStatus.SCHEDULED && legs.isNotEmpty()) {
                val first = legs.first()
                Text(
                    text = "Train ${first.trainNumber} · Tracking starts automatically on ${first.journeyDate}",
                    style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
                )
            } else if (delayedLeg == null && legs.isNotEmpty()) {
                val first = legs.first()
                Text(
                    text = "Train ${first.trainNumber} · ${first.journeyDate}",
                    style = AppType.Body.copy(fontSize = 13.sp, color = SageMuted)
                )
            }

            HorizontalDivider(color = SageBorder.copy(alpha = 0.7f), thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (delayedLeg != null && fastestAlt != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = TerracottaSoft,
                        border = BorderStroke(1.dp, MutedTerracotta.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MutedTerracotta,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Fastest Alternative · Save ${fastestAlt.estimatedTimeSavedMinutes}m",
                                style = AppType.StatLabel.copy(
                                    fontSize = 10.sp,
                                    color = MutedTerracotta
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    Text(
                        text = "${legs.size} ${if (legs.size == 1) "leg" else "legs"}",
                        style = AppType.Eyebrow
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Timeline",
                        style = AppType.Button.copy(fontSize = 13.sp, color = OlivePrimary)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open timeline",
                        tint = OlivePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
