package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Height of every single-line input, dropdown and menu row in the app. */
internal val controlHeight = 32.dp

private const val DISABLED_ALPHA = .38f

/** [label] above [content]; with [inline] it sits to the left instead. */
@Composable
private fun Labeled(label: String, modifier: Modifier, inline: Boolean, content: @Composable (Modifier) -> Unit) {
    val text = @Composable { Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (inline) Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { text(); content(Modifier.weight(1f)) }
    else Column(modifier, Arrangement.spacedBy(4.dp)) { if (label.isNotEmpty()) text(); content(Modifier.fillMaxWidth()) }
}

/** Compact text input. Multi-line ones start at [minLines] and grow with their text. */
@Composable
internal fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
    mono: Boolean = false,
    inline: Boolean = false,
    secret: Boolean = false,
    description: String = label,
    placeholder: String = "",
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onValueChange: (String) -> Unit,
) = Labeled(label, modifier, inline) { m ->
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = m.alpha(if (enabled) 1f else DISABLED_ALPHA).semantics { contentDescription = description },
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = colors.onSurface,
            fontFamily = if (mono) FontFamily.Monospace else null,
        ),
        cursorBrush = SolidColor(colors.primary),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        interactionSource = interaction,
    ) { input ->
        Row(
            Modifier
                .border(1.dp, if (focused) colors.primary else colors.outline, MaterialTheme.shapes.extraSmall)
                .heightIn(min = controlHeight)
                .padding(horizontal = 10.dp, vertical = if (singleLine) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                input()
            }
            trailing?.invoke()
        }
    }
}

/** Compact select: [value] in a bordered box that opens a menu of [items]. */
@Composable
internal fun DropdownField(
    label: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    items: @Composable (dismiss: () -> Unit) -> Unit,
) = Labeled(label, modifier, inline = false) { m ->
    var expanded by remember { mutableStateOf(false) }
    BoxWithConstraints(m) {
        val fieldWidth = maxWidth
        Row(
            Modifier.fillMaxWidth()
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .height(controlHeight)
                .clip(MaterialTheme.shapes.extraSmall)
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
                .clickable(enabled, role = Role.DropdownList) { expanded = true }
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        // At least as wide as the field it opens from.
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.widthIn(min = fieldWidth)) { items { expanded = false } }
    }
}

@Composable
internal fun MenuItem(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    // Not DropdownMenuItem: it forces 48dp min height; this stays compact but grows for wrapped text.
    Text(
        text,
        Modifier.fillMaxWidth().heightIn(min = controlHeight).clickable(enabled, onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 12.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
        style = MaterialTheme.typography.labelLarge,
    )

/** Small filled button for a block's "add" action. */
@Composable
internal fun CompactButton(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick = onClick,
    modifier = Modifier.height(24.dp),
    enabled = enabled,
    shape = MaterialTheme.shapes.extraSmall,
    contentPadding = PaddingValues(horizontal = 8.dp),
) {
    Icon(icon, contentDescription = null, Modifier.size(14.dp))
    Spacer(Modifier.width(4.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** Borderless accent-coloured button for secondary actions. */
@Composable
internal fun TextAction(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

/** Title on the left, optional action on the right. */
@Composable
internal fun SectionHeader(title: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        action()
    }
}

/** Bordered group of controls under a tinted title bar. */
@Composable
internal fun SectionCard(title: String, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.small, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column {
            SectionHeader(
                title,
                Modifier.background(colors.surfaceContainer).heightIn(min = 36.dp).padding(horizontal = 12.dp),
                action,
            )
            HorizontalDivider()
            Column(Modifier.padding(12.dp), Arrangement.spacedBy(10.dp), content = content)
        }
    }
}
