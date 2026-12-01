package com.sabil.qnow.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabil.qnow.domain.model.clockTime
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val Green = Color(0xFF43A047)

/** "Tue 3 Dec" for a day key. */
fun bookingDayLabel(dayKey: Long): String {
    val d = LocalDate.ofEpochDay(dayKey)
    return "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"
}

/**
 * Book for later: a row of big day cards (closed days greyed out), then the free times as big
 * buttons, then one green Book button. Usable by picture alone: calendar, numbers, green.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookLaterSheet(
    shopName: String,
    picked: String?,
    state: LaterState,
    onDay: (Long) -> Unit,
    onTime: (Int) -> Unit,
    onBook: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = Space.lg)) {
            Row(Modifier.padding(horizontal = Space.screen), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Space.md))
                Column {
                    Text("Book for later", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(shopName, picked).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(Space.lg))

            // Days
            LazyRow(contentPadding = PaddingValues(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(state.days, key = { it.dayKey }) { d ->
                    val date = LocalDate.ofEpochDay(d.dayKey)
                    val selected = d.dayKey == state.day
                    Surface(
                        onClick = { onDay(d.dayKey) },
                        enabled = d.open,
                        shape = MaterialTheme.shapes.large,
                        color = when {
                            selected -> MaterialTheme.colorScheme.primary
                            d.open -> MaterialTheme.colorScheme.surfaceContainerLow
                            else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.4f)
                        },
                        contentColor = when {
                            selected -> MaterialTheme.colorScheme.onPrimary
                            d.open -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.width(72.dp).height(92.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelLarge)
                            Text("${date.dayOfMonth}", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(if (d.open) date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()) else "✕", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.xl))

            // Times
            Box(Modifier.padding(horizontal = Space.screen).fillMaxWidth().heightIn(min = 120.dp)) {
                val times = state.times
                when {
                    state.day == null -> Text("This shop has no open days in the next two weeks.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    times == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    times.isEmpty() -> Text("No free times on ${bookingDayLabel(state.day)}. Try another day.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        times.forEach { m ->
                            val selected = m == state.time
                            Surface(
                                onClick = { onTime(m) },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) Green else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.width(104.dp).height(52.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(clockTime(m), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.xl))

            val day = state.day
            val time = state.time
            PrimaryButton(
                if (day != null && time != null) "Book ${bookingDayLabel(day)} · ${clockTime(time)}" else "Pick a day and time",
                onClick = onBook,
                icon = Icons.Rounded.EventAvailable,
                enabled = day != null && time != null,
                loading = state.saving,
                height = 64.dp,
                containerColor = Green,
                contentColor = Color.White,
                modifier = Modifier.padding(horizontal = Space.screen).fillMaxWidth(),
            )
            Spacer(Modifier.height(Space.sm))
            Text(
                "At your time you go to the next free chair. Please come on time: if you're late, the shop may give your turn away.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.screen),
            )
        }
    }
}
