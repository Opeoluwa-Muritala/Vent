package app.vent

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.vent.api.CheckInResponse
import app.vent.ui.theme.VentTheme

@Composable
private fun CheckInPreview(dark: Boolean, busy: Boolean = false, error: Boolean = false, success: Boolean = false) {
    VentTheme(darkTheme = dark) {
        RedesignedDoorCheckInScreen(VentUiState(
            role = Role.STAFF,
            isLoading = false,
            sessionDetails = mapOf(SummitSession.KEYNOTE to SessionDetails("Opening session", "10:00 AM", "Main hall", "Speaker")),
            operationBusy = busy,
            operationError = if (error) "Pass could not be verified. Retry or find the attendee by name." else null,
            scanResult = if (success) CheckInResponse("checked_in", "A1", 10) else null,
        ), {})
    }
}

@Preview @Composable private fun CheckInReadyLight() = CheckInPreview(false)
@Preview @Composable private fun CheckInReadyDark() = CheckInPreview(true)
@Preview @Composable private fun CheckInBusyLight() = CheckInPreview(false, busy = true)
@Preview @Composable private fun CheckInBusyDark() = CheckInPreview(true, busy = true)
@Preview @Composable private fun CheckInErrorLight() = CheckInPreview(false, error = true)
@Preview @Composable private fun CheckInErrorDark() = CheckInPreview(true, error = true)
@Preview @Composable private fun CheckInSuccessLight() = CheckInPreview(false, success = true)
@Preview @Composable private fun CheckInSuccessDark() = CheckInPreview(true, success = true)
@Preview @Composable private fun CheckInEmptyLight() = VentTheme { RedesignedDoorCheckInScreen(VentUiState(role = Role.STAFF, isLoading = false), {}) }
@Preview @Composable private fun CheckInEmptyDark() = VentTheme(darkTheme = true) { RedesignedDoorCheckInScreen(VentUiState(role = Role.STAFF, isLoading = false), {}) }
