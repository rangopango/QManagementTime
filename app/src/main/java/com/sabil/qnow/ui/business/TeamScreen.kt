package com.sabil.qnow.ui.business

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space

/**
 * One "Team" tab instead of two: the barbers (who customers can pick) and their work (the gallery),
 * side by side under one header. Fewer buttons at the bottom, and the photos sit next to the people.
 */
@Composable
fun TeamScreen() {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth().background(QNowTheme.extended.heroGradient)) {
            Column(Modifier.statusBarsPadding()) {
                Column(Modifier.padding(start = Space.screen, end = Space.screen, top = Space.lg, bottom = Space.sm)) {
                    Text("Team", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text("Your barbers and the looks they've done", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                }
                PrimaryTabRow(selectedTabIndex = page, containerColor = Color.Transparent, contentColor = Color.White) {
                    Tab(page == 0, onClick = { page = 0 }, text = { Text("✂️ Barbers", style = MaterialTheme.typography.titleSmall) })
                    Tab(page == 1, onClick = { page = 1 }, text = { Text("📷 Their work", style = MaterialTheme.typography.titleSmall) })
                }
            }
        }
        Box(Modifier.weight(1f)) {
            if (page == 0) StaffScreen(header = false) else GalleryScreen(header = false)
        }
    }
}
