package app.vent

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.vent.api.EventDto
import app.vent.api.EventImagesDto
import app.vent.api.SpeakerImageDto
import app.vent.data.VentApi
import app.vent.ui.theme.spacing
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

private const val PHOTO_REFRESH_MILLIS = 300_000L
private const val PHOTO_DOWNLOAD_LIMIT = 1_000_000
private const val PHOTO_HEIGHT_UNITS = 4
private const val PHOTO_TIMEOUT_MILLIS = 15_000L

internal data class EventImageState(
    val event: EventDto? = null,
    val images: EventImagesDto = EventImagesDto(),
    val loading: Boolean = false,
    val uploading: String? = null,
    val message: String? = null,
    val failed: Boolean = false,
    val upload: (String, String) -> Unit = { _, _ -> },
    val retry: () -> Unit = {},
)

internal val LocalEventImages = staticCompositionLocalOf { EventImageState() }

@Composable
internal fun ProvideEventImages(
    api: VentApi,
    event: EventDto?,
    content: @Composable () -> Unit,
) {
    var state by remember(api, event?.id) { mutableStateOf(EventImageState(event = event)) }
    var attempt by remember(api, event?.id) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(api, event?.id, attempt) {
        if (event == null) return@LaunchedEffect
        while (true) {
            state = state.copy(loading = true)
            try {
                state = state.copy(images = api.eventImages(event.id), loading = false, failed = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state = state.copy(loading = false, failed = true, message = "Could not load event photos. Try again.")
            }
            // Renew URLs before their one-hour expiry without persisting signed URLs.
            delay(PHOTO_REFRESH_MILLIS)
        }
    }
    val upload: (String, String) -> Unit = { subject, encoded ->
        if (event != null && state.uploading == null) {
            scope.launch {
                state = state.copy(uploading = subject, message = null, failed = false)
                try {
                    val photo = api.uploadEventImage(event.id, subject, encoded)
                    val updated =
                        if (subject == "cover") {
                            state.images.copy(cover = photo)
                        } else {
                            val title =
                                event.sessions
                                    .firstOrNull { it.id == subject }
                                    ?.title
                                    .orEmpty()
                            state.images.copy(
                                speakers =
                                    state.images.speakers.filterNot { it.sessionId == subject } +
                                        SpeakerImageDto(subject, title, photo),
                            )
                        }
                    state = state.copy(images = updated, uploading = null, message = "Photo saved.", failed = false)
                    attempt++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    state =
                        state.copy(
                            uploading = null,
                            message = "Photo upload failed. Check your connection and try again.",
                            failed = true,
                        )
                }
            }
        }
    }
    CompositionLocalProvider(
        LocalEventImages provides state.copy(upload = upload, retry = { attempt++ }),
        content = content,
    )
}

@Composable
internal fun RemoteEventImage(
    url: String?,
    label: String,
    modifier: Modifier,
) {
    val client =
        remember {
            HttpClient {
                followRedirects = false
                install(HttpTimeout) { requestTimeoutMillis = PHOTO_TIMEOUT_MILLIS }
            }
        }
    DisposableEffect(client) { onDispose { client.close() } }
    var failed by remember(url) { mutableStateOf(false) }
    val bitmap by produceState<ImageBitmap?>(null, url) {
        value = null
        if (url == null) return@produceState
        try {
            val parsed = Url(url)
            require(parsed.protocol.name == "https" && parsed.host.endsWith(".neon.tech"))
            val response = client.get(url)
            require(response.status.isSuccess())
            val bytes = response.bodyAsChannel().readRemaining(PHOTO_DOWNLOAD_LIMIT.toLong() + 1).readByteArray()
            require(bytes.size <= PHOTO_DOWNLOAD_LIMIT)
            value = withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val photo = bitmap
        when {
            photo != null -> Image(photo, label, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            url == null -> DefaultSessionHeader(Modifier.matchParentSize())
            failed ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                    Text("Photo unavailable", color = MaterialTheme.colorScheme.error)
                }
            else -> CircularProgressIndicator(Modifier.size(MaterialTheme.spacing.xxl))
        }
    }
}

@Composable
internal fun EventImageSettings() {
    val state = LocalEventImages.current
    val space = MaterialTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(space.md)) {
        Text("Event and speaker photos", style = MaterialTheme.typography.titleLarge)
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.event == null) {
            Text("Connect to an event to upload its photos.")
        } else {
            ImageUploadControl("Event cover", "cover", state.images.cover?.url)
            state.event.sessions.forEach { session ->
                ImageUploadControl(
                    "Speaker photo: ${session.title}",
                    session.id,
                    state.images.speakers
                        .firstOrNull { it.sessionId == session.id }
                        ?.image
                        ?.url,
                )
            }
            if (state.event.sessions.isEmpty()) Text("Add a session to upload a speaker photo.")
        }
        state.message?.let {
            if (state.failed) Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(it, color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
        if (state.failed) TextButton(state.retry, enabled = state.uploading == null) { Text("Retry loading photos") }
    }
}

@Composable
private fun ImageUploadControl(
    label: String,
    subject: String,
    url: String?,
) {
    val state = LocalEventImages.current
    val space = MaterialTheme.spacing
    var readError by remember { mutableStateOf(false) }
    val choose =
        rememberSessionImagePicker { encoded ->
            readError = encoded == null
            if (encoded != null) state.upload(subject, encoded)
        }
    Text(label, style = MaterialTheme.typography.titleMedium)
    RemoteEventImage(url, label, Modifier.fillMaxWidth().height(space.huge * PHOTO_HEIGHT_UNITS))
    if (choose != null) {
        OutlinedButton(choose, Modifier.fillMaxWidth().heightIn(min = space.touch), enabled = state.uploading == null) {
            Text(if (state.uploading == subject) "Uploading photo…" else "Choose photo")
        }
    } else {
        Text("Photo selection is unavailable on this device.")
    }
    if (readError) {
        Text("Could not read this photo. Choose a smaller JPEG or PNG.", color = MaterialTheme.colorScheme.error)
    }
}
