package app.flyrecorder.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flyrecorder.ui.theme.FlyMotion

private val FieldShape = RoundedCornerShape(16.dp)

/** Shows typed digits "1835" as "18:35". */
/**
 * Shows typed time digits as a clock: "630" → "6:30", "0630" → "06:30". The colon always sits
 * before the last two digits, so the minutes read correctly whether or not a leading zero is typed.
 */
object TimeDigitsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length < 3) return TransformedText(text, OffsetMapping.Identity)
        val colonAt = raw.length - 2
        return TransformedText(
            AnnotatedString(raw.substring(0, colonAt) + ":" + raw.substring(colonAt)),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = if (offset <= colonAt) offset else offset + 1
                override fun transformedToOriginal(offset: Int) = if (offset <= colonAt) offset else (offset - 1).coerceAtMost(raw.length)
            },
        )
    }
}

private object AllCapsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString) =
        TransformedText(AnnotatedString(text.text.uppercase()), OffsetMapping.Identity)
}

/** Shared look for text fields and picker tiles (Figma TextField): tonal fill, 2dp primary ring when active. */
@Composable
private fun FieldFrame(
    active: Boolean,
    isError: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val ring by animateColorAsState(
        when {
            isError -> c.error
            active -> c.primary
            else -> Color.Transparent
        },
        FlyMotion.fastEffects(),
        label = "fieldRing",
    )
    Box(
        modifier
            .heightIn(min = 64.dp)
            .clip(FieldShape)
            .background(c.surfaceContainerHigh)
            .border(BorderStroke(2.dp, ring), FieldShape),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

@Composable
fun FlyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    placeholder: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    clearable: Boolean = true,
    /** Display in capitals without rewriting what was typed (rewriting the value can drop fast keystrokes). */
    allCaps: Boolean = false,
    visualTransformation: VisualTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val c = MaterialTheme.colorScheme
    val focused by interactionSource.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        visualTransformation = visualTransformation ?: if (allCaps) AllCapsTransformation else VisualTransformation.None,
        decorationBox = { inner ->
            FieldFrame(active = focused, isError = isError) {
                Row(
                    Modifier.padding(start = if (icon != null) 16.dp else 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(24.dp))
                        Box(Modifier.size(16.dp))
                    }
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = if (isError) c.error else if (focused) c.primary else c.onSurfaceVariant)
                        Box {
                            if (value.isEmpty() && placeholder != null) {
                                Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant.copy(alpha = 0.7f))
                            }
                            inner()
                        }
                    }
                    if (clearable && value.isNotEmpty() && focused) {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
    )
}

/** Tappable tile that opens a picker (date, time) and shows the current value. */
@Composable
fun FieldTile(
    label: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isError: Boolean = false,
    placeholder: String = "—",
) {
    val c = MaterialTheme.colorScheme
    FieldFrame(active = false, isError = isError, modifier = modifier.clip(FieldShape).clickable(role = Role.Button, onClick = onClick)) {
        Row(
            Modifier.padding(start = if (icon != null) 16.dp else 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(24.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (isError) c.error else c.onSurfaceVariant, maxLines = 1)
                Text(
                    value ?: placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (value == null) c.onSurfaceVariant.copy(alpha = 0.7f) else c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Single-select chip used for filters and choices (Figma Chip: radius morphs 18 → 22 when active). */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: ImageVector? = null) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surfaceContainerHigh, FlyMotion.fastEffects(), label = "chipBg")
    val fg by animateColorAsState(if (selected) c.onPrimaryContainer else c.onSurfaceVariant, FlyMotion.fastEffects(), label = "chipFg")
    val radius by animateDpAsState(if (selected) 22.dp else 18.dp, FlyMotion.fastSpatial(), label = "chipRadius")
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = fg)
    }
}

/** Full-width primary pill button at the bottom of forms. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(if (enabled) c.primary else c.onSurface.copy(alpha = 0.12f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (enabled) c.onPrimary else c.onSurface.copy(alpha = 0.38f)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Box(Modifier.size(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = fg)
    }
}

/** Secondary full-width action (Figma Button Style=Tonal). */
@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(if (enabled) c.tertiaryContainer else c.onSurface.copy(alpha = 0.12f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (enabled) c.onTertiaryContainer else c.onSurface.copy(alpha = 0.38f)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Box(Modifier.size(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = fg)
    }
}
