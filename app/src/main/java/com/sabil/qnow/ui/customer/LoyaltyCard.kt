package com.sabil.qnow.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space

/**
 * Opens the customer's UPI app (GPay, PhonePe, Paytm…) with the shop's UPI id and the amount
 * filled in. The money goes straight to the shop; QNow never handles it.
 */
fun payByUpi(context: android.content.Context, upiId: String, shopName: String, amount: Double?, tokenNumber: Int) {
    val uri = android.net.Uri.Builder().scheme("upi").authority("pay")
        .appendQueryParameter("pa", upiId)
        .appendQueryParameter("pn", shopName.take(40))
        .appendQueryParameter("tn", "QNow token #$tokenNumber")
        .appendQueryParameter("cu", "INR")
        .apply { if (amount != null) appendQueryParameter("am", "%.2f".format(java.util.Locale.US, amount)) }
        .build()
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Pay with")) }
        .onFailure { android.widget.Toast.makeText(context, "No UPI app found on this phone", android.widget.Toast.LENGTH_LONG).show() }
}

/**
 * Stamp card: one stamp per finished visit. After [every] stamps the next visit earns the
 * shop's reward; the customer shows this card at the counter.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoyaltyCard(visits: Int, every: Int, reward: String, modifier: Modifier = Modifier) {
    if (every <= 0) return
    val stamps = visits % every
    val rewardReady = visits > 0 && stamps == 0
    val accent = QNowTheme.extended.open
    QCard(modifier.fillMaxWidth(), color = if (rewardReady) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CardGiftcard, null, tint = accent)
                Spacer(Modifier.width(Space.sm))
                Text("Loyalty card", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(if (rewardReady) "$every / $every" else "$stamps / $every", style = MaterialTheme.typography.titleMedium, color = accent)
            }
            Spacer(Modifier.height(Space.md))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                repeat(every) { i ->
                    val filled = rewardReady || i < stamps
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .background(if (filled) accent else Color.Transparent)
                            .border(2.dp, accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (filled) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White) }
                }
            }
            Spacer(Modifier.height(Space.md))
            Text(
                if (rewardReady) "🎉 Your reward is ready: $reward. Show this card at the counter on this visit."
                else "Every $every visits: $reward. ${every - stamps} more to go.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
