package app.vent

import androidx.compose.runtime.Composable

@Composable
internal fun RedesignedEventSetupScreen(uiState: VentUiState, dispatch: (VentAction) -> Unit, onSignOut: () -> Unit) {
    OrganizerOperations(VentScreen.SETUP, uiState, dispatch, onSignOut)
}
