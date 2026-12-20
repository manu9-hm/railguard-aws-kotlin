package com.railguard.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.railguard.app.data.model.TripStatus
import com.railguard.app.ui.theme.AppType
import com.railguard.app.ui.theme.CardWhite
import com.railguard.app.ui.theme.CriticalInk
import com.railguard.app.ui.theme.CriticalSurface
import com.railguard.app.ui.theme.DelayedInk
import com.railguard.app.ui.theme.DelayedSurface
import com.railguard.app.ui.theme.OliveDark
import com.railguard.app.ui.theme.OliveInk
import com.railguard.app.ui.theme.OlivePrimary
import com.railguard.app.ui.theme.OliveSheen
import com.railguard.app.ui.theme.OnTimeInk
import com.railguard.app.ui.theme.OnTimeSurface
import com.railguard.app.ui.theme.PureWhiteText
import com.railguard.app.ui.theme.ReroutedInk
import com.railguard.app.ui.theme.ReroutedSurface
import com.railguard.app.ui.theme.SageBorder
import com.railguard.app.ui.theme.SageCream
import com.railguard.app.ui.theme.SageMuted
import com.railguard.app.ui.theme.SageTop
import com.railguard.app.ui.theme.SoftSage

data class StatItem(
    val value: String,
    val label: String
)

fun Modifier.sageCreamBackground(): Modifier = this.background(
    Brush.verticalGradient(
        colors = listOf(SageTop, SageCream)
    )
)

@Composable
fun SageCard(
    modifier: Modifier = Modifier,
    border: BorderStroke = BorderStroke(1.dp, SageBorder),
    elevation: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val baseModifier = modifier
        .fillMaxWidth()
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = OliveDark.copy(alpha = 0.08f),
            spotColor = OliveDark.copy(alpha = 0.08f)
        )

    Surface(
        shape = shape,
        color = CardWhite,
        border = border,
        modifier = if (onClick != null) baseModifier.clickable(onClick = onClick) else baseModifier
    ) {
        Column(content = content)
    }
}

@Composable
fun OliveGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val shape = RoundedCornerShape(14.dp)
    val isInteractive = enabled && !isLoading
    val gradient = if (isInteractive) {
        Brush.verticalGradient(colors = listOf(OlivePrimary, OliveDark))
    } else {
        Brush.verticalGradient(
            colors = listOf(OlivePrimary.copy(alpha = 0.45f), OliveDark.copy(alpha = 0.45f))
        )
    }

    Box(
        modifier = modifier
            .height(52.dp)
            .shadow(
                elevation = if (isInteractive) 2.dp else 0.dp,
                shape = shape,
                ambientColor = OliveDark.copy(alpha = 0.22f),
                spotColor = OliveDark.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(gradient)
            .then(if (isInteractive) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        // Soft sage top sheen (#8FA182 at 25% alpha)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(OliveSheen)
        )

        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = PureWhiteText
                )
                Spacer(modifier = Modifier.width(10.dp))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = PureWhiteText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = AppType.Button.copy(color = PureWhiteText),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun SageOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    accentColor: Color = OliveInk
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (enabled) SageBorder else SageBorder.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CardWhite,
            contentColor = accentColor,
            disabledContentColor = SageMuted
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.height(50.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = OlivePrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = AppType.Button.copy(fontSize = 14.sp),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun SageTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SoftSage,
            contentColor = OliveDark,
            disabledContainerColor = SoftSage.copy(alpha = 0.6f),
            disabledContentColor = SageMuted
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.height(50.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = OlivePrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = AppType.Button.copy(fontSize = 14.sp),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun StatusBadgePill(
    status: TripStatus,
    modifier: Modifier = Modifier
) {
    val (inkColor, bgColor, label) = when (status) {
        TripStatus.SCHEDULED -> Triple(OlivePrimary, SoftSage, "SCHEDULED")
        TripStatus.ON_TIME -> Triple(OnTimeInk, OnTimeSurface, "ON TIME")
        TripStatus.DELAYED -> Triple(DelayedInk, DelayedSurface, "DELAYED")
        TripStatus.CRITICAL -> Triple(CriticalInk, CriticalSurface, "CRITICAL")
        TripStatus.REROUTED -> Triple(ReroutedInk, ReroutedSurface, "REROUTED")
        TripStatus.UNKNOWN -> Triple(SageMuted, SoftSage, "TRACKING")
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(inkColor, CircleShape)
            )
            Text(
                text = label,
                style = AppType.StatLabel.copy(color = inkColor),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun ThreeStatCard(
    stats: List<StatItem>,
    modifier: Modifier = Modifier
) {
    SageCard(
        modifier = modifier,
        elevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(horizontal = 10.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            stats.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .padding(vertical = 2.dp)
                            .background(SageBorder)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.value,
                        style = if (item.value.length > 9) {
                            AppType.StatValue.copy(fontSize = 13.sp, lineHeight = 18.sp)
                        } else {
                            AppType.StatValue
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = item.label.uppercase(),
                        style = AppType.StatLabel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorNoticeCard(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CriticalSurface,
        border = BorderStroke(1.dp, CriticalInk.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Error",
                tint = CriticalInk,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = AppType.Body.copy(fontSize = 13.sp, color = CriticalInk),
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = CriticalInk,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
