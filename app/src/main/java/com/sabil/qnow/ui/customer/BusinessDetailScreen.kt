package com.sabil.qnow.ui.customer

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import com.sabil.qnow.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.BusinessStatus
import com.sabil.qnow.domain.model.Review
import com.sabil.qnow.domain.model.Service
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.domain.queue.LiveBusiness
import com.sabil.qnow.ui.components.EmptyState
import com.sabil.qnow.ui.components.LiveDot
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.components.RatingRow
import com.sabil.qnow.ui.components.SectionHeader
import com.sabil.qnow.ui.components.Shimmer
import com.sabil.qnow.ui.components.StatusPill
import com.sabil.qnow.ui.components.TokenChip
import com.sabil.qnow.ui.components.formatMinutes
import com.sabil.qnow.ui.components.formatPrice
import com.sabil.qnow.ui.components.formatTime
import com.sabil.qnow.ui.navigation.TokenRoute
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space
import java.time.LocalDate

@Composable
fun BusinessDetailScreen(
    onBack: () -> Unit,
    onBooked: (TokenRoute) -> Unit,
    onToken: (String, String) -> Unit,
    vm: BusinessDetailViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.book() }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is DetailEvent.Booked -> onBooked(e.route)
                is DetailEvent.Error -> snackbar.showSnackbar(e.message)
            }
        }
    }

    val live = state.live
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            state.loading -> DetailSkeleton()
            live == null -> EmptyState(
                Icons.Rounded.Storefront, "Business not found", "It may have been removed.",
                Modifier.align(Alignment.Center), "Go back", onBack,
            )
            else -> DetailContent(live, state, vm, onOpenToken = { t -> onToken(live.business.id, t) })
        }

        // Floating header buttons over the photo.
        Row(Modifier.statusBarsPadding().padding(Space.sm).fillMaxWidth()) {
            RoundIcon(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            if (live != null) {
                RoundIcon(vm::toggleFavourite) {
                    val tint by animateColorAsState(if (state.favourite) Color(0xFFE5484D) else MaterialTheme.colorScheme.onSurface, label = "fav")
                    Icon(
                        if (state.favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (state.favourite) "Remove from favourites" else "Add to favourites",
                        tint = tint,
                    )
                }
            }
        }

        if (live != null) {
            BookBar(
                live = live,
                myToken = state.myToken,
                booking = state.booking,
                needsService = state.services.isNotEmpty() && state.selectedServices.isEmpty(),
                picked = state.selectedServices.takeIf { it.isNotEmpty() }?.let { list ->
                    val n = list.size
                    (if (n == 1) list.first().name else "$n services") + " · ~${state.totalMinutes} min · " + formatPrice(state.totalPrice, live.business.currencyCode)
                },
                onBook = {
                    if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.book()
                },
                onMyToken = { t -> onToken(live.business.id, t) },
                onLater = vm::openLater,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            val later by vm.later.collectAsStateWithLifecycle()
            if (later.open) {
                BookLaterSheet(
                    shopName = live.business.name,
                    services = state.services,
                    selectedIds = state.selectedServices.map { it.id }.toSet(),
                    currency = live.business.currencyCode,
                    onToggleService = vm::toggleService,
                    state = later,
                    onDay = vm::pickDay,
                    onTime = vm::pickTime,
                    onBook = vm::bookLater,
                    onDismiss = vm::closeLater,
                    autoAccept = live.business.autoAccept,
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 180.dp))
    }
}

/** "Your booking here": each booking as a calendar page, the time, and ✅ confirmed or ⏳ waiting. Tap to open it. */
@Composable
private fun MyBookingsHere(bookings: List<com.sabil.qnow.domain.model.QueueToken>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(if (bookings.size == 1) "Your booking here" else "Your bookings here", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        bookings.forEach { t ->
            val confirmed = !t.isRequest
            Surface(
                onClick = { onOpen(t.id) },
                shape = MaterialTheme.shapes.large,
                color = if (confirmed) Color(0xFFE8F5E9) else Color(0xFFFFF8E1),
                border = BorderStroke(1.5.dp, if (confirmed) Color(0xFF43A047) else Color(0xFFFFB300)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
                    com.sabil.qnow.ui.components.CalendarTile(t.dayKey, width = 48.dp)
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text(com.sabil.qnow.domain.model.clockTime(t.bookedFor ?: 0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            listOfNotNull(bookingDayLabel(t.dayKey), t.serviceName).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        if (confirmed) "✅ Confirmed" else "⏳ Waiting for OK",
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                        color = if (confirmed) Color(0xFF1B5E20) else Color(0xFF8D5A00),
                    )
                    Text("  ›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(onClick: () -> Unit, content: @Composable () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)),
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(live: LiveBusiness, state: DetailUiState, vm: BusinessDetailViewModel, onOpenToken: (String) -> Unit) {
    val biz = live.business
    // The big photo viewer: which list it shows and where it starts.
    var viewer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<List<com.sabil.qnow.domain.model.GalleryPhoto>, Int>?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    viewer?.let { (list, start) ->
        GalleryViewer(
            photos = list, start = start, loadFull = vm::fullPhoto,
            staff = biz.staff,
            onBookWith = { st ->
                vm.selectStaff(st.id)
                viewer = null
                android.widget.Toast.makeText(context, "✂️ ${st.name} ✓", android.widget.Toast.LENGTH_SHORT).show()
            },
            onDismiss = { viewer = null },
        )
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 210.dp)) {
        item { PhotoHeader(state.photos.map { it.bytes }) }
        item {
            Column(Modifier.padding(horizontal = Space.screen, vertical = Space.lg)) {
                Text(biz.category.label.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(Space.xs))
                Text(biz.name, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(Space.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(biz.status)
                    Spacer(Modifier.width(Space.md))
                    RatingRow(biz.rating, biz.ratingCount)
                }
                Spacer(Modifier.height(Space.md))
                InfoLine(Icons.Rounded.LocationOn, biz.address)
                biz.location?.let { loc ->
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    androidx.compose.material3.TextButton(onClick = { navigate(ctx, loc, biz.name, Travel.BIKE) }) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Navigation, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Space.xs))
                        Text("Get directions")
                    }
                }
                biz.publicPhone?.let { InfoLine(Icons.Rounded.Phone, it) }
            }
        }
        // The shop's offer, big and friendly near the top (no notification is ever sent for it).
        state.offers.forEach { p ->
            item(key = "offer-" + p.id) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color(0xFFFFF3E0),
                    border = BorderStroke(1.5.dp, Color(0xFFFFB74D)),
                    modifier = Modifier.padding(start = Space.screen, end = Space.screen, bottom = Space.md).fillMaxWidth(),
                ) {
                    Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                        Text("🏷️", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.width(Space.md))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFF5D4037))
                            if (p.subtitle.isNotBlank()) Text(p.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5D4037))
                            p.endsAtMillis?.let { end ->
                                val left = ((end - System.currentTimeMillis()) / 86_400_000L).toInt()
                                Text(if (left <= 0) "Ends today" else "Ends in $left day${if (left == 1) "" else "s"}", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE65100))
                            }
                        }
                    }
                }
            }
        }
        // Already booked here? Show it right at the top of the shop's page too.
        if (state.myBookings.isNotEmpty()) {
            item { MyBookingsHere(state.myBookings, onOpenToken, Modifier.padding(start = Space.screen, end = Space.screen, bottom = Space.md)) }
        }
        item { LiveQueueCard(live, Modifier.padding(horizontal = Space.screen), myTokenId = state.myToken) }
        if (biz.loyaltyEvery > 0) {
            item { LoyaltyCard(state.visits, biz.loyaltyEvery, biz.loyaltyReward.ifBlank { "a free visit" }, Modifier.padding(start = Space.screen, end = Space.screen, top = Space.md)) }
        }
        // "Our work": the barbers' best looks. Tap one to see it big and book that barber.
        if (state.gallery.isNotEmpty()) {
            item { OurWork(state.gallery, onOpen = { list, i -> viewer = list to i }, modifier = Modifier.padding(top = Space.xl)) }
        }
        item {
            SectionHeader("Services & rates", Modifier.padding(start = Space.screen, end = Space.screen, top = Space.xl, bottom = Space.sm))
        }
        if (state.people.size > 1) {
            item {
                Column(Modifier.padding(horizontal = Space.screen)) {
                    Text("Booking for", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.xs))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        state.people.forEach { p ->
                            FilterChip(
                                selected = state.person?.id == p.id,
                                onClick = { vm.selectPerson(p.id) },
                                label = { Text(if (p.isChild) "${p.name} (child)" else p.name) },
                                shape = CircleShape,
                            )
                        }
                    }
                    Spacer(Modifier.height(Space.sm))
                }
            }
        }
        if (biz.services.isEmpty()) {
            item { Text("No services listed yet.", Modifier.padding(horizontal = Space.screen), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(state.services, key = { it.id }) { s ->
            ServiceRow(s, biz.currencyCode, selected = state.selectedServices.any { it.id == s.id }, onClick = { vm.toggleService(s) })
        }
        if (biz.staff.isNotEmpty()) {
            item {
                Column(Modifier.padding(start = Space.screen, end = Space.screen, top = Space.md)) {
                    Text("Barber", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.xs))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        FilterChip(selected = state.staff == null, onClick = { vm.selectStaff(null) }, label = { Text("Anyone") }, shape = CircleShape)
                        biz.staff.forEach { st ->
                            val hasPhotos = st.photoIds.isNotEmpty() || state.gallery.any { it.staffId == st.id }
                            FilterChip(
                                selected = state.staff?.id == st.id, onClick = { vm.selectStaff(st.id) },
                                label = { Text(if (hasPhotos) "${st.name} 📷" else st.name) }, shape = CircleShape,
                            )
                        }
                    }
                    val theirLooks = state.gallery.filter { it.staffId != null && it.staffId == state.staff?.id }
                    if (state.staffPhotos.isNotEmpty() || theirLooks.isNotEmpty()) {
                        Spacer(Modifier.height(Space.sm))
                        Text("${state.staff?.name}'s work", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(Space.xs))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            theirLooks.forEachIndexed { i, p ->
                                LookTile(p, showBarber = false, onClick = { viewer = theirLooks to i }, modifier = Modifier.size(120.dp))
                            }
                            state.staffPhotos.forEach { p -> com.sabil.qnow.ui.business.PhotoThumb(p.bytes, Modifier.size(120.dp)) }
                        }
                    }
                }
            }
        }
        if (state.services.size > 1) {
            item {
                Text(
                    "Tick everything you want done. Time and price add up.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.xs),
                )
            }
        }
        item { SectionHeader("Opening hours", Modifier.padding(start = Space.screen, end = Space.screen, top = Space.xl, bottom = Space.sm)) }
        item { HoursCard(biz, Modifier.padding(horizontal = Space.screen)) }
        item { SectionHeader("Reviews", Modifier.padding(start = Space.screen, end = Space.screen, top = Space.xl, bottom = Space.sm)) }
        if (state.reviews.isEmpty()) {
            item {
                Text(
                    "No reviews yet. Reviews come from verified customers after their visit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.screen),
                )
            }
        }
        items(state.reviews, key = { it.id }) { ReviewItem(it) }
    }
}

@Composable
private fun PhotoHeader(photos: List<ByteArray>) {
    Box(Modifier.fillMaxWidth().height(280.dp).background(QNowTheme.extended.heroGradient)) {
        if (photos.isNotEmpty()) {
            val pager = rememberPagerState { photos.size }
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                AsyncImage(photos[page], null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            if (photos.size > 1) {
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = Space.xl)) {
                    repeat(photos.size) { i ->
                        Box(
                            Modifier.padding(3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                                .background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.5f)),
                        )
                    }
                }
            }
        } else {
            Icon(Icons.Rounded.Storefront, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(96.dp).align(Alignment.Center))
        }
        Box(
            Modifier.fillMaxWidth().height(96.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
        )
    }
}

@Composable
private fun InfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(Space.sm))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Live queue, numbers only. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveQueueCard(live: LiveBusiness, modifier: Modifier = Modifier, highlight: Int? = null, myTokenId: String? = null) {
    // The customer's own live token here, if they've already joined.
    val mine = live.tokens.firstOrNull { it.status.isActive && (it.id == myTokenId || (highlight != null && it.number == highlight)) }
    val myEstimate = mine?.let { live.summary.estimates[it.id] }
    QCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveDot(QNowTheme.extended.open, 8.dp)
                Spacer(Modifier.width(Space.sm))
                Text("Live queue", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${live.business.activeChairs} chair${if (live.business.activeChairs == 1) "" else "s"} active", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(Space.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                when {
                    // Already in the chair (or being called).
                    mine != null && mine.status != TokenStatus.WAITING -> {
                        Metric(Icons.Rounded.People, "${live.summary.waitingCount}", "waiting", Modifier.weight(1f))
                        Metric(Icons.Rounded.Timer, "Now", "it's your turn", Modifier.weight(1f))
                    }
                    // Joined and waiting: show their own place and wait, and the clock time of their turn.
                    myEstimate != null -> {
                        Metric(Icons.Rounded.People, "${myEstimate.peopleAhead}", "people ahead of you", Modifier.weight(1f))
                        Metric(Icons.Rounded.Timer, formatMinutes(myEstimate.waitMinutes), "your turn ≈ ${com.sabil.qnow.ui.components.clockAfter(myEstimate.waitMinutes)}", Modifier.weight(1f))
                    }
                    else -> {
                        Metric(Icons.Rounded.People, "${live.summary.waitingCount}", "waiting", Modifier.weight(1f))
                        Metric(Icons.Rounded.Timer, formatMinutes(live.summary.newcomerWaitMinutes), "join now: turn ≈ ${com.sabil.qnow.ui.components.clockAfter(live.summary.newcomerWaitMinutes)}", Modifier.weight(1f))
                    }
                }
            }
            val serving = live.tokens.filter { it.status == TokenStatus.SERVING || it.status == TokenStatus.GRACE }
            // The real serving order: numbers and today's 📅 bookings mixed by when each gets a chair.
            // Late bookings who aren't here yet aren't in the line, so they aren't shown.
            val waiting = com.sabil.qnow.domain.queue.WaitEstimator.displayOrder(live.tokens, live.summary)
                .filter { it.id in live.summary.estimates }
            if (serving.isNotEmpty()) {
                Spacer(Modifier.height(Space.lg))
                Text("Now serving", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Space.sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    serving.forEach { TokenChip(it.number, highlighted = it.id == myTokenId || (!it.isBooking && it.number == highlight), serving = true, text = it.label) }
                }
            }
            Spacer(Modifier.height(Space.lg))
            Text("Up next", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (waiting.any { it.isBooking }) {
                // The same calendar icon the booked chips use, then what it means.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        " = booked for that time. Counted in everyone's wait.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(Space.sm))
            if (waiting.isEmpty()) {
                Text("Nobody waiting — you'd be first!", style = MaterialTheme.typography.bodyMedium)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    waiting.take(24).forEach { TokenChip(it.number, highlighted = it.id == myTokenId || (!it.isBooking && it.number == highlight), text = it.label) }
                    if (waiting.size > 24) Text("+${waiting.size - 24} more", Modifier.align(Alignment.CenterVertically))
                }
            }
        }
    }
}

@Composable
private fun ServiceRow(s: Service, currencyCode: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.xs).fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = Space.sm, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = { onClick() })
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(" ~${s.durationMinutes} min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(formatPrice(s.price, currencyCode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = Space.sm))
        }
    }
}

private val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
private fun HoursCard(biz: Business, modifier: Modifier = Modifier) {
    val today = LocalDate.now().dayOfWeek.value
    QCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (biz.hours.isEmpty()) Text("Hours not listed.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            biz.hours.sortedBy { it.day }.forEach { h ->
                val isToday = h.day == today
                Row {
                    Text(
                        dayNames.getOrElse(h.day - 1) { "?" } + if (isToday) "  (today)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (h.open) "${formatTime(h.opensAt)} – ${formatTime(h.closesAt)}" else "Closed",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (h.open) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewItem(r: Review) {
    Column(Modifier.padding(horizontal = Space.screen, vertical = Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(5) { i ->
                Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = if (i < r.rating) QNowTheme.extended.star else MaterialTheme.colorScheme.outlineVariant)
            }
            Spacer(Modifier.width(Space.sm))
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
            Text(" Verified visit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
        }
        if (r.comment.isNotBlank()) {
            Spacer(Modifier.height(Space.xs))
            Text(r.comment, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun BookBar(
    live: LiveBusiness,
    myToken: String?,
    booking: Boolean,
    picked: String?,
    needsService: Boolean,
    onBook: () -> Unit,
    onMyToken: (String) -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Customers can still take a token while the shop is on a short break.
    val open = live.business.status != BusinessStatus.CLOSED
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 16.dp,
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0), bottomEnd = androidx.compose.foundation.shape.CornerSize(0)),
    ) {
      Column(Modifier.navigationBarsPadding().padding(Space.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Estimated wait", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatMinutes(live.summary.newcomerWaitMinutes), style = MaterialTheme.typography.headlineSmall)
                if (needsService && myToken == null) Text("Tick the services you want", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                picked?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            }
            when {
                myToken != null -> PrimaryButton("View my token", onClick = { onMyToken(myToken) }, containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)
                // "Get token now": a ticket picture and "now", so it reads apart from "Book for later" below.
                else -> PrimaryButton(
                    text = when (live.business.status) {
                        BusinessStatus.OPEN -> if (needsService) "Pick a service" else "Get token now"
                        BusinessStatus.ON_BREAK -> if (needsService) "Pick a service" else "Get token · on a break"
                        BusinessStatus.CLOSED -> "Closed now"
                    },
                    onClick = onBook,
                    icon = if (open && !needsService) Icons.Rounded.ConfirmationNumber else null,
                    enabled = open && !needsService,
                    loading = booking,
                )
            }
        }
        // "Book for later", said in words and with a calendar, so everyone sees they can pick a day
        // and time. Works even when the shop is closed right now; the sheet asks for a service first.
        if (live.business.bookingOn) {
            Spacer(Modifier.height(Space.sm))
            Surface(
                onClick = onLater,
                shape = MaterialTheme.shapes.large,
                color = Color(0xFFE8F5E9),
                border = BorderStroke(1.5.dp, Color(0xFF43A047)),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Row(Modifier.padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF43A047)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(20.dp), tint = Color.White)
                    }
                    Spacer(Modifier.width(Space.md))
                    Text("Book for later", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20))
                    Text("  ·  pick a day & time", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF2E7D32), maxLines = 1)
                }
            }
        }
      }
    }
}

@Composable
private fun DetailSkeleton() {
    Column {
        Shimmer(Modifier.fillMaxWidth().height(280.dp), MaterialTheme.shapes.extraSmall)
        Column(Modifier.padding(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Shimmer(Modifier.width(220.dp).height(32.dp))
            Shimmer(Modifier.width(160.dp).height(20.dp))
            Shimmer(Modifier.fillMaxWidth().height(180.dp), MaterialTheme.shapes.large)
        }
    }
}
