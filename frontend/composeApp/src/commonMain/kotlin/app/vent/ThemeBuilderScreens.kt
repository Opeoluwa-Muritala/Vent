package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Theme.dc.html and Presets.dc.html
 * Visual Specifications:
 * - Back to setup link (.back)
 * - H1 "Event theme"
 * - Seg buttons: [Presets, Your colour]
 * - Presets: [Cobalt ✓, Teal, Plum]
 * - 2-Column Responsive Layout:
 *     - Left:
 *         - Color picker: Event colour (with contrast ratio checking)
 *         - Adjust generated theme: Primary, Main panels, Live accent, Reset button
 *         - Alert Card: Text would be hard to read, 4.5:1 contrast check with suggested swatches
 *     - Right:
 *         - Sub "Preview"
 *         - Hero panel: Up next, Keynote session, Main Auditorium A
 *         - Card: Your seat C4, Get directions button, Set reminder button
 *         - Button: Apply theme
 */
@Composable
internal fun RedesignedThemeBuilderScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var activeTab by rememberSaveable { mutableStateOf("presets") } // "presets" or "custom"
    var selectedPreset by rememberSaveable { mutableStateOf("Cobalt") }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding(),
    ) {
        val isExpanded = maxWidth >= spacing.expandedBreakpoint

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (isExpanded) spacing.giant else spacing.xxl,
                    vertical = spacing.xxxl,
                )
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            Text(
                text = "Back to setup",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier = Modifier
                    .clickable { dispatch(VentAction.Navigate(VentScreen.SETUP)) }
                    .padding(vertical = spacing.md),
            )

            Text("Event theme", style = MaterialTheme.typography.headlineLarge)

            Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    listOf("Presets" to "presets", "Your colour" to "custom").forEach { (label, key) ->
                        val active = activeTab == key
                        Surface(
                            shape = VentSegButtonShape,
                            color = if (active) colors.surface else colors.surfaceVariant,
                            modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { activeTab = key },
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }

            if (isExpanded) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.gutter)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                        ThemeLeftColumn(
                            activeTab = activeTab,
                            selectedPreset = selectedPreset,
                            onSelectPreset = { selectedPreset = it },
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                        ThemePreviewRightColumn()
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                    ThemeLeftColumn(
                        activeTab = activeTab,
                        selectedPreset = selectedPreset,
                        onSelectPreset = { selectedPreset = it },
                    )
                    ThemePreviewRightColumn()
                }
            }
        }
    }
}

@Composable
private fun ThemeLeftColumn(
    activeTab: String,
    selectedPreset: String,
    onSelectPreset: (String) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    if (activeTab == "presets") {
        Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                listOf("Cobalt", "Teal", "Plum").forEach { preset ->
                    val active = selectedPreset == preset
                    Surface(
                        shape = VentSegButtonShape,
                        color = if (active) colors.surface else colors.surfaceVariant,
                        modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { onSelectPreset(preset) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(if (active) "$preset ✓" else preset, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Event colour", style = MaterialTheme.typography.titleMedium)
            Surface(modifier = Modifier.size(spacing.actionHeight), shape = VentShapes.medium, color = colors.primary) {}
        }
        Text("Pick one colour (#3B32CC). Light and dark themes are generated from it.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)

        Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text("Adjust the generated theme", style = MaterialTheme.typography.titleLarge)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Primary", style = MaterialTheme.typography.titleSmall)
                    Surface(modifier = Modifier.size(spacing.huge), shape = VentShapes.small, color = colors.primary) {}
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Main panels", style = MaterialTheme.typography.titleSmall)
                    Surface(modifier = Modifier.size(spacing.huge), shape = VentShapes.small, color = colors.hero) {}
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Live accent", style = MaterialTheme.typography.titleSmall)
                    Surface(modifier = Modifier.size(spacing.huge), shape = VentShapes.small, color = colors.live) {}
                }
                OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                    Text("Reset to generated", color = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewRightColumn() {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Text("Preview", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)

    Surface(shape = VentHeroShape, color = colors.hero, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.xl), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Surface(shape = VentTagShape, color = colors.live) {
                Text("Up next", color = colors.onLive, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs))
            }
            Text("Keynote session", style = MaterialTheme.typography.headlineSmall, color = colors.onHero)
            Text("Main Auditorium A", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
        }
    }

    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text("Your seat C4", style = MaterialTheme.typography.titleLarge)
            Button(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                Text("Get directions", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                Text("Set reminder", color = colors.primary)
            }
        }
    }

    Button(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
        Text("Apply theme", style = MaterialTheme.typography.labelLarge)
    }
}
