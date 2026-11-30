@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.vent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

private const val PHOTO_POLL_MILLIS = 200L

@kotlin.JsFun("(id) => window.eventsImagePicker.start(id)")
private external fun startPhotoPicker(id: String)

@kotlin.JsFun("(id) => window.eventsImagePicker.read(id)")
private external fun readPhotoPicker(id: String): String

@kotlin.JsFun("(id) => window.eventsImagePicker.stop(id)")
private external fun stopPhotoPicker(id: String)

@Composable
internal actual fun rememberSessionImagePicker(onRead: (String?) -> Unit): (() -> Unit)? {
    val id =
        remember {
            kotlin.random.Random
                .nextLong()
                .toString()
        }
    val callback by rememberUpdatedState(onRead)
    DisposableEffect(id) { onDispose { stopPhotoPicker(id) } }
    LaunchedEffect(id) {
        while (true) {
            val value = readPhotoPicker(id)
            if (value.isNotEmpty()) callback(value.takeUnless { it == "__error__" })
            delay(PHOTO_POLL_MILLIS)
        }
    }
    return { startPhotoPicker(id) }
}

@Composable
internal actual fun SessionHeaderImage(
    image: String?,
    modifier: Modifier,
) = DefaultSessionHeader(modifier)
