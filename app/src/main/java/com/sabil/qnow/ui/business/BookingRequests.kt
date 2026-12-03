package com.sabil.qnow.ui.business

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabil.qnow.domain.model.DeclineReason
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.clockTime
import com.sabil.qnow.ui.components.CalendarTile
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.components.formatPrice
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val Green = Color(0xFF43A047)
private val Blue = Color(0xFF1E88E5)

/** "Today", "Tomorrow", or "in 5 days" for a day key. */
internal fun relativeDay(dayKey: Long, today: Long = com.sabil.qnow.domain.model.localDayKey()): String = when (val n = dayKey - today) {
    0L -> "Today"
    1L -> "Tomorrow"
    else -> "in $n days"
}

/** The heading over the requests: a waving hand and how many are waiting. */
@Composable
fun RequestsHeader(count: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Blue), contentAlignment = Alignment.Center) {
            Text("🙋", fontSize = 18.sp)
        }
        Spacer(Modifier.width(Space.sm))
        Column(Modifier.weight(1f)) {
            Text(if (count == 1) "1 booking request" else "$count booking requests", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Say yes, or let them know kindly", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * A customer asking for a time. Stands out (soft blue-to-green card) so the barber sees it at
 * once: the date as a calendar page, the time big, who and what, then a green ✓ Approve and a
 * gentle "Can't make it" that offers kind reasons.
 */
@Composable
fun RequestCard(
    token: QueueToken,
    label: String?,
    currency: String,
    busy: Boolean,
    onApprove: () -> Unit,
    onDecline: (DeclineReason) -> Unit,
    onPhone: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var declining by remember { mutableStateOf(false) }
    val d = LocalDate.ofEpochDay(token.dayKey)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFFE3F2FD), Color(0xFFE8F5E9))))
            .border(1.5.dp, Blue.copy(alpha = 0.35f), shape)
            .padding(Space.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalendarTile(token.dayKey, width = 54.dp)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(clockTime(token.bookedFor ?: 0), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0D47A1))
                Text(
                    "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} · ${relativeDay(token.dayKey)}",
                    style = MaterialTheme.typography.bodyMedium, color = Color(0xFF37474F),
                )
            }
            if (onPhone != null) IconButton(onClick = onPhone) { Icon(Icons.Rounded.Call, "Phone this customer", tint = Green) }
            Box(Modifier.clip(CircleShape).background(Blue).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text("New", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(Space.md))
        Text(label?.ifBlank { null } ?: "A customer", style = MaterialTheme.typography.titleMedium, color = Color(0xFF1B1B1B), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(
                token.serviceName,
                "~${token.durationMinutes} min",
                token.price?.takeIf { it > 0 }?.let { formatPrice(it, currency) },
                token.staffName?.let { "wants $it" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium, color = Color(0xFF455A64),
        )
        Spacer(Modifier.height(Space.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(
                "Approve", onClick = onApprove, icon = Icons.Rounded.Check, loading = busy, height = 60.dp,
                containerColor = Green, contentColor = Color.White, modifier = Modifier.weight(1.4f),
            )
            // One tap: the customer gets the kind "that time is already taken, pick another" message.
            OutlinedButton(
                onClick = { onDecline(DeclineReason.BUSY) }, enabled = !busy,
                border = BorderStroke(1.5.dp, Color(0xFFE57373)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.weight(1f).height(60.dp),
            ) { Text("✗", color = Color(0xFFE53935), style = MaterialTheme.typography.headlineSmall) }
        }
    }
    if (declining) {
        DeclineSheet(onPick = { r -> declining = false; onDecline(r) }, onDismiss = { declining = false })
    }
}

/**
 * The chair is free and nobody is waiting, and a booked customer said "I can come earlier":
 * call them (inside QNow), and tap Arrived when they walk in, so they take the free chair.
 */
@Composable
fun EarlySuggestion(token: QueueToken, label: String?, onPhone: (() -> Unit)?, onArrived: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFFE8F5E9), Color(0xFFF1F8E9))))
            .border(1.5.dp, Green, shape)
            .padding(Space.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🙋", fontSize = 28.sp)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text("Chair free: ${label?.ifBlank { null } ?: "a customer"} can come now", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20))
                Text("Booked for ${clockTime(token.bookedFor ?: 0)}. Call them in early?", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF2E7D32))
            }
        }
        Spacer(Modifier.height(Space.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (onPhone != null) PrimaryButton(
                "Call", onClick = onPhone, icon = Icons.Rounded.Call, height = 56.dp,
                containerColor = Green, contentColor = Color.White, modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onArrived, border = BorderStroke(1.dp, Green), shape = MaterialTheme.shapes.medium,
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("✋ Arrived", color = Color(0xFF1B5E20)) }
        }
    }
}

/** Three kind reasons, one tap each. The customer gets a gentle message and can pick another time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeclineSheet(onPick: (DeclineReason) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = Space.screen).padding(bottom = Space.xl)) {
            Text("Let them know kindly", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "We'll send a polite message and help them pick another time.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.lg))
            DeclineReason.entries.forEach { r ->
                Surface(
                    onClick = { onPick(r) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().padding(bottom = Space.sm),
                ) {
                    Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.emoji, fontSize = 28.sp)
                        Spacer(Modifier.width(Space.md))
                        Column {
                            Text(r.shopLabel, style = MaterialTheme.typography.titleMedium)
                            Text("They'll see: \"${r.customerText}\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
