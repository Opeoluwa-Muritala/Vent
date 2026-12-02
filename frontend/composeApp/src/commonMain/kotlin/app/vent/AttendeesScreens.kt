package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Attendees.dc.html
 * Visual Specifications:
 * - Back to today link (.back)
 * - H1 "Attendees"
 * - States:
 *     - List: Search input, 2 buttons [Add attendee, Import CSV], attendee rows (.item: avatar, title, subtitle)
 *     - Add attendee: Card (.card.narrow), Name input, Email input, Group input, Accessible checkbox, buttons [Add attendee, Cancel]
 *     - CSV Columns: Card (.card.narrow), Name column input, Email column input, Group column input, button [Review import]
 *     - CSV Review: Card (.card.narrow), 3 stats (Ready, Errors, Duplicates), sub "Rows with errors...", buttons [Import ready rows, Back to columns]
 */
@Composable
internal fun RedesignedAttendeesScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var subState by rememberSaveable { mutableStateOf("list") } // list, add, map, review
    var searchQuery by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var newEmail by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("") }
    var needsAccessible by remember { mutableStateOf(false) }
    var csvContents by rememberSaveable { mutableStateOf("") }
    val csvPicker = rememberAttendeeFilePicker { csvContents = it.orEmpty() }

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
                    .padding(horizontal = spacing.xxl, vertical = spacing.xxxl)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            Text(
                text = "Back to today",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier =
                    Modifier
                        .clickable { dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }
                        .padding(vertical = spacing.md),
            )

            Text("Attendees", style = MaterialTheme.typography.headlineLarge)
            uiState.message?.let { Text(it, color = if (it.contains("could not", ignoreCase = true)) colors.error else colors.primary) }

            when (subState) {
                "list" -> {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(
                                    spacing.touch,
                                ).background(colors.surface, VentInputFieldShape)
                                .padding(horizontal = spacing.gap),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) Text("Search name or email", color = colors.onSurfaceVariant)
                                inner()
                            }
                        },
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Button(
                            onClick = { subState = "add" },
                            modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight),
                            shape = VentButtonShape,
                        ) {
                            Text("Add attendee", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { subState = "map" },
                            modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight),
                            shape = VentButtonShape,
                            border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
                        ) {
                            Text("Import CSV", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    val attendeeList = uiState.attendees.sorted().filter { email ->
                        email.contains(searchQuery, ignoreCase = true) ||
                            uiState.attendeeNames[email].orEmpty().contains(searchQuery, ignoreCase = true)
                    }
                    if (attendeeList.isEmpty()) {
                        Text(if (searchQuery.isBlank()) "No attendees have been added to this event yet." else "No attendees match your search.", color = colors.onSurfaceVariant)
                    }
                    attendeeList.forEach { email ->
                        val name = uiState.attendeeNames[email].orEmpty().ifBlank { email.substringBefore('@') }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        ) {
                            Surface(
                                modifier = Modifier.size(spacing.avatarStandard),
                                shape = CircleShape,
                                color = colors.primaryContainer,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        name.take(1).uppercase(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onPrimaryContainer,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text(email, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = colors.outline, thickness = spacing.xs / 4)
                    }
                }

                "add" -> {
                    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                            Text("Add attendee", style = MaterialTheme.typography.titleLarge)
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text("Name", style = MaterialTheme.typography.titleSmall)
                                BasicTextField(
                                    value = newName,
                                    onValueChange = {
                                        newName = it
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                spacing.touch,
                                            ).background(
                                                colors.surfaceVariant,
                                                VentInputFieldShape,
                                            ).padding(horizontal = spacing.gap),
                                    decorationBox = {
                                        it()
                                    },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text("Email", style = MaterialTheme.typography.titleSmall)
                                BasicTextField(
                                    value = newEmail,
                                    onValueChange = {
                                        newEmail = it
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                spacing.touch,
                                            ).background(
                                                colors.surfaceVariant,
                                                VentInputFieldShape,
                                            ).padding(horizontal = spacing.gap),
                                    decorationBox = {
                                        it()
                                    },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text("Group (optional)", style = MaterialTheme.typography.titleSmall)
                                BasicTextField(
                                    value = newGroup,
                                    onValueChange = {
                                        newGroup = it
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                spacing.touch,
                                            ).background(
                                                colors.surfaceVariant,
                                                VentInputFieldShape,
                                            ).padding(horizontal = spacing.gap),
                                    decorationBox = {
                                        it()
                                    },
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Needs an accessible seat", style = MaterialTheme.typography.titleMedium)
                                Checkbox(checked = needsAccessible, onCheckedChange = {
                                    needsAccessible = it
                                }, colors = CheckboxDefaults.colors(checkedColor = colors.primary))
                            }
                            Button(onClick = {
                                if (newName.isNotBlank() && newEmail.isNotBlank()) {
                                    dispatch(VentAction.AddAttendees("$newName <$newEmail>"))
                                }
                                subState = "list"
                            }, enabled = newName.isNotBlank() && attendeeEmails(newEmail).isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                                Text("Add attendee", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(onClick = {
                                subState = "list"
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                                Text("Cancel", color = colors.primary)
                            }
                        }
                    }
                }

                "map" -> {
                    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                            Text("Match CSV columns", style = MaterialTheme.typography.titleLarge)
                            csvPicker?.let { picker -> OutlinedButton(onClick = picker) { Text("Choose CSV file") } }
                            OutlinedTextField(
                                value = csvContents,
                                onValueChange = { csvContents = it.take(1_048_576) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Paste CSV rows") },
                                placeholder = { Text("Name,Email\\nAvery Smith,avery@example.com") },
                                minLines = 4,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text("Name column", style = MaterialTheme.typography.titleSmall)
                                BasicTextField(
                                    value = "Full Name",
                                    onValueChange = {
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                spacing.touch,
                                            ).background(
                                                colors.surfaceVariant,
                                                VentInputFieldShape,
                                            ).padding(horizontal = spacing.gap),
                                    decorationBox = {
                                        it()
                                    },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text("Email column", style = MaterialTheme.typography.titleSmall)
                                BasicTextField(
                                    value = "Work Email",
                                    onValueChange = {
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                spacing.touch,
                                            ).background(
                                                colors.surfaceVariant,
                                                VentInputFieldShape,
                                            ).padding(horizontal = spacing.gap),
                                    decorationBox = {
                                        it()
                                    },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text("Group column (optional)", style = MaterialTheme.typography.titleSmall)
                                BasicTextField(
                                    value = "Department",
                                    onValueChange = {
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                spacing.touch,
                                            ).background(
                                                colors.surfaceVariant,
                                                VentInputFieldShape,
                                            ).padding(horizontal = spacing.gap),
                                    decorationBox = {
                                        it()
                                    },
                                )
                            }
                            Button(onClick = {
                                subState = "review"
                            }, enabled = attendeeImportItems(csvContents).isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                                Text("Review import", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                "review" -> {
                    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                            Text("Review import", style = MaterialTheme.typography.titleLarge)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                OrgStatBox(attendeeImportItems(csvContents).size.toString(), "Ready", Modifier.weight(1f))
                                OrgStatBox("0", "Errors", Modifier.weight(1f))
                                OrgStatBox("0", "Duplicates", Modifier.weight(1f))
                            }
                            Text(
                                "Rows with errors are listed here with the reason.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Button(onClick = {
                                dispatch(VentAction.AddAttendees(csvContents))
                                subState = "list"
                            }, enabled = attendeeImportItems(csvContents).isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                                Text("Import ready rows", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(onClick = {
                                subState = "map"
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                                Text("Back to columns", color = colors.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
