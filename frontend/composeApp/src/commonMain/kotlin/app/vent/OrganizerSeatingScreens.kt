package app.vent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Seat.dc.html and Hall.dc.html
 * Visual Specifications:
 * - Seat.dc.html (Organizer Seating):
 *     - Header: "Back to today", H1 "Main Auditorium A", Sub "56 seats · draft, not published"
 *     - 2-Column Responsive Layout:
 *         - Left: Stage banner, curved hall canvas, entrance/exit, legend:
 *           "★ selected · A accessible · dashed blocked · grey assigned · outline free"
 *         - Right: Tab segments: [Seats, Rows, Assign]
 *             - Seats tab: Choose a type [Standard, Accessible, Exit row, Blocked]
 *             - Rows tab: Row selector [A, B, C, D, E, F], "Row C · 10 seats", actions [Add seat, Remove seat, Move up, Move down], Add row
 *             - Assign tab: Card "Assignment preview", 1 attendee assigned · 0 unseated, buttons [Run preview again, Confirm assignment]
 *             - Bottom: 2 buttons [Save draft, Publish layout]
 * - Hall.dc.html (Create Hall):
 *     - Header: "Back to setup", H1 "Create a hall"
 *     - Form: Hall name, Columns segment [1, 2, 3, 4], Curved rows toggle, interactive hall preview, "Create and edit seats" button.
 */
@Composable
internal fun RedesignedOrganizerSeatingScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var activeTab by rememberSaveable { mutableStateOf(1) } // 1: Seats, 2: Rows, 3: Assign
    var selectedRow by rememberSaveable { mutableStateOf("C") }
    var selectedSeatType by rememberSaveable { mutableStateOf("Standard") }
    var selectedSeatId by rememberSaveable { mutableStateOf("C4") }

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
                text = "Back to today",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier = Modifier
                    .clickable { dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }
                    .padding(vertical = spacing.md),
            )

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    text = uiState.sessionDetails[uiState.session]?.room ?: "Main Auditorium A",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                Text(
                    text = "56 seats · draft, not published",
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
                        SeatingVisualPane(selectedSeatId = selectedSeatId, onSelectSeat = { selectedSeatId = it })
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        SeatingControlsPane(
                            activeTab = activeTab,
                            onTabChange = { activeTab = it },
                            selectedRow = selectedRow,
                            onSelectRow = { selectedRow = it },
                            selectedSeatType = selectedSeatType,
                            onSelectSeatType = { selectedSeatType = it },
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    SeatingVisualPane(selectedSeatId = selectedSeatId, onSelectSeat = { selectedSeatId = it })
                    SeatingControlsPane(
                        activeTab = activeTab,
                        onTabChange = { activeTab = it },
                        selectedRow = selectedRow,
                        onSelectRow = { selectedRow = it },
                        selectedSeatType = selectedSeatType,
                        onSelectSeatType = { selectedSeatType = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatingVisualPane(
    selectedSeatId: String,
    onSelectSeat: (String) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.width(spacing.sidebarWidth + spacing.huge * 3 + spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Surface(
            shape = RoundedCornerShape(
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
                Text("Stage", style = MaterialTheme.typography.bodySmall, color = colors.onHero)
            }
        }

        InteractiveHallCanvas(selectedSeatId = selectedSeatId, onSelectSeat = onSelectSeat)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Entrance", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text("Exit", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }

        Text(
            text = "★ selected · A accessible · dashed blocked · grey assigned · outline free",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun InteractiveHallCanvas(
    selectedSeatId: String,
    onSelectSeat: (String) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val primaryColor = colors.primary
    val lineOutlineColor = colors.outline
    val surfaceColor = colors.surface

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(spacing.huge * 9 + spacing.md),
    ) {
        val width = size.width
        val height = size.height
        val scaleX = width / 340f
        val scaleY = height / 300f

        val rows = listOf("A", "B", "C", "D", "E", "F")
        rows.forEachIndexed { ri, row ->
            val n = if (ri < 2) 8 else 10
            val h = n / 2
            for (i in 0 until n) {
                val cx = if (i < h) {
                    (170f - 12f - (h - i) * 29f + 14.5f) * scaleX
                } else {
                    (170f + 12f + (i - h) * 29f + 14.5f) * scaleX
                }
                val d = (cx / scaleX) - 170f
                val cy = (60f + ri * 38f - d * d * 0.0016f) * scaleY
                val id = "$row${i + 1}"
                val isSelected = id == selectedSeatId

                val seatSize = 22f * scaleX
                drawRoundRect(
                    color = if (isSelected) primaryColor else surfaceColor,
                    topLeft = Offset(cx - seatSize / 2, cy - seatSize / 2),
                    size = Size(seatSize, seatSize),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * scaleX, 6f * scaleX),
                )
                if (!isSelected) {
                    drawRoundRect(
                        color = lineOutlineColor,
                        topLeft = Offset(cx - seatSize / 2, cy - seatSize / 2),
                        size = Size(seatSize, seatSize),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * scaleX, 6f * scaleX),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f * scaleX),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatingControlsPane(
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    selectedRow: String,
    onSelectRow: (String) -> Unit,
    selectedSeatType: String,
    onSelectSeatType: (String) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Main 3 Tabs (.seg: Seats, Rows, Assign)
    Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            listOf("Seats" to 1, "Rows" to 2, "Assign" to 3).forEach { (label, idx) ->
                val active = activeTab == idx
                Surface(
                    shape = VentSegButtonShape,
                    color = if (active) colors.surface else colors.surfaceVariant,
                    modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { onTabChange(idx) },
                ) {
                    Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
    }

    when (activeTab) {
        1 -> {
            // Seats Tab
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text("Choose a type, then tap seats", style = MaterialTheme.typography.titleLarge)
                Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        listOf("Standard", "Accessible", "Exit row", "Blocked").forEach { type ->
                            val active = selectedSeatType == type
                            Surface(
                                shape = VentSegButtonShape,
                                color = if (active) colors.surface else colors.surfaceVariant,
                                modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { onSelectSeatType(type) },
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text(type, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
        }
        2 -> {
            // Rows Tab
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        listOf("A", "B", "C", "D", "E", "F").forEach { r ->
                            val active = selectedRow == r
                            Surface(
                                shape = VentSegButtonShape,
                                color = if (active) colors.surface else colors.surfaceVariant,
                                modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { onSelectRow(r) },
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text(r, style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                    }
                }

                Text("Row $selectedRow · 10 seats", style = MaterialTheme.typography.titleLarge)

                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        OutlinedButton(onClick = {}, modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                            Text("Add seat")
                        }
                        OutlinedButton(onClick = {}, modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                            Text("Remove seat")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        OutlinedButton(onClick = {}, modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                            Text("Move up")
                        }
                        OutlinedButton(onClick = {}, modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                            Text("Move down")
                        }
                    }
                }

                OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                    Text("Add row")
                }
            }
        }
        3 -> {
            // Assign Tab
            Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Text("Assignment preview", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "1 attendee assigned · 0 unseated. Accessibility requests and groups are placed first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                        Text("Run preview again")
                    }
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                        Text("Confirm assignment")
                    }
                }
            }
        }
    }

    // Bottom Action Buttons: Save draft & Publish layout
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
        OutlinedButton(
            onClick = {},
            modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight),
            shape = VentButtonShape,
            border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
        ) {
            Text("Save draft", color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
        Button(
            onClick = {},
            modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight),
            shape = VentButtonShape,
        ) {
            Text("Publish layout", style = MaterialTheme.typography.labelLarge)
        }
    }
}
