package com.example.ui.personal

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

// A continuous radial shape can interpolate between a round badge and a soft scallop.
internal fun scallop(amount: Float) = GenericShape { size, _ ->
    val radius = minOf(size.width, size.height) / 2f
    repeat(120) { step ->
        val angle = step * Math.PI * 2 / 120
        val r = radius * (0.94f - amount * (0.07f + 0.06f * cos(angle * 8).toFloat()))
        val x = size.width / 2 + r * cos(angle).toFloat()
        val y = size.height / 2 + r * sin(angle).toFloat()
        if (step == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpressiveChoices(
    options: List<String>, selected: String, onSelect: (String) -> Unit, previewThemes: Boolean = false,
    motion: Boolean = true,
) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val active = option == selected
            val fraction by animateFloatAsState(if (active) 1f else 0f, if (motion) spring() else snap(), label = "Option shape")
            val shape = RoundedCornerShape((12 + 12 * fraction).dp, (20 + 4 * fraction).dp, (12 + 12 * fraction).dp, 20.dp)
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = Modifier.clip(shape).selectable(active, role = Role.RadioButton, onClick = { onSelect(option) }),
                shape = shape, color = if (active) colors.primaryContainer else colors.surfaceContainerHigh,
                contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
                border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
            ) {
                Row(Modifier.heightIn(min = 46.dp).padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(16.dp).alpha(if (active) 1f else 0f))
                    if (previewThemes) {
                        val swatch = when (option) {
                            "AMOLED" -> Color.Black
                            "Dark" -> Color(0xFF292337)
                            "Light" -> Color(0xFFE9DFF8)
                            else -> colors.tertiary
                        }
                        Box(Modifier.size(12.dp).background(swatch, RoundedCornerShape(5.dp)))
                    }
                    Text(option, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun AppearanceChoices(current: String, select: (String) -> Unit, motion: Boolean = true) =
    ExpressiveChoices(listOf("System", "Light", "Dark", "AMOLED"), current, select, previewThemes = true, motion = motion)

@Composable
internal fun ActionTile(
    title: String, icon: ImageVector, modifier: Modifier = Modifier, supporting: String? = null,
    motion: Boolean = true, featured: Boolean = false, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val response by animateFloatAsState(if (pressed) 1f else 0f, if (motion) spring() else snap(), label = "Action response")
    val shape = RoundedCornerShape((27 - 10 * response).dp, 22.dp, (17 + 10 * response).dp, 28.dp)
    val colors = MaterialTheme.colorScheme
    val surface = colors.surfaceContainerHigh
    val accent = if (featured) Brush.horizontalGradient(listOf(colors.primaryContainer, colors.surfaceContainer, colors.secondaryContainer), endX = 1400f - 600f * response)
        else Brush.horizontalGradient(listOf(surface, surface))
    Row(
        modifier.clip(shape).background(accent).clickable(
            interactionSource = source, indication = ripple(), role = Role.Button, onClick = onClick,
        ).heightIn(min = 65.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(shape = scallop(0.55f + response * 0.45f), color = colors.surface,
            contentColor = colors.primary) {
            Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (featured) Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectedNotice(onStay: () -> Unit, onContinue: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onStay) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconTile(Icons.Rounded.Groups, MaterialTheme.colorScheme.secondaryContainer, 58)
            Text("Work-managed workspace", style = MaterialTheme.typography.headlineSmall)
            Text("You need an account and authorization from your team. Official roster changes require approval, and team information may be visible to authorized team leaders.")
            Text("Your Self-managed records stay separate and are never uploaded automatically. You can return at any time.")
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Continue to connected workspace") }
            TextButton(onClick = onStay, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Stay in self-managed mode") }
        }
    }
}
