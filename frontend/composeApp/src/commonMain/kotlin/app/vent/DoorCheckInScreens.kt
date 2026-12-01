package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Staff.dc.html and DoorStates.dc.html
 * Visual Specifications:
 * - Subtitle: "Staff and organizers · Main Auditorium A"
 * - H1 "Door check-in"
 * - Seg buttons: [Scan pass, Find by name]
 * - 2-Column Responsive Layout (.cols):
 *     - Left:
 *         - Scan pass: Hero panel (300px height, centered 200x200px box with 4px solid #FFC247, 28px radius), Torch button
 *         - Find by name: Search input, attendee item with "Check in" button
 *     - Right: Result cards:
 *         - Accepted: Card, Tag "✓ Checked in", H2 "[Attendee name] · Seat C4", Button "Scan next"
 *         - Already checked in: Tag "✓ Already checked in", H2, Button "Scan next"
 *         - Rejected: Card with 2px solid var(--err), H2 "✕ Not accepted", Sub "This pass is not for this session...", Button "Try again"
 */
@Composable
internal fun RedesignedDoorCheckInScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var activeTab by rememberSaveable { mutableStateOf("scan") } // "scan" or "find"
    var searchName by rememberSaveable { mutableStateOf("") }
    var scanResult by rememberSaveable { mutableStateOf<String?>("ok") } // "ok", "again", "bad", null
    var torchOn by rememberSaveable { mutableStateOf(false) }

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
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    text = "Staff and organizers · Main Auditorium A",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "Door check-in",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
            }

            Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    listOf("Scan pass" to "scan", "Find by name" to "find").forEach { (label, key) ->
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
                        DoorLeftColumn(
                            activeTab = activeTab,
                            torchOn = torchOn,
                            onToggleTorch = { torchOn = !torchOn },
                            searchName = searchName,
                            onSearchChange = { searchName = it },
                            onCheckInAttendee = { scanResult = "ok" },
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                        DoorRightColumn(scanResult = scanResult, onScanNext = { scanResult = null })
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                    DoorLeftColumn(
                        activeTab = activeTab,
                        torchOn = torchOn,
                        onToggleTorch = { torchOn = !torchOn },
                        searchName = searchName,
                        onSearchChange = { searchName = it },
                        onCheckInAttendee = { scanResult = "ok" },
                    )
                    DoorRightColumn(scanResult = scanResult, onScanNext = { scanResult = null })
                }
            }
        }
    }
}

@Composable
private fun DoorLeftColumn(
    activeTab: String,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    searchName: String,
    onSearchChange: (String) -> Unit,
    onCheckInAttendee: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    if (activeTab == "scan") {
        // Viewfinder Hero (height: 300px, 200x200 box with 4px solid #FFC247, 28px radius)
        Surface(
            shape = VentHeroShape,
            color = colors.hero,
            modifier = Modifier.fillMaxWidth().height(spacing.sidebarWidth + spacing.huge * 2 + spacing.sm),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    modifier = Modifier.size(spacing.sidebarWidth - spacing.xxl),
                    shape = RoundedCornerShape(spacing.gutter),
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    border = androidx.compose.foundation.BorderStroke(spacing.xs, colors.live),
                ) {}
                Spacer(Modifier.height(spacing.md))
                Text("Scan the attendee's pass", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
            }
        }

        OutlinedButton(
            onClick = onToggleTorch,
            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
            shape = VentButtonShape,
            border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
        ) {
            Text(if (torchOn) "Torch off" else "Torch", color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        BasicTextField(
            value = searchName,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth().height(spacing.touch).background(colors.surface, VentInputFieldShape).padding(horizontal = spacing.gap),
            decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (searchName.isEmpty()) Text("Search by name", color = colors.onSurfaceVariant); inner() } },
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Surface(modifier = Modifier.size(spacing.avatarStandard), shape = CircleShape, color = colors.primaryContainer) {
                Box(contentAlignment = Alignment.Center) { Text("A", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer) }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text("Attendee Name", style = MaterialTheme.typography.titleMedium)
                Text("Seat C4", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Button(onClick = onCheckInAttendee, shape = VentButtonShape) {
                Text("Check in", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun DoorRightColumn(
    scanResult: String?,
    onScanNext: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    when (scanResult) {
        "ok" -> {
            Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Surface(shape = VentTagShape, color = colors.live) {
                        Text("✓ Checked in", color = colors.onLive, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs))
                    }
                    Text("Attendee Name · Seat C4", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onScanNext, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                        Text("Scan next", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        "again" -> {
            Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Surface(shape = VentTagShape, color = colors.live) {
                        Text("✓ Already checked in", color = colors.onLive, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs))
                    }
                    Text("Attendee Name · Seat C4", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onScanNext, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                        Text("Scan next", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        "bad" -> {
            Surface(
                shape = VentCardShape,
                color = colors.surface,
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Text("✕ Not accepted", style = MaterialTheme.typography.titleLarge, color = colors.error)
                    Text("This pass is not for this session. Offline or failed checks are never accepted.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Button(onClick = onScanNext, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                        Text("Try again", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
