package com.example.notivib.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.example.notivib.presentation.theme.LocalIsDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notivib.presentation.navigation.Destination
import com.example.notivib.presentation.theme.DarkBottomBar
import com.example.notivib.presentation.theme.InstrumentSans
import com.example.notivib.presentation.theme.LightBottomBar
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime

@Composable
fun NotiVibBottomBar(
    currentDestination: Destination,
    onSelectDestination: (Destination) -> Unit,
    onAddClick: () -> Unit,
    isAddMenuExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val barColor = if (LocalIsDarkTheme.current) DarkBottomBar else LightBottomBar
    val plusRotation by animateFloatAsState(
        targetValue = if (isAddMenuExpanded) 45f else 0f,
        label = "addFabRotation"
    )

    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.32f to bg.copy(alpha = 0.86f),
                    0.65f to bg,
                    1.0f to bg
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(50),
                color = barColor
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomTabItem(
                        label = "Rules",
                        selected = currentDestination == Destination.RulesList,
                        onClick = { onSelectDestination(Destination.RulesList) },
                        modifier = Modifier.weight(1f)
                    )
                    BottomTabItem(
                        label = "History",
                        selected = currentDestination == Destination.Logs,
                        onClick = { onSelectDestination(Destination.Logs) },
                        modifier = Modifier.weight(1f)
                    )
                    BottomTabItem(
                        label = "Settings",
                        selected = currentDestination == Destination.Settings,
                        onClick = { onSelectDestination(Destination.Settings) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Surface(
                onClick = onAddClick,
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                color = VibDanger
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (isAddMenuExpanded) "Close menu" else "Add rule",
                        tint = Color.White,
                        modifier = Modifier
                            .size(26.dp)
                            .rotate(plusRotation)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) VibLime else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = InstrumentSans,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 14.sp,
            color = if (selected) VibInkDark else Color(0xFFF5F0E8),
            maxLines = 1
        )
    }
}
