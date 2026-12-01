package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of AttendeeStates.dc.html, OrgStates.dc.html, and Pickers.dc.html
 * Visual Specifications:
 * - Loading: .sk skeleton blocks (height 64px, 16px radius, var(--soft))
 * - Error & Offline Pages: Centered narrow column, H1, sub, primary button
 * - Dialogs: Bottom-sheet on mobile (24px top radius), Centered modal on desktop (520px width, 24px all-around radius)
 */
@Composable
internal fun RedesignedLoadingSkeleton(
    title: String = "Loading your event",
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.gap),
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Surface(modifier = Modifier.fillMaxWidth(0.55f).height(spacing.touch), shape = VentShapes.large, color = colors.surfaceVariant) {}
        Surface(modifier = Modifier.fillMaxWidth().height(spacing.sidebarWidth - spacing.avatarLarge), shape = VentShapes.large, color = colors.surfaceVariant) {}
        repeat(3) {
            Surface(modifier = Modifier.fillMaxWidth().height(spacing.sidebarWidth / 3.4f), shape = VentShapes.large, color = colors.surfaceVariant) {}
        }
    }
}

@Composable
internal fun RedesignedStatePage(
    title: String,
    body: String,
    primaryActionText: String,
    onPrimaryAction: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = spacing.narrowMaxWidth)
                .fillMaxWidth()
                .padding(spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Button(
                onClick = onPrimaryAction,
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
            ) {
                Text(primaryActionText, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
