package app.flyrecorder.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.flyrecorder.ui.theme.FlyMotion
import app.flyrecorder.ui.theme.GlassRole
import dev.chrisbanes.haze.HazeState

data class NavItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

/**
 * Floating bottom navigation (60dp pill, radius 30, zero shadow).
 * Only the selected item expands to icon + label; the others rest as 44dp circles.
 * The morph is click-driven and uses the expressive spatial spring.
 */
@Composable
fun FloatingNavBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Blur source behind the bar; used when Surfaces is Frosted. */
    haze: HazeState? = null,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    // On glass the resting items lose their circles and the icons go to onSurface for contrast (§9).
    val glass = isFrosted() && haze != null
    Row(
        modifier = modifier
            .height(60.dp)
            .chrome(GlassRole.Bar, RoundedCornerShape(30.dp), colors.surfaceContainer, haze)
            .padding(8.dp)
            .animateContentSize(FlyMotion.defaultSpatial()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                when {
                    selected -> colors.primary
                    glass -> colors.surfaceContainerHigh.copy(alpha = 0f)
                    else -> colors.surfaceContainerHigh
                },
                FlyMotion.fastEffects(),
                label = "navBg",
            )
            val fg by animateColorAsState(
                when {
                    selected -> colors.onPrimary
                    glass -> colors.onSurface
                    else -> colors.onSurfaceVariant
                },
                FlyMotion.fastEffects(),
                label = "navFg",
            )
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(bg)
                    .selectable(selected = selected, role = Role.Tab) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(index)
                        }
                    }
                    .animateContentSize(FlyMotion.defaultSpatial()),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (selected) 14.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.icon,
                        contentDescription = if (selected) null else item.label,
                        tint = fg,
                        modifier = Modifier.size(22.dp),
                    )
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(FlyMotion.fastEffects()) + expandHorizontally(FlyMotion.defaultSpatial()),
                        exit = fadeOut(FlyMotion.fastEffects()) + shrinkHorizontally(FlyMotion.defaultSpatial()),
                    ) {
                        Row {
                            Spacer(Modifier.width(6.dp))
                            Text(item.label, style = MaterialTheme.typography.labelLarge, color = fg)
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                }
            }
        }
    }
}
