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
import androidx.compose.ui.text.font.FontWeight
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Quests.dc.html
 * Visual Specifications:
 * - H1 "Quests"
 * - 2-Column Responsive Layout (.cols):
 *     - Left:
 *         - .hero card: subtitle "Your points", giant points (42sp bold), subtitle "Complete a quest to unlock your first badge."
 *         - Action quest card (.card): "Meet people", "10 pts", "Action", button "Open"
 *         - Poll quest card (.card): "Pick a priority", "10 pts", "Poll", button "Answer"
 *         - Quiz quest card (.card): "Keynote quiz", "10 pts", "Quiz", button "Take quiz"
 *     - Right:
 *         - Badge progress card (.card): "Both sessions", "30 pts", .bar (progress 0/2 check-ins · Full House badge)
 *         - Badge progress card (.card): "Opinion leader", "15 pts", .bar (0 of 3 polls · Voice badge)
 *         - Badge progress card (.card): "Early bird", "10 pts", .bar (Be checked in before a session starts)
 *         - Leaderboard card (.card): H2 "Leaderboard", Sub "Rankings appear after the first points are earned."
 *         - Button .btn.alt "Open my Wrapped"
 */
@Composable
internal fun RedesignedQuestsScreen(
    uiState: VentUiState,
    email: String,
    dispatch: (VentAction) -> Unit,
    onOpenWrapped: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val responses = uiState.questResponses[email].orEmpty()
    val totalEarned = uiState.questDefinitions.filter { it.title in responses }.sumOf { it.points }
    var activeQuestModal by rememberSaveable { mutableStateOf<QuestDefinition?>(null) }
    var selectedOption by rememberSaveable { mutableStateOf<String?>(null) }
    var actionPendingApproval by rememberSaveable { mutableStateOf(false) }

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
            Text(
                text = "Quests",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
            )

            if (isExpanded) {
                // Desktop 2-Column Responsive Grid (.cols)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.gutter),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Left Column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        QuestsLeftColumn(
                            totalPoints = totalEarned,
                            questDefinitions = uiState.questDefinitions,
                            responses = responses.keys,
                            onOpenQuest = { activeQuestModal = it },
                        )
                    }

                    // Right Column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        QuestsRightColumn(
                            uiState = uiState,
                            onOpenWrapped = onOpenWrapped,
                        )
                    }
                }
            } else {
                // Mobile Single Column
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    QuestsLeftColumn(
                        totalPoints = totalEarned,
                        questDefinitions = uiState.questDefinitions,
                        responses = responses.keys,
                        onOpenQuest = { activeQuestModal = it },
                    )
                    QuestsRightColumn(
                        uiState = uiState,
                        onOpenWrapped = onOpenWrapped,
                    )
                }
            }
        }
    }

    // Modal Sub-views for Quests (Action, Poll, Quiz)
    activeQuestModal?.let { quest ->
        AlertDialog(
            onDismissRequest = { activeQuestModal = null },
            title = {
                Text(quest.title, style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Text(
                        text = "${quest.kind} · ${quest.points} pts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(quest.prompt, style = MaterialTheme.typography.titleSmall)

                    if (quest.kind == "Action") {
                        if (actionPendingApproval) {
                            Surface(shape = VentTagShape, color = colors.live) {
                                Text(
                                    text = "Waiting for approval",
                                    color = colors.onLive,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                                )
                            }
                            Text(
                                "Points are added once an organizer approves it.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        } else {
                            Button(
                                onClick = {
                                    actionPendingApproval = true
                                    dispatch(VentAction.CompleteQuest(quest.title, "Completed"))
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                                shape = VentButtonShape,
                            ) {
                                Text("I've done this", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    } else {
                        val options = if (quest.options.isNotEmpty()) quest.options else listOf("Agentic workflows", "On-device models")
                        options.forEach { option ->
                            OutlinedButton(
                                onClick = { selectedOption = option },
                                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                                shape = VentButtonShape,
                                border =
                                    androidx.compose.foundation.BorderStroke(
                                        spacing.xs / 2,
                                        if (selectedOption == option) colors.primary else colors.outline,
                                    ),
                            ) {
                                Text(option, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (quest.kind != "Action") {
                    Button(
                        onClick = {
                            selectedOption?.let { opt ->
                                dispatch(VentAction.CompleteQuest(quest.title, opt))
                            }
                            activeQuestModal = null
                        },
                        enabled = selectedOption != null,
                        shape = VentButtonShape,
                    ) {
                        Text("Submit answer", style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { activeQuestModal = null }) {
                    Text("Cancel", color = colors.primary)
                }
            },
        )
    }
}

@Composable
private fun QuestsLeftColumn(
    totalPoints: Int,
    questDefinitions: List<QuestDefinition>,
    responses: Set<String>,
    onOpenQuest: (QuestDefinition) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Hero Points Card
    Surface(
        shape = VentHeroShape,
        color = colors.hero,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = "Your points",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.heroMuted,
            )
            Text(
                text = "$totalPoints",
                style = MaterialTheme.typography.seatDisplayNumber,
                color = colors.onHero,
            )
            Text(
                text =
                    if (totalPoints >
                        0
                    ) {
                        "Keep completing quests to level up your badges."
                    } else {
                        "Complete a quest to unlock your first badge."
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.heroMuted,
            )
        }
    }

    // Quest Items
    val defaultQuests =
        listOf(
            QuestDefinition("Meet people", "Action", "Meet someone from another team", 10),
            QuestDefinition("Pick a priority", "Poll", "Which priority will have the highest impact?", 10),
            QuestDefinition("Keynote quiz", "Quiz", "What was the core architectural pattern introduced in the keynote?", 10),
        )

    val questsToDisplay = if (questDefinitions.isNotEmpty()) questDefinitions else defaultQuests

    questsToDisplay.forEach { quest ->
        val isCompleted = quest.title in responses
        Surface(
            shape = VentCardShape,
            color = colors.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(quest.title, style = MaterialTheme.typography.titleLarge)
                    Text("${quest.points} pts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(quest.kind, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)

                Button(
                    onClick = { onOpenQuest(quest) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                    shape = VentButtonShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = if (isCompleted) colors.surfaceVariant else colors.primary,
                            contentColor = if (isCompleted) colors.onSurfaceVariant else colors.onPrimary,
                        ),
                    enabled = !isCompleted,
                ) {
                    Text(
                        text =
                            if (isCompleted) {
                                "Completed"
                            } else {
                                when (quest.kind) {
                                    "Poll" -> "Answer"
                                    "Quiz" -> "Take quiz"
                                    else -> "Open"
                                }
                            },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestsRightColumn(
    uiState: VentUiState,
    onOpenWrapped: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Both sessions (Full House badge)
    BadgeProgressCard(
        title = "Both sessions",
        points = "30 pts",
        progressText = "${if (uiState.isCheckedIn) 1 else 0} of 2 check-ins · Full House badge",
        progressFraction = if (uiState.isCheckedIn) 0.5f else 0f,
    )

    // Opinion leader (Voice badge)
    BadgeProgressCard(
        title = "Opinion leader",
        points = "15 pts",
        progressText = "0 of 3 polls · Voice badge",
        progressFraction = 0f,
    )

    // Early bird
    BadgeProgressCard(
        title = "Early bird",
        points = "10 pts",
        progressText = "Be checked in before a session starts",
        progressFraction = 0f,
    )

    // Leaderboard card
    Surface(
        shape = VentCardShape,
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text("Leaderboard", style = MaterialTheme.typography.titleLarge)
            Text(
                "Rankings appear after the first points are earned.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }

    // Button: Open my Wrapped (.btn.alt)
    OutlinedButton(
        onClick = onOpenWrapped,
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
    ) {
        Text("Open my Wrapped", color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun BadgeProgressCard(
    title: String,
    points: String,
    progressText: String,
    progressFraction: Float,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = VentCardShape,
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(points, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            // Progress bar (.bar { height: 8px; border-radius: 4px; background: var(--soft) })
            Surface(
                modifier = Modifier.fillMaxWidth().height(spacing.sm),
                shape =
                    androidx.compose.foundation.shape
                        .RoundedCornerShape(spacing.xs),
                color = colors.surfaceVariant,
            ) {
                if (progressFraction > 0f) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = progressFraction)
                                .background(colors.primary),
                    )
                }
            }

            Text(
                text = progressText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of Wrapped.dc.html
 * Visual Specifications:
 * - Narrow column (.col.narrow)
 * - Close button (.back "Close")
 * - Hero Card (padding: 28px; gap: 20px; border-radius: 22px):
 *     - Tag "Your Wrapped"
 *     - H1 (34sp bold) "TechCon Summit 2025"
 *     - Giant Points: 64sp bold, sub "points"
 *     - 2x2 stats grid (.two):
 *         - Sessions attended
 *         - Seats booked
 *         - Polls answered
 *         - Leaderboard rank (#[–])
 *     - Sub "Badges earned appear here"
 */
@Composable
internal fun RedesignedWrappedScreen(
    uiState: VentUiState,
    onClose: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val attendedCount = if (uiState.isCheckedIn) 1 else 0
    val bookedCount = if (uiState.confirmedSeat.isNotBlank()) 1 else 0
    val pollsCount = 0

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
                    .padding(horizontal = spacing.xxl, vertical = spacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            Text(
                text = "Close",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier =
                    Modifier
                        .clickable(onClick = onClose)
                        .padding(vertical = spacing.md),
            )

            Surface(
                shape = VentHeroShape,
                color = colors.hero,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(spacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(spacing.xxl),
                ) {
                    Surface(shape = VentTagShape, color = colors.live) {
                        Text(
                            text = "Your Wrapped",
                            color = colors.onLive,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = spacing.sm + spacing.xs / 4, vertical = spacing.xs),
                        )
                    }

                    Text(
                        text = "TechCon Summit 2025",
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.onHero,
                    )

                    Column {
                        Text(
                            text = "0",
                            style = MaterialTheme.typography.wrappedGiantNumber,
                            color = colors.onHero,
                        )
                        Text(
                            text = "points",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.heroMuted,
                        )
                    }

                    // 2x2 Stats Grid (.two)
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$attendedCount", style = MaterialTheme.typography.headlineLarge, color = colors.onHero)
                                Text("Sessions attended", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$bookedCount", style = MaterialTheme.typography.headlineLarge, color = colors.onHero)
                                Text("Seats booked", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$pollsCount", style = MaterialTheme.typography.headlineLarge, color = colors.onHero)
                                Text("Polls answered", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("#–", style = MaterialTheme.typography.headlineLarge, color = colors.onHero)
                                Text("Leaderboard rank", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
                            }
                        }
                    }

                    Text(
                        text = "Badges earned appear here",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroMuted,
                    )
                }
            }
        }
    }
}
