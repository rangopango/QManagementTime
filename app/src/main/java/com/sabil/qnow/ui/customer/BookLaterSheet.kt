package com.sabil.qnow.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabil.qnow.domain.model.clockTime
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val Green = Color(0xFF43A047)

/** A numbered step heading: a green number circle and a short title. */
@Composable
private fun StepTitle(number: String, title: String, extra: String? = null) {
    Row(Modifier.padding(horizontal = Space.screen).padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(Green, CircleShape), contentAlignment = Alignment.Center) {
            Text(number, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(Space.sm))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (extra != null) {
            Text(" · $extra", style = MaterialTheme.typography.titleMedium, color = Green, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** "Tue 3 Dec" for a day key. */
fun bookingDayLabel(dayKey: Long): String {
    val d = LocalDate.ofEpochDay(dayKey)
    return "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"
}

/**
 * Book for later: 1 services, 2 a month calendar (swipe or tap the arrows; closed days greyed with
 * ✕), 3 the free times grouped ☀️ morning / 🌤 afternoon / 🌙 evening, then one green Book button.
 * Usable by picture alone: calendar, numbers, sun and moon, green for "picked".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookLaterSheet(
    shopName: String,
    services: List<com.sabil.qnow.domain.model.Service>,
    selectedIds: Set<String>,
    currency: String,
    onToggleService: (com.sabil.qnow.domain.model.Service) -> Unit,
    state: LaterState,
    onDay: (Long) -> Unit,
    onTime: (Int) -> Unit,
    onBook: () -> Unit,
    onDismiss: () -> Unit,
    /** The shop confirms bookings itself (false) or accepts them straight away (true). */
    autoAccept: Boolean = false,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = Space.lg)) {
            Row(Modifier.padding(horizontal = Space.screen), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Space.md))
                Column {
                    Text("Book for later", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(shopName.removePrefix("[Bot] "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(Space.lg))

            // 1. Services: big tick buttons (green when picked).
            var step = 1
            if (services.isNotEmpty()) {
                StepTitle("${step++}", "Pick a service")
                FlowRow(
                    Modifier.padding(horizontal = Space.screen),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    services.forEach { s ->
                        val on = s.id in selectedIds
                        Surface(
                            onClick = { onToggleService(s) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (on) Green else MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
                            border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (on) "✓ " else "", fontWeight = FontWeight.Bold)
                                Column {
                                    Text(s.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${com.sabil.qnow.ui.components.formatPrice(s.price, currency)} · ${s.durationMinutes} min", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Space.xl))
            }

            // 2. The calendar.
            StepTitle("${step++}", "Pick a day")
            MonthCalendar(state, onDay)
            Spacer(Modifier.height(Space.xl))

            // 3. Times, grouped by part of the day.
            StepTitle("${step}", "Pick a time", state.day?.let { bookingDayLabel(it) })
            Box(Modifier.padding(horizontal = Space.screen).fillMaxWidth().heightIn(min = 96.dp)) {
                val times = state.times
                when {
                    state.day == null -> Text("This shop has no open days to book right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    times == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    times.isEmpty() -> Text("No free times on ${bookingDayLabel(state.day)}. Try another day.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        TimeGroup("☀️", "Morning", times.filter { it < 12 * 60 }, state.time, onTime)
                        TimeGroup("🌤️", "Afternoon", times.filter { it in 12 * 60 until 17 * 60 }, state.time, onTime)
                        TimeGroup("🌙", "Evening", times.filter { it >= 17 * 60 }, state.time, onTime)
                    }
                }
            }
            Spacer(Modifier.height(Space.xl))

            val day = state.day
            val time = state.time
            val needService = services.isNotEmpty() && selectedIds.isEmpty()
            PrimaryButton(
                when {
                    needService -> "Pick a service first"
                    day != null && time != null ->
                        (if (autoAccept) "Book " else "Send request · ") + "${bookingDayLabel(day)} · ${clockTime(time)}"
                    else -> "Pick a day and time"
                },
                onClick = onBook,
                icon = if (autoAccept) Icons.Rounded.EventAvailable else Icons.AutoMirrored.Rounded.Send,
                enabled = !needService && day != null && time != null,
                loading = state.saving,
                height = 64.dp,
                containerColor = Green,
                contentColor = Color.White,
                modifier = Modifier.padding(horizontal = Space.screen).fillMaxWidth(),
            )
            Spacer(Modifier.height(Space.sm))
            if (!autoAccept) {
                // Both sides agree: the barber says yes first.
                Row(Modifier.padding(horizontal = Space.screen), verticalAlignment = Alignment.CenterVertically) {
                    Text("⏳", fontSize = 18.sp)
                    Spacer(Modifier.width(Space.xs))
                    Text(
                        "The barber confirms your request. We'll notify you as soon as they do.",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(Space.xs))
            }
            Text(
                "At your time you go to the next free chair. We'll remind you the evening before, that morning and an hour before. " +
                    "When you get there, tap ✋ I'm here. More than 10 minutes late? The line moves on, and you go next once you arrive.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.screen),
            )
        }
    }
}

/** One part of the day: a sun or moon, then the free times as big buttons. Hidden when empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeGroup(icon: String, title: String, times: List<Int>, picked: Int?, onTime: (Int) -> Unit) {
    if (times.isEmpty()) return
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 20.sp)
            Spacer(Modifier.width(Space.xs))
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Space.xs))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            times.forEach { m ->
                val selected = m == picked
                Surface(
                    onClick = { onTime(m) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) Green else MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.width(100.dp).height(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(clockTime(m), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * A month grid, Monday first, one page per month from this month to the last bookable day.
 * Swipe or use the arrows. Today has a ring; closed days are faded with a small ✕; days
 * outside the shop's booking window are faded and can't be tapped.
 */
@Composable
private fun MonthCalendar(state: LaterState, onDay: (Long) -> Unit) {
    val open = remember(state.days) { state.days.associate { it.dayKey to it.open } }
    val first = state.days.firstOrNull()?.dayKey ?: return
    val last = state.days.last().dayKey
    val firstMonth = YearMonth.from(LocalDate.ofEpochDay(first))
    val months = remember(first, last) {
        val end = YearMonth.from(LocalDate.ofEpochDay(last))
        generateSequence(firstMonth) { it.plusMonths(1) }.takeWhile { !it.isAfter(end) }.toList()
    }
    val startPage = state.day?.let { d -> months.indexOf(YearMonth.from(LocalDate.ofEpochDay(d))).coerceAtLeast(0) } ?: 0
    // One whole month at a time: arrows or a swipe move by exactly one month, never half-way.
    var page by remember(first, last) { mutableIntStateOf(startPage) }
    // Follow the picked day if it lands in another month.
    LaunchedEffect(state.day) {
        val d = state.day ?: return@LaunchedEffect
        val i = months.indexOf(YearMonth.from(LocalDate.ofEpochDay(d)))
        if (i >= 0) page = i
    }

    Column(Modifier.padding(horizontal = Space.screen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { page = (page - 1).coerceAtLeast(0) }, enabled = page > 0) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month")
            }
            val m = months[page.coerceIn(0, months.lastIndex)]
            Text(
                "${m.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${m.year}",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = { page = (page + 1).coerceAtMost(months.lastIndex) }, enabled = page < months.lastIndex) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month")
            }
        }
        Spacer(Modifier.height(Space.sm))
        Row {
            DayOfWeek.entries.forEach { dow ->
                Text(
                    dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(Space.xs))
        val swipe = Modifier.pointerInput(months.size) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = {
                    val threshold = 48.dp.toPx()
                    if (dx < -threshold) page = (page + 1).coerceAtMost(months.lastIndex)
                    else if (dx > threshold) page = (page - 1).coerceAtLeast(0)
                },
            ) { _, delta -> dx += delta }
        }
        AnimatedContent(
            targetState = page.coerceIn(0, months.lastIndex),
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally { if (forward) it else -it } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it else it } + fadeOut())
            },
            label = "month",
            modifier = Modifier.fillMaxWidth().then(swipe),
        ) { shown ->
            val month = months[shown]
            val lead = month.atDay(1).dayOfWeek.value - 1 // Monday = 0
            Column {
                // Always six rows, so the sheet doesn't jump between months.
                for (row in 0 until 6) {
                    Row {
                        for (col in 0 until 7) {
                            val dayNo = row * 7 + col - lead + 1
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                                if (dayNo in 1..month.lengthOfMonth()) {
                                    val key = month.atDay(dayNo).toEpochDay()
                                    DayCell(
                                        dayNo = dayNo,
                                        inRange = key in first..last,
                                        open = open[key] == true,
                                        selected = key == state.day,
                                        today = key == first,
                                        onClick = { onDay(key) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // A tiny key, picture first.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
            Spacer(Modifier.width(Space.xs))
            Text("Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Space.lg))
            Box(Modifier.size(14.dp).background(Green, CircleShape))
            Spacer(Modifier.width(Space.xs))
            Text("Picked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Space.lg))
            Text("✕ Closed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayCell(dayNo: Int, inRange: Boolean, open: Boolean, selected: Boolean, today: Boolean, onClick: () -> Unit) {
    val tappable = inRange && open
    val base = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
            .then(if (selected) Modifier.background(Green) else Modifier)
            .then(if (today && !selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            .clickable(enabled = tappable, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$dayNo",
                fontSize = 17.sp,
                fontWeight = if (tappable) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    selected -> Color.White
                    tappable -> base
                    inRange -> base.copy(alpha = 0.35f)
                    else -> base.copy(alpha = 0.18f)
                },
            )
            if (inRange && !open) Text("✕", fontSize = 9.sp, color = base.copy(alpha = 0.35f))
        }
    }
}
