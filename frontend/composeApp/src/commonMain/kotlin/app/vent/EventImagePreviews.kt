package app.vent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.vent.ui.theme.VentTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview @Composable
private fun ImageSettingsEmptyPreview() {
    VentTheme { EventImageSettings() }
}

@Preview @Composable
private fun ImageSettingsDarkPreview() {
    VentTheme(darkTheme = true) { EventImageSettings() }
}

@Composable
private fun ImageSettingsStatePreview(
    dark: Boolean,
    state: EventImageState,
) {
    VentTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalEventImages provides state) { EventImageSettings() }
    }
}

@Preview @Composable
private fun ImageSettingsLoadingPreview() = ImageSettingsStatePreview(false, EventImageState(loading = true))

@Preview @Composable
private fun ImageSettingsLoadingDarkPreview() = ImageSettingsStatePreview(true, EventImageState(loading = true))

@Preview @Composable
private fun ImageSettingsErrorPreview() =
    ImageSettingsStatePreview(false, EventImageState(failed = true, message = "Photo upload failed. Try again."))

@Preview @Composable
private fun ImageSettingsErrorDarkPreview() =
    ImageSettingsStatePreview(true, EventImageState(failed = true, message = "Photo upload failed. Try again."))

@Preview @Composable
private fun ImageSettingsSavedPreview() = ImageSettingsStatePreview(false, EventImageState(message = "Photo saved."))

@Preview @Composable
private fun ImageSettingsSavedDarkPreview() = ImageSettingsStatePreview(true, EventImageState(message = "Photo saved."))
