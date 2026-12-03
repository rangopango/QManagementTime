package com.sabil.qnow.ui.customer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.sabil.qnow.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.ui.components.EmptyState
import com.sabil.qnow.ui.components.Pill
import com.sabil.qnow.ui.components.formatPrice
import androidx.compose.foundation.layout.wrapContentWidth
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.ui.components.LiveDot
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.components.SecondaryButton
import com.sabil.qnow.ui.components.ShimmerList
import com.sabil.qnow.ui.components.TokenNumber
import com.sabil.qnow.ui.components.formatMinutes
import com.sabil.qnow.ui.navigation.ReviewRoute
import com.sabil.qnow.ui.theme.Brand
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space

// ---------------------------------------------------------------- My token

/** "Get updates on WhatsApp": one tap opens WhatsApp with a ready message; sending it turns updates on. */
@Composable
private fun WhatsAppCard(vm: TokenViewModel, shopName: String, number: Int) {
    val to by vm.whatsAppNumber.collectAsStateWithLifecycle()
    val busy by vm.whatsAppBusy.collectAsStateWithLifecycle()
    if (to == null) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val green = Color(0xFF25D366)
    var failed by remember { mutableStateOf(false) }
    QCard(Modifier.fillMaxWidth(), color = green.copy(alpha = 0.10f)) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(green), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text("Get updates on WhatsApp", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Booking confirmed, when your turn is close, and when it's your turn. Free.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "Tap below, then press Send in WhatsApp. Reply STOP any time to turn it off.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (failed) Text("Couldn't start WhatsApp updates. Check your internet and try again.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            PrimaryButton(
                if (busy) "Opening WhatsApp…" else "Send on WhatsApp",
                onClick = {
                    failed = false
                    vm.whatsAppLink(shopName, number, open = { url ->
                        runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                        }.onFailure { failed = true }
                    }, failed = { failed = true })
                },
                enabled = !busy,
                containerColor = green, contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun TokenScreen(
    onBack: () -> Unit,
    onReview: (ReviewRoute) -> Unit,
    onBusiness: (String) -> Unit,
    vm: TokenViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmCancel by remember { mutableStateOf(false) }
    val token = state.token
    val live = state.live

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        // Hero
        Box(Modifier.fillMaxWidth().background(QNowTheme.extended.heroGradient)) {
            Column(Modifier.statusBarsPadding().padding(bottom = Space.xxl)) {
                Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Text(
                        live?.business?.name ?: "Your token",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    if (live != null) TextButton(onClick = { onBusiness(live.business.id) }) { Text("Shop", color = Color.White) }
                }
                if (token != null) {
                    TokenHero(state)
                } else if (!state.loading) {
                    Text("Token not found", color = Color.White, modifier = Modifier.padding(Space.xl))
                }
            }
        }

        if (token != null && live != null) {
            val expired = token.status.isActive && token.dayKey < todayKey()
            // A booking for a later day: today's queue doesn't apply to it yet.
            val later = token.isBooking && token.dayKey > todayKey()
            Column(
                Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).padding(Space.screen),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                // Something missed (a call that wasn't answered, or a skipped turn): say what happened, and
                // if the phone wasn't letting QNow keep running, say that's why, with the fix one tap away.
                val shopName = live.business.name.removePrefix("[Bot] ")
                if (token.status.isActive || token.status == TokenStatus.NO_SHOW) {
                    state.missedCalls.firstOrNull()?.let { c ->
                        val at = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(c.createdAtMillis))
                        val more = state.missedCalls.size
                        MissedNoticeCard(
                            "📵",
                            "$shopName called you at $at" + if (more > 1) " · $more calls" else "",
                            if (c.reachedPhone) "Your phone rang, but nobody answered." else "The call couldn't reach this phone.",
                        )
                    }
                }
                if (token.status == TokenStatus.NO_SHOW) {
                    MissedNoticeCard("⏭️", "Your turn was skipped", "You weren't at the counter when $shopName called your turn.")
                }
                // A booking request: where it stands, said kindly, with the next step.
                val requestExpired = com.sabil.qnow.domain.queue.BookingSlots.requestExpired(token, state.nowMillis, live.business.utcOffsetMinutes)
                when {
                    token.isRequest && !requestExpired -> RequestStatusCard(
                        "⏳", Color(0xFFFFF8E1), Color(0xFF8D5A00),
                        "Waiting for ${live.business.name.removePrefix("[Bot] ")} to confirm",
                        "You're booked once the barber says yes. We'll send you a notification right away.",
                    )
                    token.status == TokenStatus.DECLINED || (token.isRequest && requestExpired) -> {
                        RequestStatusCard(
                            "🙏", Color(0xFFFFF3E0), Color(0xFF8D4A00),
                            if (token.status == TokenStatus.DECLINED) "Sorry, that time didn't work" else "This time wasn't confirmed",
                            if (token.status == TokenStatus.DECLINED) (token.declineReason ?: com.sabil.qnow.domain.model.DeclineReason.AWAY).customerText
                            else "The shop didn't answer in time. Please pick another time.",
                        )
                        PrimaryButton(
                            "Pick another time", onClick = { onBusiness(live.business.id) },
                            icon = Icons.Rounded.CalendarMonth, height = 60.dp,
                            containerColor = Color(0xFF43A047), contentColor = Color.White, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    token.isBooking && token.status == TokenStatus.WAITING && token.confirmedAtMillis != null && token.dayKey > todayKey() -> RequestStatusCard(
                        "✅", Color(0xFFE8F5E9), Color(0xFF1B5E20),
                        "Confirmed by ${live.business.name.removePrefix("[Bot] ")}",
                        "We'll remind you the evening before, that morning and an hour before.",
                    )
                }
                BookingSummary(token, live.business.name, live.business.currencyCode, live.business.services)
                // A booking on its day: one big ✋ "I'm here" from an hour before, so they go to the next free chair.
                if (token.isBooking && token.status == TokenStatus.WAITING && token.dayKey == todayKey()) {
                    val checkingIn by vm.checkingIn.collectAsStateWithLifecycle()
                    // Before their time: "I can come earlier" (from this moment), to fill a free chair.
                    if (token.arrivedAtMillis == null &&
                        com.sabil.qnow.domain.queue.BookingSlots.phase(token, state.nowMillis, live.business.utcOffsetMinutes) == com.sabil.qnow.domain.queue.BookingSlots.Phase.UPCOMING
                    ) {
                        EarlyCard(token.earlyFromMillis != null, live.business.name.removePrefix("[Bot] "), token.bookedFor ?: 0, checkingIn, vm::comeEarly)
                    }
                    CheckInCard(token, live.business.utcOffsetMinutes, state.nowMillis, checkingIn, vm::checkIn)
                }
                // Pay the shop straight from the customer's own UPI app, once they're in the chair or done today.
                val upi = live.business.upiId
                val payable = token.status == TokenStatus.SERVING || token.status == TokenStatus.GRACE ||
                    (token.status == TokenStatus.DONE && token.dayKey >= todayKey())
                if (upi != null && payable) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val amount = token.price?.takeIf { it > 0 }
                    PrimaryButton(
                        if (amount != null) "Pay ${com.sabil.qnow.ui.components.formatPrice(amount, live.business.currencyCode)} by UPI" else "Pay by UPI",
                        onClick = { payByUpi(context, upi, live.business.name, amount, token.number) },
                        icon = Icons.Rounded.CurrencyRupee, height = 60.dp, modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (token.status == TokenStatus.WAITING && !expired && !later) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Metric(Icons.Rounded.People, "${state.estimate?.peopleAhead ?: 0}", "people ahead", Modifier.weight(1f))
                        Metric(Icons.Rounded.ConfirmationNumber, "${state.estimate?.position ?: "-"}", "your position", Modifier.weight(1f))
                    }
                    QCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(Space.md))
                            Text(
                                "We'll notify you at about 15 and 5 minutes to go, when you're next, and when it's your turn. Keep your phone online.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    // Only the shop can call (so customers can't interrupt the barber's work); tell them to expect it.
                    QCard(Modifier.fillMaxWidth(), color = Color(0xFFE8F5E9)) {
                        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFF43A047)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Call, null, tint = Color.White)
                            }
                            Spacer(Modifier.width(Space.md))
                            Text(
                                "${live.business.name} may call you here in QNow, for example to check you're on the way. Your phone number stays private.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF1B5E20),
                            )
                        }
                    }
                    KeepRunningCard()
                    WhatsAppCard(vm, live.business.name, token.number)
                }
                if (!later && token.status != TokenStatus.REQUESTED && token.status != TokenStatus.DECLINED) {
                    LiveQueueCard(live, highlight = token.number.takeIf { !token.isBooking }, myTokenId = token.id)
                }
                // Help the customer get there while the token is live.
                if (token.status.isActive && !expired) live.business.location?.let { loc ->
                    RouteCard(loc, live.business.name, waitMinutes = if (token.status == TokenStatus.WAITING) state.estimate?.waitMinutes else 0)
                }
                when {
                    (token.status == TokenStatus.WAITING && !expired) || (token.isRequest && !requestExpired) -> SecondaryButton(
                        when {
                            token.isRequest -> "Cancel my request"
                            token.isBooking -> "Cancel my booking"
                            else -> "Cancel my token"
                        },
                        onClick = { confirmCancel = true }, modifier = Modifier.fillMaxWidth(),
                        enabled = !state.cancelling,
                    )
                    token.status == TokenStatus.DONE && !state.reviewed -> PrimaryButton(
                        "Rate your visit", onClick = { vm.reviewRoute()?.let(onReview) },
                        icon = Icons.Rounded.Star, modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.navigationBarsPadding())
            }
        } else if (state.loading) {
            ShimmerList(3, modifier = Modifier.padding(Space.screen))
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = {
                Text(
                    when {
                        token?.isRequest == true -> "Cancel this request?"
                        token?.isBooking == true -> "Cancel this booking?"
                        else -> "Cancel token #${token?.number}?"
                    },
                )
            },
            text = {
                Text(
                    if (token?.isBooking == true) "The time goes back to the shop. You can book another time anytime."
                    else "You'll lose your place in the queue. You can book again, but you'll join at the back.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmCancel = false; vm.cancel() }) { Text("Cancel token") } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep it") } },
        )
    }
}

/** The booking at a glance: token, services, total price and when it was booked. */
@Composable
private fun BookingSummary(token: QueueToken, shopName: String, currency: String, services: List<com.sabil.qnow.domain.model.Service>) {
    // The token stores the services as names joined with " + "; prices come from the shop's list.
    val names = token.serviceName?.split(" + ").orEmpty()
    val priced = names.mapNotNull { n -> services.firstOrNull { it.name == n } }
    QCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text("Your booking", style = MaterialTheme.typography.titleMedium)
            SummaryRow("Shop", shopName.removePrefix("[Bot] "))
            if (token.isBooking) SummaryRow("Booked for", "${bookingDayLabel(token.dayKey)}, ${com.sabil.qnow.domain.model.clockTime(token.bookedFor!!)}")
            else SummaryRow("Token", "#${token.number}")
            if (names.isNotEmpty()) SummaryRow("Services", names.joinToString(", "))
            SummaryRow("Time needed", "about ${token.durationMinutes} min")
            if (priced.isNotEmpty() && priced.size == names.size) SummaryRow("Total", formatPrice(priced.sumOf { it.price }, currency) + " (pay at the shop)")
            SummaryRow("Booked", java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(token.createdAtMillis)))
        }
    }
}

/**
 * "I'm here" for a booking on its day. Shown from an hour before. Picture first: a big hand,
 * green when the shop knows they've arrived, orange when they're late.
 */
@Composable
private fun CheckInCard(token: QueueToken, utcOffsetMinutes: Int, now: Long, busy: Boolean, onCheckIn: () -> Unit) {
    val at = token.bookedFor ?: return
    val start = com.sabil.qnow.domain.queue.BookingSlots.startMillis(token.dayKey, at, utcOffsetMinutes)
    val phase = com.sabil.qnow.domain.queue.BookingSlots.phase(token, now, utcOffsetMinutes)
    val green = Color(0xFF43A047)
    val orange = Color(0xFFEF6C00)
    when {
        token.arrivedAtMillis != null -> QCard(Modifier.fillMaxWidth(), color = Color(0xFFE8F5E9)) {
            Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(green), contentAlignment = Alignment.Center) {
                    Text("✓", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                }
                Spacer(Modifier.width(Space.md))
                Column {
                    Text("The shop knows you're here", style = MaterialTheme.typography.titleMedium, color = Color(0xFF1B5E20))
                    Text(
                        if (phase == com.sabil.qnow.domain.queue.BookingSlots.Phase.UPCOMING) "You go to the next free chair at ${com.sabil.qnow.domain.model.clockTime(at)}."
                        else "You go to the next free chair.",
                        style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1B5E20),
                    )
                }
            }
        }
        // Too early to be at the shop: the reminders will come.
        now < start - 60 * 60_000L -> Unit
        else -> {
            val late = phase == com.sabil.qnow.domain.queue.BookingSlots.Phase.LATE
            if (late) {
                QCard(Modifier.fillMaxWidth(), color = Color(0xFFFFF3E0)) {
                    Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                        Text("⏰", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.width(Space.md))
                        Text(
                            "You're more than ${com.sabil.qnow.domain.queue.BookingSlots.LATE_MINUTES} minutes late, so the line moved on. Tap below when you get there: you go next.",
                            style = MaterialTheme.typography.bodyMedium, color = Color(0xFF8D4A00),
                        )
                    }
                }
            }
            PrimaryButton(
                "✋  I'm here", onClick = onCheckIn, loading = busy, height = 72.dp,
                containerColor = if (late) orange else green, contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Tap only when you're at the shop.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * "I can come earlier": one tap tells the barber they're free from this moment. Their booked time
 * stays safe; if a chair is free with nobody waiting, the barber calls them in.
 */
@Composable
private fun EarlyCard(told: Boolean, shopName: String, bookedFor: Int, busy: Boolean, onEarly: () -> Unit) {
    val green = Color(0xFF43A047)
    if (told) {
        RequestStatusCard(
            "🙋", Color(0xFFE8F5E9), Color(0xFF1B5E20),
            "$shopName knows you can come now",
            "Keep your phone close: they'll call you when a chair is free. Your ${com.sabil.qnow.domain.model.clockTime(bookedFor)} stays yours.",
        )
    } else {
        Surface(
            onClick = onEarly, enabled = !busy,
            shape = MaterialTheme.shapes.large, color = Color(0xFFE8F5E9),
            border = androidx.compose.foundation.BorderStroke(1.5.dp, green),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(green), contentAlignment = Alignment.Center) {
                    Text("🙋", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text("I can come earlier", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20))
                    Text(
                        "Free now? Tap, and the barber can call you in when a chair is free. Your ${com.sabil.qnow.domain.model.clockTime(bookedFor)} stays yours.",
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFF1B5E20),
                    )
                }
            }
        }
    }
}

/** Where a booking request stands: a big picture (⏳ ✅ 🙏), one line, and a kind explanation. */
@Composable
private fun RequestStatusCard(emoji: String, background: Color, textColor: Color, title: String, body: String) {
    QCard(Modifier.fillMaxWidth(), color = background) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                Text(emoji, style = MaterialTheme.typography.headlineSmall)
            }
            Spacer(Modifier.width(Space.md))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = textColor)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = textColor)
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun TokenHero(state: TokenUiState) {
    val token = state.token ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        val wait = state.estimate?.waitMinutes ?: 0
        // Ring fills up as the wait counts down (full at the moment it's your turn).
        val progress by animateFloatAsState(
            when (token.status) {
                TokenStatus.WAITING -> (1f - wait / 60f).coerceIn(0.05f, 0.97f)
                else -> 1f
            },
            tween(800), label = "ring",
        )
        Box(Modifier.size(232.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                drawArc(Color.White.copy(alpha = 0.15f), 0f, 360f, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                drawArc(Brand.Coral, -90f, 360f * progress, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        token.isRequest -> "REQUEST"
                        token.status == TokenStatus.DECLINED -> "BOOKING"
                        token.isBooking -> "BOOKED"
                        else -> "TOKEN"
                    },
                    style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f),
                )
                com.sabil.qnow.ui.components.TokenMark(token)
            }
        }
        Spacer(Modifier.height(Space.lg))
        val phase = state.live?.let { com.sabil.qnow.domain.queue.BookingSlots.phase(token, state.nowMillis, it.business.utcOffsetMinutes) }
        AnimatedContent(Triple(token.status, wait, phase), label = "status") { (status, minutes, ph) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val offset = state.live?.business?.utcOffsetMinutes ?: com.sabil.qnow.data.messaging.BookingReminders.phoneOffset()
                val whenText = token.bookedFor?.let { "${bookingDayLabel(token.dayKey)} at ${com.sabil.qnow.domain.model.clockTime(it)}" }.orEmpty()
                val (title, subtitle) = when {
                    token.status.isActive && token.dayKey < todayKey() -> "Token expired" to "This token was for an earlier day. Book a new one anytime."
                    // A request the shop never answered before its time.
                    token.isRequest && com.sabil.qnow.domain.queue.BookingSlots.requestExpired(token, state.nowMillis, offset) ->
                        "Not confirmed" to "The shop didn't answer in time, so this isn't booked. Please pick another time."
                    // Asked, waiting for the barber's yes.
                    token.isRequest -> "Request sent ⏳" to "Waiting for the barber to confirm $whenText"
                    // The shop couldn't take it: said kindly.
                    status == TokenStatus.DECLINED -> "Sorry, not this time" to (token.declineReason ?: com.sabil.qnow.domain.model.DeclineReason.AWAY).customerText
                    // A booking for a later day: just the date and time to come.
                    token.isBooking && status == TokenStatus.WAITING && token.dayKey > todayKey() ->
                        "You're booked ✅" to "Confirmed · Come on $whenText"
                    // Late and not here yet: the line has moved on; tell them how to get back in.
                    ph == com.sabil.qnow.domain.queue.BookingSlots.Phase.LATE ->
                        "You're late" to "The line moved on. Tap ✋ I'm here when you arrive and you go next."
                    // Booked for later today: the time first, then how long until then.
                    token.isBooking && ph == com.sabil.qnow.domain.queue.BookingSlots.Phase.UPCOMING ->
                        "Today ${com.sabil.qnow.domain.model.clockTime(token.bookedFor!!)}" to "Your chair ≈ ${com.sabil.qnow.ui.components.clockAfter(minutes)} · in ${formatMinutes(minutes)}"
                    else -> when (status) {
                    TokenStatus.WAITING -> formatMinutes(minutes) to if (minutes <= 5) "Almost there — head over now" else "your turn ≈ ${com.sabil.qnow.ui.components.clockAfter(minutes)}"
                    TokenStatus.SERVING -> "It's your turn!" to "Please go to the counter"
                    TokenStatus.GRACE -> "You've been called" to "Please come in now, or your token will be skipped"
                    TokenStatus.DONE -> "All done" to "Thanks for visiting"
                    TokenStatus.NO_SHOW -> "Token skipped" to "You weren't there when called. You can book again."
                    TokenStatus.CANCELLED -> (if (token.isBooking) "Booking cancelled" else "Token cancelled") to "You can book again anytime"
                    TokenStatus.REQUESTED -> "Request sent ⏳" to "Waiting for the barber to confirm"
                    TokenStatus.DECLINED -> "Sorry, not this time" to "Please pick another time"
                    }
                }
                Text(title, style = MaterialTheme.typography.headlineLarge, color = Color.White, textAlign = TextAlign.Center)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center)
            }
        }
    }
}

// ---------------------------------------------------------------- My tokens

/**
 * My tokens, laid out like a ticket wallet: the live token first (big, with place in line and
 * wait), then past visits grouped by day with service, time, status and a Rate button.
 */
@Composable
fun MyTokensScreen(onToken: (String, String) -> Unit, onFind: () -> Unit, vm: MyTokensViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = Space.lg, bottom = Space.md)) {
                    Text("My tokens", style = MaterialTheme.typography.headlineMedium)
                    Text("Your live place in line and past visits", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when {
                state.loading -> item { ShimmerList(3) }
                state.live.isEmpty() && state.past.isEmpty() && state.upcoming.isEmpty() -> item {
                    EmptyState(
                        Icons.Rounded.ConfirmationNumber, "No tokens yet",
                        "Book a token at any shop and you can follow it live from here.",
                        actionLabel = "Find a shop", onAction = onFind,
                    )
                }
                else -> {
                    if (state.upcoming.isNotEmpty()) {
                        item { SectionLabel("🗓️ Upcoming bookings") }
                        items(state.upcoming, key = { "up-" + it.ref.businessId + it.ref.tokenId }) { a ->
                            UpcomingBookingRow(a, Modifier.animateItem()) { onToken(a.ref.businessId, a.ref.tokenId) }
                        }
                    }
                    if (state.live.isNotEmpty()) {
                        item { SectionLabel("Live now") }
                        items(state.live, key = { "live-" + it.item.ref.businessId + it.item.ref.tokenId }) { l ->
                            LiveTokenCard(l, Modifier.animateItem()) { onToken(l.item.ref.businessId, l.item.ref.tokenId) }
                        }
                    } else {
                        item { NoLiveToken(onFind) }
                    }
                    var lastDay: String? = null
                    state.past.forEach { a ->
                        val day = dayLabel(a.ref.createdAtMillis)
                        if (day != lastDay) {
                            lastDay = day
                            item(key = "day-$day") { SectionLabel(day) }
                        }
                        item(key = "past-" + a.ref.businessId + a.ref.tokenId) {
                            PastTokenRow(a, Modifier.animateItem()) { onToken(a.ref.businessId, a.ref.tokenId) }
                        }
                    }
                }
            }
        }
    }
}

/** A booking for a later day: big calendar date, time and shop. */
@Composable
private fun UpcomingBookingRow(a: ActiveToken, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val d = java.time.LocalDate.ofEpochDay(a.token.dayKey)
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.size(64.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primary),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
                Text("${d.dayOfMonth}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(com.sabil.qnow.domain.model.clockTime(a.token.bookedFor ?: 0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(a.ref.businessName.removePrefix("[Bot] "), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                a.token.serviceName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Spacer(Modifier.height(Space.xs))
                // Where it stands, by colour and picture: amber ⏳ waiting for the shop, green ✅ confirmed.
                if (a.token.isRequest) Pill("⏳ Waiting for OK", Color(0xFFEF6C00)) else Pill("✅ Confirmed", Color(0xFF2E7D32))
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Space.md, bottom = Space.xs, start = Space.xs),
    )
}

@Composable
private fun LiveTokenCard(l: LiveTokenItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val a = l.item
    val status = a.token.status
    Surface(onClick = onClick, shape = MaterialTheme.shapes.extraLarge, color = Color.Transparent, shadowElevation = 4.dp, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.background(QNowTheme.extended.heroGradient).padding(Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(Brand.Coral)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (status) { TokenStatus.SERVING -> "IT'S YOUR TURN"; TokenStatus.GRACE -> "YOU'VE BEEN CALLED"; else -> "IN LINE" },
                            style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                    Spacer(Modifier.height(Space.xs))
                    Text(a.ref.businessName.removePrefix("[Bot] "), style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    a.token.serviceName?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (a.token.isBooking) "BOOKED" else "TOKEN", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    com.sabil.qnow.ui.components.TokenMark(a.token, style = MaterialTheme.typography.displaySmall)
                }
            }
            Spacer(Modifier.height(Space.lg))
            // Ticket-style stats.
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Color.White.copy(alpha = 0.14f)).padding(vertical = Space.md),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                when (status) {
                    TokenStatus.WAITING -> {
                        TicketStat("${l.estimate?.peopleAhead ?: "–"}", "ahead of you")
                        TicketStat(l.estimate?.let { formatMinutes(it.waitMinutes) } ?: "–", "approx. wait")
                        TicketStat(l.nowServing?.let { "#$it" } ?: "–", "now serving")
                    }
                    else -> {
                        TicketStat("Now", "go to the counter")
                        TicketStat(l.nowServing?.let { "#$it" } ?: "#${a.token.number}", "now serving")
                    }
                }
            }
            Spacer(Modifier.height(Space.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Booked at " + timeOf(a.ref.createdAtMillis), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
                Text("View live  ›", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
    }
}

@Composable
private fun TicketStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
private fun NoLiveToken(onFind: () -> Unit) {
    QCard(Modifier.fillMaxWidth(), onClick = onFind, color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ConfirmationNumber, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text("No live token", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Book a token and skip the wait", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
            }
            Pill("Find a shop", MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun PastTokenRow(a: ActiveToken, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ext = QNowTheme.extended
    val (label, color) = when {
        a.expired -> "Expired" to MaterialTheme.colorScheme.onSurfaceVariant
        a.token.status == TokenStatus.DONE -> "Completed" to ext.open
        a.token.status == TokenStatus.NO_SHOW -> "Skipped" to ext.closed
        a.token.status == TokenStatus.CANCELLED -> "Cancelled" to MaterialTheme.colorScheme.onSurfaceVariant
        a.token.status == TokenStatus.DECLINED -> "Not available" to Color(0xFFEF6C00)
        a.token.status == TokenStatus.REQUESTED -> "Not confirmed" to MaterialTheme.colorScheme.onSurfaceVariant
        else -> "In line" to MaterialTheme.colorScheme.primary
    }
    QCard(modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = Space.lg, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            if (a.token.isBooking) {
                // A booking has no number: its date as a small calendar page.
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { com.sabil.qnow.ui.components.CalendarTile(a.token.dayKey, width = 40.dp) }
            } else Box(
                Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) { Text("#${a.token.number}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(a.ref.businessName.removePrefix("[Bot] "), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(a.token.serviceName, timeOf(a.ref.createdAtMillis)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(Space.sm))
            if (a.token.status == TokenStatus.DONE && !a.ref.reviewed) {
                Pill("Rate visit", QNowTheme.extended.star)
            } else {
                Pill(label, color)
            }
        }
    }
}

private fun timeOf(millis: Long): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(millis))

/** "Today", "Yesterday" or a date like "24 Nov 2026". */
private fun dayLabel(millis: Long): String {
    val day = todayKey(millis)
    val today = todayKey()
    return when (day) {
        today -> "Today"
        today - 1 -> "Yesterday"
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(millis))
    }
}
// ---------------------------------------------------------------- Review

@Composable
fun ReviewScreen(onDone: () -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(Space.screen),
    ) {
        IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Spacer(Modifier.height(Space.lg))
        Text("How was ${vm.route.businessName}?", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(Space.xs))
        Text(
            "Your review is anonymous. Other people see the stars and your comment, never your name or number.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xl))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            (1..5).forEach { i ->
                val selected = i <= state.rating
                val scale by animateFloatAsState(if (selected) 1.15f else 1f, label = "star")
                IconButton(onClick = { vm.rate(i) }, modifier = Modifier.size(56.dp)) {
                    Icon(
                        if (selected) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        "$i star${if (i > 1) "s" else ""}",
                        tint = if (selected) QNowTheme.extended.star else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size((40 * scale).dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(Space.xl))
        OutlinedTextField(
            value = state.comment,
            onValueChange = vm::comment,
            label = { Text("Tell others about your visit (optional)") },
            minLines = 4,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
            supportingText = { Text("${state.comment.length}/500") },
        )
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = Space.sm)) }
        Spacer(Modifier.height(Space.xl))
        PrimaryButton("Submit review", onClick = vm::submit, enabled = state.rating > 0, loading = state.sending, modifier = Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------- AI Style Try-On (placeholder)

/**
 * Entry point for the planned AI Style Try-On, where a customer uploads a photo to preview
 * styles. Not built yet: nothing is uploaded or processed here.
 */
@Composable
fun TryOnScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(Space.screen)) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Spacer(Modifier.weight(1f))
        EmptyState(
            Icons.Rounded.AutoAwesome,
            "AI Style Try-On is coming soon",
            "Soon you'll be able to preview haircuts and styles on your own photo before you book. We'll let you know when it's ready.",
        )
        Spacer(Modifier.weight(1.4f))
    }
}
