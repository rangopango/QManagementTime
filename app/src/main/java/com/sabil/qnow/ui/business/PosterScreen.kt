package com.sabil.qnow.ui.business

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space

/** Public web page where anyone can take a token without the app (also the "Book on QNow" link). */
fun shopLink(businessId: String) = "https://qnow-9e985.web.app/s/$businessId"

/**
 * A printable poster for the shop door: big QR code that opens the shop's QNow page, where
 * walk-ins get a token without installing anything.
 */
@Composable
fun PosterScreen(onClose: () -> Unit, vm: MyBusinessViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val biz = (state as? MyBusinessState.Registered)?.business ?: return
    val context = LocalContext.current
    val link = shopLink(biz.id)
    val poster = remember(biz.name, link) { drawPoster(biz.name, link) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("QR poster for your door", style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Space.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(
                "Print this and stick it on your door or mirror. Customers scan it with their phone camera and get a token. No app needed.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Image(
                poster.asImageBitmap(), "Poster with QR code",
                Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(poster.width / poster.height.toFloat()).clip(MaterialTheme.shapes.medium),
            )
            PrimaryButton("Save poster to photos", onClick = { savePoster(context, poster, biz.name) }, icon = Icons.Rounded.Download, modifier = Modifier.fillMaxWidth())
            PrimaryButton(
                "Share your booking link", icon = Icons.Rounded.Share, modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "Get your token at ${biz.name} without waiting in line: $link")
                    context.startActivity(Intent.createChooser(send, "Share link"))
                },
            )
            Text(
                "Tip: put this link in your Instagram bio and on your Google Maps listing, so people can book from there.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.lg))
        }
    }
}

/** A4-shaped poster (1240 × 1754 px, about 150 dpi). */
private fun drawPoster(shopName: String, link: String): Bitmap {
    val w = 1240; val h = 1754
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(android.graphics.Color.WHITE)
    val brand = android.graphics.Color.rgb(0x1F, 0x3A, 0x8A)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    // Top band
    p.color = brand
    c.drawRect(0f, 0f, w.toFloat(), 300f, p)
    p.color = android.graphics.Color.WHITE
    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    p.textSize = fitText(p, shopName, w - 120f, 96f)
    c.drawText(shopName, w / 2f, 170f, p)
    p.typeface = Typeface.DEFAULT
    p.textSize = 44f
    c.drawText("No more waiting in line", w / 2f, 250f, p)

    // Headline
    p.color = android.graphics.Color.rgb(0x11, 0x18, 0x27)
    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    p.textSize = 84f
    c.drawText("Scan to get your token", w / 2f, 440f, p)
    p.typeface = Typeface.DEFAULT
    p.textSize = 52f
    c.drawText("टोकन के लिए स्कैन करें  •  টোকেনের জন্য স্ক্যান করুন", w / 2f, 520f, p)

    // QR code
    val size = 860
    val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1))
    val left = (w - size) / 2; val top = 580
    val qr = IntArray(size * size) { i -> if (matrix.get(i % size, i / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    c.drawBitmap(Bitmap.createBitmap(qr, size, size, Bitmap.Config.ARGB_8888), left.toFloat(), top.toFloat(), null)

    // Steps
    p.color = android.graphics.Color.rgb(0x37, 0x41, 0x51)
    p.textSize = 46f
    c.drawText("1. Open your phone camera   2. Point at the code   3. Tap “Get token”", w / 2f, 1540f, p)
    p.textSize = 40f
    c.drawText("No app needed. We'll show your number and how long to wait.", w / 2f, 1610f, p)
    p.color = brand
    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    p.textSize = 40f
    c.drawText("Powered by QNow", w / 2f, 1700f, p)
    return bmp
}

private fun fitText(p: Paint, text: String, maxWidth: Float, start: Float): Float {
    var size = start
    p.textSize = size
    while (size > 36f && p.measureText(text) > maxWidth) { size -= 4f; p.textSize = size }
    return size
}

private fun savePoster(context: Context, bmp: Bitmap, shopName: String) {
    if (Build.VERSION.SDK_INT < 29) {
        Toast.makeText(context, "Take a screenshot of the poster to save it on this phone.", Toast.LENGTH_LONG).show()
        return
    }
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "QNow poster - ${shopName.take(40)}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QNow")
    }
    val ok = runCatching {
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no uri")
        context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.isSuccess
    Toast.makeText(context, if (ok) "Saved to Photos › QNow. Print it from there." else "Couldn't save the poster.", Toast.LENGTH_LONG).show()
}
