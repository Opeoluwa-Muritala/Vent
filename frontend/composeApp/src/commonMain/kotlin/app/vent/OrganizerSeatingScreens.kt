package app.vent

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun RedesignedOrganizerSeatingScreen(uiState: VentUiState, dispatch: (VentAction) -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TextButton({ dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }) { Text("Back to today") }
        if (uiState.operationBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        uiState.operationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Box(Modifier.weight(1f)) { SeatSelectionScreen(uiState, dispatch) }
    }
}
