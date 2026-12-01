package com.sabil.qnow.ui.business

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabil.qnow.domain.model.BusinessStatus
import com.sabil.qnow.ui.components.formatMinutes
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Brand

/**
 * Full-screen board for a TV, old phone or tablet on the shop wall: who is in the chair now,
 * who is next, and the shop's status. The screen stays on, and numbers are called out loud.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplayScreen(onClose: () -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onClose)

    val live = s.live
    val bg = Color(0xFF0E1726)
    Box(Modifier.fillMaxSize().background(bg).safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp)) {
            val big = (maxWidth.value / 5).coerceIn(64f, 220f).sp
            Column(Modifier.fillMaxSize()) {
                Text(live?.business?.name ?: "", color = Color.White.copy(alpha = 0.8f), fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(16.dp))
                if (live != null && live.business.status != BusinessStatus.OPEN) {
                    val onBreak = live.business.status == BusinessStatus.ON_BREAK
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (onBreak) "On a break\nBack soon" else "Closed",
                            color = if (onBreak) Color(0xFFFFB74D) else Color(0xFFEF5350),
                            fontSize = (big.value * 0.6f).sp, fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            lineHeight = (big.value * 0.7f).sp,
                        )
                    }
                } else {
                    Text("NOW SERVING", color = Color(0xFF81C784), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.weight(1.2f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (s.inChair.isEmpty()) {
                            Text("—", color = Color.White, fontSize = big)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally)) {
                                s.inChair.forEach { t ->
                                    Text("#${t.number}", color = Color.White, fontSize = big, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                    Text("NEXT", color = Color.White.copy(alpha = 0.7f), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        s.waiting.take(6).forEach { t ->
                            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Brand.Coral.copy(alpha = 0.25f)).padding(horizontal = 20.dp, vertical = 10.dp)) {
                                Text("${t.number}", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (s.waiting.isEmpty()) Text("Nobody waiting", color = Color.White.copy(alpha = 0.6f), fontSize = 28.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    live?.let {
                        Text(
                            "${s.waiting.size} waiting · new token wait about ${formatMinutes(it.summary.newcomerWaitMinutes)}",
                            color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp,
                        )
                    }
                    Spacer(Modifier.weight(0.2f))
                    Text("Get your token on the QNow app or scan the QR code at the door", color = Color.White.copy(alpha = 0.5f), fontSize = 18.sp)
                }
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, "Close TV screen", tint = Color.White.copy(alpha = 0.6f))
        }
    }
}
