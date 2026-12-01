package com.sabil.qnow.ui.customer

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.data.ai.FreeStylist
import com.sabil.qnow.domain.ai.HairStyles
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.max

/** A photo taken in the Style camera: the original, and the new look once it's ready. */
data class StyleShot(
    val before: Bitmap,
    val after: Bitmap? = null,
    val label: String,
    val working: Boolean = false,
    val error: String? = null,
    /** True when [after] is only the quick live colour (offer "Make it real"). */
    val quick: Boolean = false,
)

@HiltViewModel
class LiveMirrorViewModel @Inject constructor(
    val stylist: FreeStylist,
    private val ai: com.sabil.qnow.data.ai.FreeAiStylist,
) : ViewModel() {
    val shot = kotlinx.coroutines.flow.MutableStateFlow<StyleShot?>(null)
    /** The customer agreed to send photos to the free online AI (asked once per visit). */
    var consented = false
    private var job: kotlinx.coroutines.Job? = null

    /** Shows the quick live-colour photo straight away. */
    fun showQuick(before: Bitmap, after: Bitmap, label: String) { shot.value = StyleShot(before, after, label, quick = true) }

    /** Real-looking result from the free AI (about 30 seconds). */
    fun makeReal(before: Bitmap, picks: List<com.sabil.qnow.domain.ai.StyleOption>, label: String) {
        job?.cancel()
        shot.value = StyleShot(before, null, label, working = true)
        job = viewModelScope.launch {
            val photo = before.let {
                val s = 1024f / max(it.width, it.height)
                if (s < 1f) Bitmap.createScaledBitmap(it, (it.width * s).toInt(), (it.height * s).toInt(), true) else it
            }
            runCatching { ai.restyle(photo, ai.instruction(picks.map { it.prompt })) }
                .onSuccess { r -> shot.value = shot.value?.copy(after = r, working = false, quick = false) }
                .onFailure { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    shot.value = shot.value?.copy(
                        working = false,
                        error = if (e is com.sabil.qnow.data.ai.FreeAiBusyException) e.message else "Couldn't make the look. Check your internet and try again.",
                    )
                }
        }
    }

    fun closeShot() { job?.cancel(); shot.value = null }
}

private val Coral = Color(0xFFFF6B4A)
private val Violet = Color(0xFF7B5CFF)
private val Pink = Color(0xFFFF3D8B)

/**
 * Live mirror: the sharp front camera with the hair recoloured in real time, like a camera filter.
 * Frames are processed on the phone and never stored or uploaded unless you tap the shutter.
 */
@Composable
fun LiveMirrorScreen(onClose: () -> Unit, onFindBarber: () -> Unit = {}, vm: LiveMirrorViewModel = hiltViewModel()) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            LiveView(vm, onClose, onFindBarber)
        } else {
            Column(Modifier.align(Alignment.Center).padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Face, null, tint = Color.White, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(Space.md))
                Text("Allow the camera to use the Style camera", color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Space.md))
                PrimaryButton("Allow camera", onClick = { permission.launch(Manifest.permission.CAMERA) })
            }
            GlassButton(Modifier.statusBarsPadding().padding(Space.md), onClose)
        }
    }
}

@Composable
private fun LiveView(vm: LiveMirrorViewModel, onClose: () -> Unit, onFindBarber: () -> Unit) {
    val stylist = vm.stylist
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val colours = HairStyles.colours.options

    var overlay by remember { mutableStateOf<Bitmap?>(null) }
    var layers by remember { mutableStateOf<FreeStylist.DyeLayers?>(null) }
    val blending = android.os.Build.VERSION.SDK_INT >= 29 // real-dye blend modes; older phones use the plain layer
    var cameraReady by remember { mutableStateOf(false) }
    var lastHairSeen by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var index by remember { mutableStateOf(colours.indexOfFirst { it.id == "burgundy" }.coerceAtLeast(0)) } // -1 = original
    var strength by remember { mutableFloatStateOf(0.9f) }
    var comparing by remember { mutableStateOf(false) }
    var lastShot by remember { mutableStateOf<Bitmap?>(null) }
    val flash = remember { Animatable(0f) }
    var shutterDown by remember { mutableStateOf(false) }
    val shutterScale by animateFloatAsState(if (shutterDown) 0.86f else 1f, label = "shutter")

    // Style camera: a haircut and a beard can be picked too (made real by the AI when you snap).
    var group by remember { mutableStateOf(HairStyles.colours.id) }
    var cut by remember { mutableStateOf<com.sabil.qnow.domain.ai.StyleOption?>(null) }
    var beard by remember { mutableStateOf<com.sabil.qnow.domain.ai.StyleOption?>(null) }
    var askConsent by remember { mutableStateOf<(() -> Unit)?>(null) }
    val shot by vm.shot.collectAsStateWithLifecycle()
    fun withConsent(action: () -> Unit) { if (vm.consented) action() else askConsent = action }

    val selectedId = colours.getOrNull(index)?.id
    val colourRef = remember { AtomicReference<String?>(selectedId) }
    val strengthRef = remember { AtomicReference(strength) }
    colourRef.set(selectedId)
    strengthRef.set(strength)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE // lets us grab the picture for photos
        }
    }

    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            provider = future.get()
            val fourThree = AspectRatioStrategy(androidx.camera.core.AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(fourThree).build())
                .build().also { it.surfaceProvider = previewView.surfaceProvider }
            runCatching {
                provider?.unbindAll()
                provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }

    // Colour the exact picture shown on screen (so the colour can never sit off the hair):
    // grab it, shrink it, find and dye the hair off the main thread, then draw it on top.
    LaunchedEffect(previewView) {
        while (true) {
            val id = colourRef.get()
            val full = if (id != null || !cameraReady) previewView.bitmap else null
            if (full != null) cameraReady = true
            if (id == null || full == null) {
                overlay = null; layers = null
                delay(120)
                continue
            }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    val s = 400f / full.width
                    val small = Bitmap.createScaledBitmap(full, 400, (full.height * s).toInt(), true)
                    if (blending) stylist.liveDye(small, id, strengthRef.get()) else stylist.liveOverlay(small, id, strengthRef.get())?.first
                }.getOrNull()
            }
            if (colourRef.get() == id) {
                if (blending) layers = result as? FreeStylist.DyeLayers else overlay = result as? Bitmap
                if (result != null) lastHairSeen = System.currentTimeMillis()
            }
            delay(16)
        }
    }

    // "Bring your face into view" when no hair has been found for a moment.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis() } }
    val noHair = cameraReady && selectedId != null && now - lastHairSeen > 1500

    fun pick(i: Int) { index = i.coerceIn(-1, colours.lastIndex) }

    Box(Modifier.fillMaxSize()) {
        // Camera + hair colour. Hold to see the original, swipe sideways to change colour.
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        comparing = true
                        tryAwaitRelease()
                        comparing = false
                    })
                }
                .pointerInput(Unit) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (abs(dx) > 80) pick(index + if (dx < 0) 1 else -1) },
                        onHorizontalDrag = { _, d -> dx += d },
                    )
                },
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            val o = overlay
            val ly = layers
            if (!comparing && blending && ly != null) {
                DyeCanvas(ly)
            } else if (!comparing && !blending && o != null) {
                Image(o.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }

        if (!cameraReady) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(Space.sm))
                Text("Starting camera…", color = Color.White)
            }
        }

        // Camera flash.
        Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))

        // ---------------- top bar
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                .statusBarsPadding().padding(Space.md),
        ) {
            GlassButton(Modifier.align(Alignment.CenterStart), onClose)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                LiveBadge()
                Spacer(Modifier.height(6.dp))
                AnimatedContent(
                    targetState = if (comparing) "Original" else listOfNotNull(cut?.name, beard?.name, colours.getOrNull(index)?.name).joinToString(" + ").ifEmpty { "Original" },
                    transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.85f)) togetherWith fadeOut(tween(120)) },
                    label = "name",
                ) { name ->
                    Text(name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                AnimatedVisibility(cut != null || beard != null, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut()) {
                    Row(Modifier.padding(top = 8.dp)) {
                        HintChip(Icons.Rounded.AutoAwesome, "Tap the camera button: AI makes this cut on you (~30 s)")
                    }
                }
            }
        }

        // ---------------- hints
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(noHair, enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut()) {
                HintChip(Icons.Rounded.Face, "Bring your face and hair into the frame")
            }
        }

        // ---------------- bottom panel
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.8f))))
                .navigationBarsPadding().padding(top = Space.md, bottom = Space.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TouchApp, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (group == HairStyles.colours.id) "Colours show live · hold to compare · swipe to change" else "Pick a style, then tap the camera button", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(Space.sm))

            // Colour, Men, Women, Kids, Beard
            LazyRow(contentPadding = PaddingValues(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(listOf(HairStyles.colours) + HairStyles.groups.filter { it.id != HairStyles.colours.id }) { g ->
                    GroupPill(
                        if (g.id == HairStyles.colours.id) "Colour" else g.title,
                        selected = group == g.id,
                        dot = (g.id == HairStyles.beard.id && beard != null) || (g.id != HairStyles.beard.id && g.id != HairStyles.colours.id && cut != null && g.options.contains(cut)),
                    ) { group = g.id }
                }
            }
            Spacer(Modifier.height(Space.sm))

            if (selectedId != null && group == HairStyles.colours.id) {
                Row(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = Space.xl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Intensity", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(Space.md))
                    Slider(
                        value = strength, onValueChange = { strength = it }, valueRange = 0.3f..1f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Coral, inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
                    )
                    Text("${(strength * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
                }
            }

            val listState = rememberLazyListState()
            LaunchedEffect(index) { listState.animateScrollToItem((index + 1 - 2).coerceAtLeast(0)) }
            if (group == HairStyles.colours.id) {
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = Space.screen),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    item { Swatch(null, "Original", index == -1) { pick(-1) } }
                    itemsIndexed(colours) { i, o ->
                        Swatch(FreeStylist.dye(o.id), o.name, index == i) { pick(i) }
                    }
                }
            } else {
                val g = HairStyles.groups.first { it.id == group }
                val isBeard = g.id == HairStyles.beard.id
                LazyRow(contentPadding = PaddingValues(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    item {
                        StyleCard("Keep mine", "No change", if (isBeard) beard == null else cut == null) {
                            if (isBeard) beard = null else cut = null
                        }
                    }
                    items(g.options) { o ->
                        val on = if (isBeard) beard == o else cut == o
                        StyleCard(o.name, o.note, on) {
                            if (isBeard) beard = if (on) null else o else cut = if (on) null else o
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.md))

            // Shutter row: last photo · shutter · spacer
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.xl),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(14.dp))) {
                    lastShot?.let { Image(it.asImageBitmap(), "Last photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Box(
                    Modifier.size(82.dp).scale(shutterScale).clip(CircleShape)
                        .background(Brush.sweepGradient(listOf(Coral, Pink, Violet, Coral)))
                        .padding(5.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f))
                        .padding(4.dp).clip(CircleShape).background(Color.White)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = { shutterDown = true; tryAwaitRelease(); shutterDown = false },
                                onTap = {
                                    val clean = snapshot(previewView, null, null) ?: return@detectTapGestures
                                    scope.launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(350)) }
                                    val colourPick = colours.getOrNull(index)
                                    val picks = listOfNotNull(cut, beard, colourPick)
                                    val label = picks.joinToString(" + ") { it.name }
                                    when {
                                        // A new cut or beard: only the AI can make that look real.
                                        cut != null || beard != null -> withConsent { vm.consented = true; vm.makeReal(clean, picks, label) }
                                        // Colour only: show the live colour photo now, with "Make it real".
                                        colourPick != null -> vm.showQuick(clean, snapshot(previewView, overlay, layers) ?: clean, label)
                                        else -> {
                                            val ok = saveShot(context, clean)
                                            if (ok) lastShot = clean
                                            scope.launch { snackbar.showSnackbar(if (ok) "Saved to your gallery (Pictures/QNow)" else "Couldn't save") }
                                        }
                                    }
                                },
                            )
                        },
                )
                Spacer(Modifier.size(52.dp))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.Center))

        // The photo you just took, and the AI look on it.
        shot?.let { s ->
            ShotView(
                s,
                onClose = vm::closeShot,
                onSave = {
                    val ok = saveShot(context, s.after ?: s.before)
                    if (ok) lastShot = s.after ?: s.before
                    scope.launch { snackbar.showSnackbar(if (ok) "Saved to your gallery (Pictures/QNow)" else "Couldn't save") }
                },
                onMakeReal = {
                    val picks = listOfNotNull(cut, beard, colours.getOrNull(index))
                    withConsent { vm.consented = true; vm.makeReal(s.before, picks, s.label) }
                },
                onFindBarber = onFindBarber,
            )
        }

        askConsent?.let { go ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askConsent = null },
                title = { Text("Make it look real") },
                text = {
                    Text(
                        "Real-looking cuts and colours are made by a free online AI (FLUX Kontext on Hugging Face). It takes about 30 seconds.\n\n" +
                            "To do this, your photo is sent to Hugging Face's servers. QNow doesn't keep it. " +
                            "There's a small free limit each day, so if it's busy, try again later.\n\n" +
                            "Only use photos of yourself, or of your child with their permission.",
                    )
                },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { askConsent = null; go() }) { Text("Agree & try it") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askConsent = null }) { Text("Cancel") } },
            )
        }
    }
}

/** Full-screen result: hold to see before, save, make it real, find a barber. */
@Composable
private fun ShotView(s: StyleShot, onClose: () -> Unit, onSave: () -> Unit, onMakeReal: () -> Unit, onFindBarber: () -> Unit) {
    var holding by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onPress = { holding = true; tryAwaitRelease(); holding = false }) },
    ) {
        val show = if (holding || s.after == null) s.before else s.after
        Image(show.asImageBitmap(), s.label, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())

        if (s.working) {
            val pulse = rememberInfiniteTransition(label = "work")
            val a by pulse.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Violet.copy(alpha = a * 0.6f), Color.Black.copy(alpha = 0.55f), Pink.copy(alpha = a * 0.5f)))))
            Column(Modifier.align(Alignment.Center).padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(Space.md))
                Text("Creating your ${s.label}…", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Free AI at work: about 30 seconds", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
            }
        }

        // top
        Box(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                .statusBarsPadding().padding(Space.md),
        ) {
            GlassButton(Modifier.align(Alignment.CenterStart), onClose)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.label, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (s.after != null && !s.working) {
                    Text(if (holding) "Before" else if (s.quick) "Quick preview · hold to see before" else "AI look · hold to see before", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // bottom
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                .navigationBarsPadding().padding(Space.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            s.error?.let { Text(it, color = Color(0xFFFFB4A8), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
            if (s.quick || s.error != null) {
                PrimaryButton(
                    if (s.error != null) "Try again" else "✨ Make it real with AI",
                    onClick = onMakeReal, modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    containerColor = Pink, contentColor = Color.White,
                )
            }
            if (!s.working) {
                Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    com.sabil.qnow.ui.components.SecondaryButton("Save", onClick = onSave, modifier = Modifier.weight(1f), enabled = s.after != null)
                    com.sabil.qnow.ui.components.SecondaryButton("Find a barber", onClick = onFindBarber, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GroupPill(label: String, selected: Boolean, dot: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) Brush.linearGradient(listOf(Coral, Pink)) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.14f))))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        if (dot) { Spacer(Modifier.width(6.dp)); Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White)) }
    }
}

@Composable
private fun StyleCard(name: String, note: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(128.dp).height(78.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) Brush.linearGradient(listOf(Coral, Pink, Violet)) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.06f))))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.9f else 0.2f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(note, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall, maxLines = 2)
    }
}

@Composable
private fun GlassButton(modifier: Modifier, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.35f), modifier = modifier.size(44.dp)) {
        IconButton(onClick = onClick) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
    }
}

/** Pulsing "● LIVE" tag. */
@Composable
private fun LiveBadge() {
    val pulse = rememberInfiniteTransition(label = "live")
    val a by pulse.animateFloat(1f, 0.25f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(Color(0xFFFF3B30)))
        Spacer(Modifier.width(6.dp))
        Text("STYLE CAMERA", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    }
}

@Composable
private fun HintChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Swatch(colour: Int?, label: String, selected: Boolean, onClick: () -> Unit) {
    val size by animateFloatAsState(if (selected) 58f else 46f, label = "swatch")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(70.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                // Glowing gradient ring around the chosen colour.
                Box(Modifier.size((size + 6).dp).clip(CircleShape).background(Brush.sweepGradient(listOf(Coral, Pink, Violet, Coral))))
            }
            Box(
                Modifier.size(size.dp).clip(CircleShape)
                    .border(3.dp, if (selected) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.6f), CircleShape)
                    .background(
                        colour?.let { Brush.linearGradient(listOf(Color(it).copy(alpha = 1f), Color(it).copy(red = Color(it).red * 0.6f, green = Color(it).green * 0.6f, blue = Color(it).blue * 0.6f))) }
                            ?: Brush.linearGradient(listOf(Color.DarkGray, Color.Black)),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (colour == null) Icon(Icons.Rounded.DoNotDisturbOn, null, tint = Color.White)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label, color = Color.White, maxLines = 2, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** Draws the dye layers over the camera picture: "screen" lifts/glows, then "colour" tints the real strands. */
@Composable
private fun DyeCanvas(ly: FreeStylist.DyeLayers) {
    val tint = remember(ly) { ly.tint.asImageBitmap() }
    val lift = remember(ly) { ly.lift?.asImageBitmap() }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val scale = max(size.width / tint.width, size.height / tint.height)
        val w = (tint.width * scale).toInt()
        val h = (tint.height * scale).toInt()
        val offset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt())
        val dst = androidx.compose.ui.unit.IntSize(w, h)
        lift?.let { drawImage(it, dstOffset = offset, dstSize = dst, blendMode = androidx.compose.ui.graphics.BlendMode.Screen) }
        drawImage(tint, dstOffset = offset, dstSize = dst, blendMode = androidx.compose.ui.graphics.BlendMode.Color)
    }
}

/** What's on screen: the sharp camera picture with the hair colour drawn on top, the same way. */
private fun snapshot(view: PreviewView, overlay: Bitmap?, layers: FreeStylist.DyeLayers?): Bitmap? {
    val base = view.bitmap ?: return null
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(out)
    fun draw(b: Bitmap, mode: android.graphics.BlendMode?) {
        // Same centre-crop as on screen.
        val scale = max(out.width / b.width.toFloat(), out.height / b.height.toFloat())
        val w = b.width * scale
        val h = b.height * scale
        val left = (out.width - w) / 2
        val top = (out.height - h) / 2
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        if (mode != null && android.os.Build.VERSION.SDK_INT >= 29) paint.blendMode = mode
        canvas.drawBitmap(b, null, RectF(left, top, left + w, top + h), paint)
    }
    if (layers != null && android.os.Build.VERSION.SDK_INT >= 29) {
        layers.lift?.let { draw(it, android.graphics.BlendMode.SCREEN) }
        draw(layers.tint, android.graphics.BlendMode.COLOR)
    } else if (overlay != null) {
        draw(overlay, null)
    }
    return out
}

private fun saveShot(context: Context, bitmap: Bitmap): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "QNow-mirror-${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (android.os.Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QNow")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    true
}.getOrDefault(false)
