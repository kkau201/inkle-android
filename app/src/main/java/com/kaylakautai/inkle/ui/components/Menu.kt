package com.kaylakautai.inkle.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink

/**
 * The app's dropdown menu: the same card the rest of the app uses (card colour, thin outline,
 * rounded corners) instead of Material's default grey-tinted surface.
 */
@Composable
fun InkleDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        containerColor = CardBackground,
        // No tonal tint: the card colour is the colour.
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Cover),
        content = content
    )
}

/**
 * An item for [InkleDropdownMenu]: an optional icon and a label in the app's ink colour, faded
 * when it's not [enabled].
 */
@Composable
fun InkleMenuItem(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val color = if (enabled) Ink else Ink.copy(alpha = 0.38f)
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                color = color,
                style = MaterialTheme.typography.bodyLarge
            )
        },
        leadingIcon = icon?.let {
            {
                Icon(
                    imageVector = it,
                    // Decorative: the label says it.
                    contentDescription = null,
                    tint = color
                )
            }
        },
        enabled = enabled,
        onClick = onClick
    )
}
