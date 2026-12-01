package app.vent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val seatLabel = uiState.confirmedSeat.ifBlank { "C4" }
    val hallName = uiState.sessionDetails[uiState.session]?.room ?: "Main Auditorium A"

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
                    text = "Row C, left side · $hallName",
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
                        DirectionsMapCard(seatLabel = seatLabel)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.none),
                    ) {
                        DirectionsStepsList()
                    }
                }
            } else {
                // Mobile Single-Column Layout
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    DirectionsMapCard(seatLabel = seatLabel)
                    DirectionsStepsList()
                }
            }
        }
    }
}

@Composable
private fun DirectionsMapCard(seatLabel: String) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.width(spacing.sidebarWidth + spacing.huge * 3 + spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        // Stage banner (.stage: 8px 8px 40px 40px radius)
        Surface(
            shape =
                androidx.compose.foundation.shape.RoundedCornerShape(
                    topStart = spacing.sm,
                    topEnd = spacing.sm,
                    bottomStart = spacing.giant,
                    bottomEnd = spacing.giant,
                ),
            color = colors.hero,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier.padding(vertical = spacing.sm + spacing.xxs / 2),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Stage",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onHero,
                )
            }
        }

        // Curved seating map with route
        DirectionsCanvas(seatLabel = seatLabel)

        // Entrance & Exit indicator row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Entrance (you start here)",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = "Exit",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DirectionsCanvas(seatLabel: String) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val primaryColor = colors.primary
    val lineOutlineColor = colors.outline
    val routeOrangeColor = colors.routeOrange
    val cardColor = colors.surface

    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(spacing.huge * 9 + spacing.md),
    ) {
        val width = size.width
        val height = size.height
        val scaleX = width / 340f
        val scaleY = height / 300f

        val rows = listOf("A", "B", "C", "D", "E", "F")
        var targetCenter = Offset(130f * scaleX, 136f * scaleY)

        rows.forEachIndexed { ri, row ->
            val n = if (ri < 2) 8 else 10
            val h = n / 2
            for (i in 0 until n) {
                val cx =
                    if (i < h) {
                        (170f - 12f - (h - i) * 29f + 14.5f) * scaleX
                    } else {
                        (170f + 12f + (i - h) * 29f + 14.5f) * scaleX
                    }
                val d = (cx / scaleX) - 170f
                val cy = (60f + ri * 38f - d * d * 0.0016f) * scaleY
                val id = "$row${i + 1}"
                val isMe = id == seatLabel || (seatLabel.isBlank() && id == "C4")

                if (isMe) {
                    targetCenter = Offset(cx, cy)
                }

                // Draw seat rect
                val seatSize = 22f * scaleX
                drawRoundRect(
                    color = if (isMe) primaryColor else lineOutlineColor,
                    topLeft = Offset(cx - seatSize / 2, cy - seatSize / 2),
                    size =
                        androidx.compose.ui.geometry
                            .Size(seatSize, seatSize),
                    cornerRadius =
                        androidx.compose.ui.geometry
                            .CornerRadius(6f * scaleX, 6f * scaleX),
                )
            }
        }

        // Draw orange dashed route
        val aisleY = (60f + 2 * 38f + 19f) * scaleY
        val path =
            Path().apply {
                moveTo(20f * scaleX, 292f * scaleY)
                lineTo(170f * scaleX, 280f * scaleY)
                lineTo(170f * scaleX, aisleY)
                quadraticTo(
                    150f * scaleX,
                    aisleY - 2f * scaleY,
                    targetCenter.x,
                    targetCenter.y + 16f * scaleY,
                )
            }

        drawPath(
            path = path,
            color = routeOrangeColor,
            style =
                Stroke(
                    width = 4f * scaleX,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect =
                        PathEffect.dashPathEffect(
                            intervals = floatArrayOf(4f * scaleX, 10f * scaleX),
                            phase = 0f,
                        ),
                ),
        )
    }
}

@Composable
private fun DirectionsStepsList() {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val steps =
        listOf(
            "Come in through the entrance at the back left.",
            "Walk to the centre aisle and head towards the stage.",
            "Stop at row C, the third row from the stage.",
            "Turn left. C4 is the second seat from the aisle.",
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
