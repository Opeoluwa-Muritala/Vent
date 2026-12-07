package app.vent

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import app.vent.ui.theme.*
import io.github.alexzhirkevich.qrose.rememberQrCodePainter

/**
 * 1:1 Pixel-Accurate Implementation of Pass.dc.html
 * Visual Specifications:
 * - Narrow column (.col.narrow)
 * - H1 "Your pass"
 * - Tag "✓ Checked in" (if checked in)
 * - Card (padding: 22px; gap: 16px; border-radius: 26px):
 *     - Header: subtitle "TechCon Summit 2025 · Keynote", attendee name 22sp bold
 *     - QR code block (190x190px, border 2px dashed #7A858E, border-radius 16px, background #FFFFFF)
 *     - Subtitle "Staff scan this at the door"
 *     - Two-column bottom section divided by dashed border-top (2px dashed var(--line)):
 *         - Left: "Your seat", large seat label (42sp bold, color var(--pri))
 *         - Right: "Hall", title 15sp "Main Auditorium A"
 * - Button .btn.alt "Directions to my seat"
 */
@Composable
internal fun RedesignedPassScreen(
    uiState: VentUiState,
    attendeeName: String,
    eventTitle: String,
    onDirections: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val checkedIn = uiState.isCheckedIn
    val passState = LocalAttendeePass.current
    val retry = LocalPassRetry.current
    val seatLabel = uiState.confirmedSeat.ifBlank { "Not assigned" }
    val hallName = uiState.sessionDetails[uiState.session]?.room.orEmpty()

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = spacing.narrowMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.xxl, vertical = spacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            // H1 "Your pass"
            Text(
                text = "Your pass",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
            )
            // Checked in tag
            if (checkedIn) {
                Surface(
                    shape = VentTagShape,
                    color = colors.live,
                ) {
                    Text(
                        text = "✓ Checked in",
                        color = colors.onLive,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = spacing.sm + spacing.xs / 4, vertical = spacing.xs),
                    )
                }
            }

            // Main Pass Card (.card with 26dp radius)
            Surface(
                shape = VentPassCardShape,
                color = colors.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(spacing.xxl + spacing.xxs),
                    verticalArrangement = Arrangement.spacedBy(spacing.lg),
                ) {
                    // Header: Subtitle + Attendee Name
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                        Text(
                            text = "$eventTitle · Keynote",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = attendeeName.ifBlank { "Attendee" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.onSurface,
                        )
                    }

                    // QR Code block (.qr: 190x190dp, dashed border, 16dp radius, #FFFFFF)
                    Surface(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.82f)
                                .aspectRatio(1f)
                                .align(Alignment.CenterHorizontally),
                        shape = VentShapes.large,
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.outline),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (passState.loading) CircularProgressIndicator()
                            passState.error?.let { Text(it, color = colors.error) }
                            passState.pass?.token?.let { token -> Image(
                                painter = rememberQrCodePainter(data = token),
                                contentDescription = "Entry pass QR code",
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .padding(spacing.md),
                            ) }
                        }
                    }

                    // QR subtitle
                    Text(
                        text = "Staff scan this at the door",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Dashed divider line and bottom row
                    HorizontalDivider(
                        color = colors.outline,
                        thickness = spacing.xs / 4,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Your seat",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = seatLabel,
                                style = MaterialTheme.typography.seatDisplayNumber,
                                color = colors.primary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Hall",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = hallName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                            )
                        }
                    }
                }
            }

            // Button: Directions to my seat (.btn.alt)
            OutlinedButton(
                onClick = onDirections,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                enabled = uiState.confirmedSeat.isNotBlank(),
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
            ) {
                Text(
                    text = "Directions to my seat",
                    color = colors.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (passState.error != null) TextButton(retry) { Text("Retry pass") }
        }
    }
}

@Composable
internal fun SummitPassCard(
    eventTitle: String,
    attendeeName: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    token: String? = null,
) {
    val spacing = MaterialTheme.spacing
    Surface(
        modifier = modifier,
        shape = VentCardShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) spacing.md else spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(eventTitle, style = MaterialTheme.typography.titleMedium)
            Text(attendeeName, style = MaterialTheme.typography.titleLarge)
            if (!token.isNullOrBlank()) Image(
                painter = rememberQrCodePainter(data = token),
                contentDescription = "Entry pass QR code",
                modifier = Modifier.size(if (compact) spacing.sidebarWidth / 2 else spacing.sidebarWidth - spacing.huge),
            )
            else Text("Pass code is available after the pass is issued.")
        }
    }
}
