package com.sabil.qnow.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.sabil.qnow.domain.model.GalleryPhoto
import com.sabil.qnow.domain.model.Staff
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space

/**
 * "Our work" on a shop's page: a row of the barbers' best looks, newest first. When more than
 * one barber has photos, chips filter by barber, so customers can pick the hands they like.
 */
@Composable
fun OurWork(photos: List<GalleryPhoto>, onOpen: (List<GalleryPhoto>, Int) -> Unit, modifier: Modifier = Modifier) {
    var barber by remember { mutableStateOf<String?>(null) }
    val barbers = remember(photos) {
        photos.filter { it.staffId != null }.groupBy { it.staffId!! }
            .map { (id, list) -> Triple(id, list.first().staffName ?: "", list.size) }
            .sortedByDescending { it.third }
    }
    val shown = if (barber == null) photos else photos.filter { it.staffId == barber }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = Space.screen), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PhotoLibrary, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Space.sm))
            Text("Our work", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${photos.size} 📷", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (barbers.size > 1) {
            Spacer(Modifier.height(Space.sm))
            LazyRow(contentPadding = PaddingValues(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                item { FilterChip(barber == null, onClick = { barber = null }, label = { Text("All") }, shape = CircleShape) }
                barbers.forEach { (id, name, count) ->
                    item(key = id) {
                        FilterChip(barber == id, onClick = { barber = id }, label = { Text("✂️ $name · $count") }, shape = CircleShape)
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.sm))
        LazyRow(contentPadding = PaddingValues(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            itemsIndexed(shown, key = { _, p -> p.id }) { i, p ->
                LookTile(p, showBarber = barber == null, onClick = { onOpen(shown, i) }, modifier = Modifier.size(width = 148.dp, height = 184.dp))
            }
        }
    }
}

/** One look: the photo, with the barber's name and the look's name over a dark fade. */
@Composable
fun LookTile(photo: GalleryPhoto, showBarber: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick)) {
        AsyncImage(photo.thumb, photo.style.ifBlank { null }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        val caption = listOfNotNull(photo.style.ifBlank { null }, photo.staffName?.takeIf { showBarber }?.let { "✂️ $it" })
        if (caption.isNotEmpty()) {
            Box(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                    .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 8.dp),
            ) {
                Column {
                    caption.forEach { line ->
                        Text(line, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * The look full screen: swipe through, the full-size photo loads over the preview, and a big
 * green button books the barber who did it.
 */
@Composable
fun GalleryViewer(
    photos: List<GalleryPhoto>,
    start: Int,
    loadFull: suspend (String) -> ByteArray?,
    staff: List<Staff>,
    onBookWith: (Staff) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start.coerceIn(0, (photos.size - 1).coerceAtLeast(0))) { photos.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val p = photos[page]
                var full by remember(p.id) { mutableStateOf<ByteArray?>(null) }
                LaunchedEffect(p.id) { full = loadFull(p.id) }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(full ?: p.thumb, p.style.ifBlank { null }, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    if (full == null) CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
                }
            }
            // Top: close and "3 / 12".
            Row(Modifier.statusBarsPadding().padding(Space.sm).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (photos.size > 1) Text("${pager.currentPage + 1} / ${photos.size}", color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = Space.md))
            }
            // Bottom: what it is, who did it, and book them.
            val p = photos.getOrNull(pager.currentPage)
            if (p != null) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                        .navigationBarsPadding().padding(Space.screen),
                ) {
                    if (p.style.isNotBlank()) Text(p.style, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    p.staffName?.let { Text("✂️ by $it", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium) }
                    // Only a barber who still works there can be booked.
                    val barber = staff.firstOrNull { it.id == p.staffId }
                    if (barber != null) {
                        Spacer(Modifier.height(Space.md))
                        PrimaryButton(
                            "Book with ${barber.name}", onClick = { onBookWith(barber) },
                            icon = Icons.Rounded.ContentCut, height = 60.dp,
                            containerColor = Color(0xFF43A047), contentColor = Color.White,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
