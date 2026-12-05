package app.vent

import androidx.compose.runtime.Composable

@Composable
internal fun RedesignedThemeBuilderScreen(uiState: VentUiState, dispatch: (VentAction) -> Unit) {
    OrganizerOperations(VentScreen.SETUP, uiState, dispatch)
}
