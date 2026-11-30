package app.vent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

@Composable
internal actual fun rememberSessionImagePicker(onRead: (String?) -> Unit): (() -> Unit)? {
    val callback by rememberUpdatedState(onRead)
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    val open = IosImagePickerBridge.open ?: return null
    return { open { if (active) callback(it) } }
}

@Composable
internal actual fun SessionHeaderImage(
    image: String?,
    modifier: Modifier,
) = DefaultSessionHeader(modifier)
