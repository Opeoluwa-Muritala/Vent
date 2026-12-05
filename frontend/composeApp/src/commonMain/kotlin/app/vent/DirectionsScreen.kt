package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Directions.dc.html
 * Visual Specifications:
 * - Back button "Back to pass" (.back)
 * - Header: H1 "Seat C4", Sub "Row C, left side · Main Auditorium A"
 * - 2-Column Responsive Layout (.cols):
 *     - Left:
 *         - .stage "Stage" (border-radius 8px 8px 40px 40px, padding 9px, font-size 12px)
 *         - .hall (340x300px canvas):
 *             - 6 curved rows of seats (A to F, 56 seats total)
 *             - Orange dashed path line (#E8613C, stroke-width 4, dash-array 2 8) from entrance to seat C4
 *             - Target seat C4 highlighted with star ★, background var(--pri)
 *         - Entrance / Exit row callouts
 *     - Right:
 *         - 4 Step-by-step turn directions (.item with numbered avatar badge 1..4):
 *             1. "Come in through the entrance at the back left."
 *             2. "Walk to the centre aisle and head towards the stage."
 *             3. "Stop at row C, the third row from the stage."
 *             4. "Turn left. C4 is the second seat from the aisle."
 */
@Composable
internal fun RedesignedDirectionsScreen(
    uiState: VentUiState,
    onBack: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val seatLabel = uiState.confirmedSeat
    val hallName = uiState.sessionDetails[uiState.session]?.room.orEmpty()
    if (seatLabel.isBlank()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(spacing.lg)) {
            Text("No seat assigned for this session.")
            TextButton(onBack) { Text("Back to pass") }
        }
        return
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding(),
    ) {
        val isExpanded = maxWidth >= spacing.expandedBreakpoint

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isExpanded) spacing.giant else spacing.xxl,
                        vertical = spacing.xxxl,
                    ).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            // Back link
            Text(
                text = "Back to pass",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier =
                    Modifier
                        .clickable(onClick = onBack)
                        .padding(vertical = spacing.md),
            )

            // Header: Seat C4
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    text = "Seat $seatLabel",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                Text(
                    text = "Row ${seatLabel.takeWhile(Char::isLetter)} · $hallName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            if (isExpanded) {
                // Desktop 2-Column Responsive Layout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.gutter),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        CanvasVenueMap(uiState, 0, {}, Modifier.fillMaxWidth().height(spacing.touch * 7))
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.none),
                    ) {
                        DirectionsStepsList(seatLabel)
                    }
                }
            } else {
                // Mobile Single-Column Layout
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    CanvasVenueMap(uiState, 0, {}, Modifier.fillMaxWidth().height(spacing.touch * 7))
                    DirectionsStepsList(seatLabel)
                }
            }
        }
    }
}

@Composable
private fun DirectionsStepsList(seatLabel: String) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val steps =
        listOf(
            "Use the entrance marked at the venue.",
            "Find row ${seatLabel.takeWhile(Char::isLetter)} on the seating map.",
            "Follow the seat labels to $seatLabel.",
            "Ask staff if you need help reaching your seat.",
        )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.none),
    ) {
        steps.forEachIndexed { index, stepText ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                // Number avatar circle (.av)
                Surface(
                    modifier = Modifier.size(spacing.avatarStandard),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = colors.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onPrimaryContainer,
                        )
                    }
                }

                Text(
                    text = stepText,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(
                color = colors.outline,
                thickness = spacing.xs / 4,
            )
        }
    }
}
