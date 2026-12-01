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
                BookingSummary(token, live.business.name, live.business.currencyCode, live.business.services)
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
                if (!later) LiveQueueCard(live, highlight = token.number.takeIf { !token.isBooking }, myTokenId = token.id)
                // Help the customer get there while the token is live.
                if (token.status.isActive && !expired) live.business.location?.let { loc ->
                    RouteCard(loc, live.business.name, waitMinutes = if (token.status == TokenStatus.WAITING) state.estimate?.waitMinutes else 0)
                }
                when {
                    token.status == TokenStatus.WAITING && !expired -> SecondaryButton(
                        if (token.isBooking) "Cancel my booking" else "Cancel my token", onClick = { confirmCancel = true }, modifier = Modifier.fillMaxWidth(),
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
            title = { Text(if (token?.isBooking == true) "Cancel this booking?" else "Cancel token #${token?.number}?") },
            text = { Text("You'll lose your place in the queue. You can book again, but you'll join at the back.") },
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
                Text(if (token.isBooking) "BOOKED" else "TOKEN", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                com.sabil.qnow.ui.components.TokenMark(token)
            }
        }
        Spacer(Modifier.height(Space.lg))
        AnimatedContent(token.status to wait, label = "status") { (status, minutes) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val (title, subtitle) = when {
                    token.status.isActive && token.dayKey < todayKey() -> "Token expired" to "This token was for an earlier day. Book a new one anytime."
                    // A booking for a later day: just the date and time to come.
                    token.isBooking && status == TokenStatus.WAITING && token.dayKey > todayKey() ->
                        "You're booked" to "Come on ${bookingDayLabel(token.dayKey)} at ${com.sabil.qnow.domain.model.clockTime(token.bookedFor!!)}"
                    else -> when (status) {
                    TokenStatus.WAITING -> formatMinutes(minutes) to if (minutes <= 5) "Almost there — head over now" else "estimated time remaining"
                    TokenStatus.SERVING -> "It's your turn!" to "Please go to the counter"
                    TokenStatus.GRACE -> "You've been called" to "Please come in now, or your token will be skipped"
                    TokenStatus.DONE -> "All done" to "Thanks for visiting"
                    TokenStatus.NO_SHOW -> "Token skipped" to "You weren't there when called. You can book again."
                    TokenStatus.CANCELLED -> "Token cancelled" to "You can book again anytime"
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
                        item { SectionLabel("📅 Upcoming bookings") }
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

/**
 * Many phones close apps in the background to save battery; then the shop's call can't ring.
 * Shown only until the customer allows QNow to keep running (one tap, asked by Android itself).
 */
@android.annotation.SuppressLint("BatteryLife")
@Composable
private fun KeepRunningCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val power = remember { context.getSystemService(android.os.PowerManager::class.java) }
    var allowed by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        allowed = power.isIgnoringBatteryOptimizations(context.packageName)
    }
    if (allowed) return
    QCard(Modifier.fillMaxWidth(), color = Color(0xFFFFF3E0)) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFFFFA000)), contentAlignment = Alignment.Center) {
                Text("🔋", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(Space.md))
            Text(
                "So the shop's calls can ring, let QNow keep running in the background.",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5D4037), modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Space.sm))
            androidx.compose.material3.Button(
                onClick = {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData(android.net.Uri.parse("package:${context.packageName}")),
                        )
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF43A047), contentColor = Color.White),
            ) { Text("Allow") }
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
        else -> "In line" to MaterialTheme.colorScheme.primary
    }
    QCard(modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = Space.lg, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            Box(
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
