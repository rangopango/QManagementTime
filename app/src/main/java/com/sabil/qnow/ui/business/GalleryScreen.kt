package com.sabil.qnow.ui.business

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.sabil.qnow.domain.model.GalleryPhoto
import com.sabil.qnow.domain.model.Staff
import com.sabil.qnow.domain.repository.BusinessRepository
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Quick names for a look, so barbers rarely have to type. */
private val LOOK_NAMES = listOf("Fade", "Taper", "Crew cut", "Undercut", "Beard", "Kids cut", "Hair colour", "Hair spa", "Bridal", "Facial")

private val Green = Color(0xFF43A047)

@HiltViewModel
class SellerGalleryViewModel @Inject constructor(
    private val businesses: BusinessRepository,
) : ViewModel() {
    val staff = businesses.observeMyBusiness().map { it?.staff.orEmpty() }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** null while loading. */
    val photos = businesses.observeMyGallery()
        .map<List<GalleryPhoto>, List<GalleryPhoto>?> { it }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Photos still being shrunk and sent. */
    val uploading = MutableStateFlow(0)
    val message = MutableStateFlow<String?>(null)

    fun add(uris: List<Uri>, staff: Staff?, style: String) {
        val room = BusinessRepository.GALLERY_MAX - (photos.value?.size ?: 0)
        val batch = uris.take(room.coerceAtLeast(0))
        if (batch.isEmpty()) { message.value = "The gallery is full (${BusinessRepository.GALLERY_MAX}). Remove an old photo first."; return }
        uploading.value += batch.size
        viewModelScope.launch {
            var failed = 0
            // One at a time keeps each request small on a slow connection.
            batch.forEach { uri ->
                runCatching { businesses.addGalleryPhoto(uri, staff, style) }.onFailure { failed++ }
                uploading.value -= 1
            }
            message.value = when {
                failed == 0 -> if (batch.size == 1) "Added to your gallery ✓" else "${batch.size} photos added ✓"
                failed == batch.size -> "Couldn't upload. Check your connection and try again."
                else -> "${batch.size - failed} added, $failed didn't upload. Try those again."
            }
        }
    }

    fun remove(id: String) = viewModelScope.launch {
        runCatching { businesses.removeGalleryPhoto(id) }.onFailure { message.value = "Couldn't remove. Check your connection." }
    }

    fun consumeMessage() { message.value = null }
}

/**
 * The shop's gallery: the barbers' best looks, shown to customers on the shop page as "Our work".
 * Add from the camera or the phone's photos, tag who did it, give the look a name (one tap).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(header: Boolean = true, vm: SellerGalleryViewModel = hiltViewModel()) {
    val photos by vm.photos.collectAsStateWithLifecycle()
    val staff by vm.staff.collectAsStateWithLifecycle()
    val uploading by vm.uploading.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    // Picked photos waiting for "who did it?".
    var pending by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<GalleryPhoto?>(null) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }

    // One tap and done: a photo goes straight into the gallery, no questions (one barber = his name
    // is added by itself). Names can still be given from the photo later.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) vm.add(uris, staff.singleOrNull(), "")
    }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) vm.add(listOf(Uri.parse(u)), staff.singleOrNull(), "")
    }
    fun launchCamera() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "look-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraUri = uri.toString()
        shoot.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera()
    }
    val takePhoto = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera()
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    val pickPhotos = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    val all = photos.orEmpty()
    val shown = if (filter == null) all else all.filter { it.staffId == filter }
    val full = all.size >= BusinessRepository.GALLERY_MAX

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(112.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (header) item(span = { GridItemSpan(maxLineSpan) }) {
                SellerHeader("Gallery", "Show your best work. Customers see it on your shop page and can book the barber who did it.")
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(horizontal = Space.screen, vertical = Space.sm)) {
                    // Two big buttons: picture first.
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        PrimaryButton(
                            "Camera", onClick = takePhoto, icon = Icons.Rounded.PhotoCamera, enabled = !full, height = 64.dp,
                            containerColor = Green, contentColor = Color.White, modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            "Photos", onClick = pickPhotos, icon = Icons.Rounded.AddPhotoAlternate, enabled = !full, height = 64.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(Space.sm))
                    Text(
                        if (full) "Gallery full (${all.size}/${BusinessRepository.GALLERY_MAX}). Remove an old photo to add a new one."
                        else "${all.size} of ${BusinessRepository.GALLERY_MAX} photos · Tip: good light, face and back of the head.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (uploading > 0) {
                        Spacer(Modifier.height(Space.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CloudUpload, null, tint = Green)
                            Spacer(Modifier.width(Space.sm))
                            Text("Uploading $uploading…", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(Space.xs))
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green)
                    }
                }
            }
            // Filter by barber, when photos are tagged.
            val barbers = all.mapNotNull { p -> p.staffId?.let { it to (p.staffName ?: "") } }.distinctBy { it.first }
            if (barbers.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        item { FilterChip(filter == null, onClick = { filter = null }, label = { Text("All · ${all.size}") }, shape = CircleShape) }
                        items(barbers, key = { it.first }) { (id, name) ->
                            FilterChip(filter == id, onClick = { filter = id }, label = { Text("✂️ $name · ${all.count { it.staffId == id }}") }, shape = CircleShape)
                        }
                    }
                }
            }
            if (photos != null && all.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(Space.xxl), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(96.dp).clip(CircleShape).background(Green.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(48.dp), tint = Green)
                        }
                        Spacer(Modifier.height(Space.lg))
                        Text("No photos yet", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "After a great haircut, tap Camera and take a photo. Shops with photos get more bookings.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
            items(shown, key = { it.id }) { p ->
                Box(Modifier.aspectRatio(0.8f).padding(horizontal = 0.dp)) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        AsyncImage(p.thumb, p.style.ifBlank { null }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        val caption = listOfNotNull(p.style.ifBlank { null }, p.staffName?.let { "✂️ $it" }).joinToString(" · ")
                        if (caption.isNotBlank()) {
                            Box(
                                Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                                    .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
                            ) { Text(caption, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable(onClickLabel = "Remove photo") { confirmRemove = p },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, "Remove photo", Modifier.size(18.dp), tint = Color.White) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = Space.lg))
    }

    if (pending.isNotEmpty()) {
        TagSheet(
            uris = pending, staff = staff,
            onAdd = { who, look -> vm.add(pending, who, look); pending = emptyList() },
            onDismiss = { pending = emptyList() },
        )
    }

    confirmRemove?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            icon = { Icon(Icons.Rounded.Close, null) },
            title = { Text("Remove this photo?") },
            text = { Text("Customers won't see it any more.") },
            confirmButton = { TextButton(onClick = { vm.remove(p.id); confirmRemove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Keep") } },
        )
    }
}

/** After picking: who did it (one tap on a name) and what the look is called (one tap on a chip). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TagSheet(uris: List<Uri>, staff: List<Staff>, onAdd: (Staff?, String) -> Unit, onDismiss: () -> Unit) {
    var who by remember { mutableStateOf(staff.singleOrNull()) }
    var look by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = Space.screen).padding(bottom = Space.lg)) {
            Text(if (uris.size == 1) "Add this photo" else "Add ${uris.size} photos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(Space.md))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(uris, key = { it.toString() }) { u ->
                    AsyncImage(u, null, contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)))
                }
            }
            if (staff.isNotEmpty()) {
                Spacer(Modifier.height(Space.lg))
                Text("✂️ Who did it?", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Space.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FilterChip(who == null, onClick = { who = null }, label = { Text("The shop") }, shape = CircleShape)
                    staff.forEach { st -> FilterChip(who?.id == st.id, onClick = { who = st }, label = { Text(st.name) }, shape = CircleShape) }
                }
            }
            Spacer(Modifier.height(Space.lg))
            Text("💇 Name of the look (optional)", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Space.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                LOOK_NAMES.forEach { n -> FilterChip(look == n, onClick = { look = if (look == n) "" else n }, label = { Text(n) }, shape = CircleShape) }
            }
            Spacer(Modifier.height(Space.sm))
            OutlinedTextField(
                value = look, onValueChange = { look = it.take(40) }, singleLine = true,
                label = { Text("Or type a name") }, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Space.xl))
            PrimaryButton(
                "Add to gallery", onClick = { onAdd(who, look) }, icon = Icons.Rounded.CloudUpload, height = 64.dp,
                containerColor = Green, contentColor = Color.White, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
