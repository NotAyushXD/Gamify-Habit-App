package com.ayushpant.habitquest.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Translucent fill and a light upper rim. The paper and its ink stay sharp underneath. */
@Composable
internal fun Modifier.glass(selected: Boolean = false, radius: Int = 22): Modifier {
    val colors = MaterialTheme.colorScheme
    val light = colors.surface.luminance() > .5f
    val shape = RoundedCornerShape(radius.dp)
    val top = if (selected) colors.primaryContainer.copy(alpha = .9f)
        else Color.White.copy(alpha = if (light) .85f else .13f)
    val base = if (selected) colors.primary.copy(alpha = if (light) .18f else .11f)
        else colors.surfaceVariant.copy(alpha = .58f)
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = if (light) .98f else .44f),
        colors.outline.copy(alpha = .22f), Color.White.copy(alpha = if (light) .70f else .20f)))
    val fill = Brush.linearGradient(listOf(top, colors.surface.copy(alpha = if (selected) .32f else .48f), base))
    return this.shadow(2.dp, shape, ambientColor = colors.primary.copy(alpha = .24f),
        spotColor = Color.Black.copy(alpha = .20f)).clip(shape)
        .background(fill).border(1.dp, rim, shape)
}

@Composable
internal fun GlassAction(onClick: () -> Unit, modifier: Modifier = Modifier,
                         content: @Composable RowScope.() -> Unit) {
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Row(Modifier.glass().padding(horizontal = 13.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
