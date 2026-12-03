package com.sabil.qnow.ui.business

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.domain.queue.BookingSlots
import com.sabil.qnow.domain.queue.DayKey
import com.sabil.qnow.domain.repository.BusinessRepository
import com.sabil.qnow.domain.repository.QueueRepository
import com.sabil.qnow.ui.components.EmptyState
import com.sabil.qnow.ui.components.SectionHeader
import com.sabil.qnow.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** How many booking requests wait for the shop's yes: drives the ❗ on the Bookings tab. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PendingRequestsViewModel @Inject constructor(businesses: BusinessRepository, queue: QueueRepository) : ViewModel() {
    val count = businesses.observeMyBusiness()
        .map { biz -> biz?.let { Triple(it.id, DayKey.of(System.currentTimeMillis(), it.utcOffsetMinutes), it.utcOffsetMinutes) } }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            if (key == null) flowOf(0)
            else queue.observeBookings(key.first, key.second).map { list ->
                list.count { it.status == TokenStatus.REQUESTED && !BookingSlots.requestExpired(it, System.currentTimeMillis(), key.third) }
            }
        }
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

/**
 * The barber's Bookings tab: requests waiting for a yes (one by one: ✓ Approve or a kind
 * "Can't make it"), then the confirmed bookings for the coming days. Kept apart from the Queue
 * page so the work in the chair isn't interrupted.
 */
@Composable
fun BookingsScreen(vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    val biz = s.live?.business

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            item { SellerHeader("Bookings", "Approve requests one by one, and see who's coming on which day.") }
            if (s.requests.isNotEmpty()) {
                item { RequestsHeader(s.requests.size, Modifier.padding(horizontal = Space.screen)) }
                items(s.requests, key = { "req-" + it.id }) { t ->
                    val holder = s.upcomingHolders[t.id]
                    RequestCard(
                        token = t,
                        label = holder?.label,
                        currency = biz?.currencyCode ?: "INR",
                        busy = t.id in s.busy,
                        onApprove = { vm.approve(t) },
                        onDecline = { reason -> vm.decline(t, reason) },
                        onPhone = holder?.customerId?.let { customerId ->
                            biz?.let { b ->
                                { com.sabil.qnow.ui.call.CallActivity.callCustomer(context, b.id, t.id, customerId, b.name, holder.label.ifBlank { "Customer" }, t.number) }
                            }
                        },
                        modifier = Modifier.padding(horizontal = Space.screen).animateItem(),
                    )
                }
            }
            item { SectionHeader("🗓️ Confirmed bookings · ${s.upcoming.size}", Modifier.padding(start = Space.screen, end = Space.screen, top = Space.md)) }
            if (!s.loading && s.upcoming.isEmpty() && s.requests.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Rounded.EventAvailable, "No bookings yet",
                        "When customers book a day and time, their requests show here for you to approve.",
                    )
                }
            }
            items(s.upcoming.take(60), key = { "up-" + it.id }) { t ->
                UpcomingBookingRow(
                    token = t,
                    label = s.upcomingHolders[t.id]?.label,
                    busy = t.id in s.busy,
                    onCancel = { vm.cancelBooking(t) },
                    modifier = Modifier.padding(horizontal = Space.screen).animateItem(),
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = Space.lg))
    }
}
