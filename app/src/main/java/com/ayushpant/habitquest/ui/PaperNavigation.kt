package com.ayushpant.habitquest.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayushpant.habitquest.R

internal enum class PaperTab(val route: String, val label: String, val icon: Int) {
    TODAY("today", "Today", R.drawable.paper_sun),
    JOURNAL("journal", "Journal", R.drawable.paper_book),
    INSIGHTS("insights", "Insights", R.drawable.paper_insights),
    WORLD("world", "World", R.drawable.paper_map),
    COMPANION("companion", "Team", R.drawable.paper_sprout),
}

@Composable
internal fun PaperMasthead(actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(painterResource(R.drawable.paper_compass), null, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Habit Quest", Modifier.weight(1f), fontFamily = PaperSerif, fontSize = 21.sp, letterSpacing = (-.9).sp)
        actions()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun PaperNavigation(selected: String, navigate: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().background(colors.background).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 5.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().glass(radius = 29).padding(4.dp)) {
            val tabs = PaperTab.entries
            val width = maxWidth / tabs.size
            val index = tabs.indexOfFirst { it.route == selected }
            val x = animateDpAsState(width * index.coerceAtLeast(0), tween(180), label = "Selected tab")
            if (index >= 0) Box(Modifier.matchParentSize()) {
                Box(Modifier.offset(x = x.value).width(width).fillMaxHeight().glass(selected = true, radius = 24))
            }
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs.forEach { tab ->
                    val active = tab.route == selected
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .selectable(selected = active, role = Role.Tab, onClick = { navigate(tab.route) })
                        .heightIn(min = 46.dp).padding(vertical = 3.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(tab.icon), null, Modifier.size(19.dp), tint = if (active) colors.primary else colors.onSurfaceVariant)
                        Text(tab.label, style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) colors.primary else colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
