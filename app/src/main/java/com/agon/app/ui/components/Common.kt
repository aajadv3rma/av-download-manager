package com.agon.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agon.app.data.Category
import kotlin.math.roundToInt

val ConnectionSteps = listOf(1, 2, 4, 8, 16, 32)

val Category.icon: ImageVector
    get() = when (this) {
        Category.VIDEO -> Icons.Rounded.Movie
        Category.AUDIO -> Icons.Rounded.MusicNote
        Category.IMAGE -> Icons.Rounded.Image
        Category.DOCUMENT -> Icons.Rounded.Description
        Category.APP -> Icons.Rounded.Android
        Category.ARCHIVE -> Icons.Rounded.FolderZip
        Category.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }

@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Surface(modifier.size(size), shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size / 2)) }
    }
}

/** Icon that scales between states, such as pause and resume. */
@Composable
fun MorphIcon(icon: ImageVector, description: String?, modifier: Modifier = Modifier) {
    AnimatedContent(
        icon,
        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.6f)) },
        label = "icon",
    ) { Icon(it, description, modifier) }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconTile(icon, Modifier.padding(bottom = 8.dp), size = 64.dp)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            body, Modifier.widthIn(max = 320.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        if (action != null) Box(Modifier.padding(top = 12.dp)) { action() }
    }
}

@Composable
fun ConnectionSlider(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val index = ConnectionSteps.indexOfLast { it <= value }.coerceAtLeast(0)
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Connections per file", style = MaterialTheme.typography.bodyLarge)
            Text("$value", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = index.toFloat(),
            onValueChange = { v -> ConnectionSteps[v.roundToInt().coerceIn(ConnectionSteps.indices)].let { if (it != value) onChange(it) } },
            valueRange = 0f..ConnectionSteps.lastIndex.toFloat(),
            steps = ConnectionSteps.size - 2,
            modifier = Modifier.semantics { contentDescription = "Connections per file" },
        )
    }
}

@Composable
fun DeleteDialog(count: Int, hasFiles: Boolean, onDismiss: () -> Unit, onConfirm: (Boolean) -> Unit) {
    var alsoFile by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Delete this download?" else "Delete $count downloads?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (hasFiles) "Finished files stay in your Downloads folder unless you delete them too." else "The parts downloaded so far will be deleted.")
                if (hasFiles) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(alsoFile, role = Role.Checkbox) { alsoFile = it }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(alsoFile, null)
                        Text("Also delete from device")
                    }
                }
            }
        },
        confirmButton = { TextButton({ onConfirm(alsoFile) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
