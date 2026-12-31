package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Gig
import com.example.data.GigStatus
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.formatCompactCurrency
import com.example.data.formatCurrency
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WeeklyEarningsChart
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.Mint400
import java.util.Calendar

@Composable
fun OverviewScreen(
    profileState: UiState<UserProfile>,
    gigsState: UiState<List<Gig>>,
    onNewGig: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenGigs: () -> Unit,
    onOpenPayoutSettings: () -> Unit,
    onSelectGig: (Gig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = (profileState as? UiState.Success)?.data ?: UserProfile()
    val gigs = (gigsState as? UiState.Success)?.data.orEmpty()

    val stats = remember(gigs, profile.weeklyGoalCents) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val weekStartMs = cal.timeInMillis

        var paidTotal = 0L
        var paidThisWeek = 0L
        var pendingTotal = 0L
        var draftTotal = 0L
        var pendingCount = 0

        gigs.forEach { gig ->
            val ts = (gig.paidAt ?: gig.requestedAt ?: gig.createdAt)?.toDate()?.time ?: 0L
            when (gig.parsedStatus) {
                GigStatus.PAID -> {
                    paidTotal += gig.amountCents
                    if (ts >= weekStartMs) paidThisWeek += gig.amountCents
                }
                GigStatus.REQUESTED -> {
                    pendingTotal += gig.amountCents
                    pendingCount++
                }
                GigStatus.DRAFT -> {
                    draftTotal += gig.amountCents
                }
            }
        }
        val goal = profile.weeklyGoalCents.coerceAtLeast(100L)
        val progress = (paidThisWeek.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
        OverviewStats(
            paidTotalCents = paidTotal,
            paidThisWeekCents = paidThisWeek,
            pendingTotalCents = pendingTotal,
            draftTotalCents = draftTotal,
            pendingCount = pendingCount,
            goalCents = goal,
            goalProgress = progress,
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (profile.displayName.isNotBlank()) "Hi, ${profile.displayName.substringBefore(' ')}" else "GigLedger",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = onOpenPayoutSettings,
                        shape = RoundedCornerShape(999.dp),
                        color = if (profile.payoutHandle.isNotBlank()) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        },
                        modifier = Modifier.testTag("header_handle_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Wallet,
                                contentDescription = null,
                                tint = if (profile.payoutHandle.isNotBlank()) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = profile.payoutHandle.ifBlank { "Set handle" },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (profile.payoutHandle.isNotBlank()) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Hero Earnings Card with generated emerald artwork backdrop
            item {
                HeroEarningsCard(
                    stats = stats,
                    payoutPlatform = profile.payoutPlatform,
                    onClickGoal = onOpenPayoutSettings,
                )
            }

            // Summary Stat Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CompactStatCard(
                        label = "Pending",
                        value = formatCompactCurrency(stats.pendingTotalCents),
                        caption = if (stats.pendingCount == 1) "1 request" else "${stats.pendingCount} requests",
                        icon = Icons.Outlined.Share,
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatCard(
                        label = "Drafts",
                        value = formatCompactCurrency(stats.draftTotalCents),
                        caption = "Ready to send",
                        icon = Icons.Outlined.ReceiptLong,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        icon = Icons.Outlined.Add,
                        label = "Log Gig",
                        onClick = onNewGig,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_log_gig"),
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.LocalOffer,
                        label = "Services",
                        onClick = onOpenServices,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_services"),
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.TrendingUp,
                        label = "Goal",
                        onClick = onOpenPayoutSettings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_goal"),
                    )
                }
            }

            // Custom Canvas 7-Day Earnings Chart
            item {
                WeeklyEarningsChart(gigs = gigs)
            }

            // Recent Activity Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent Gigs",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (gigs.isNotEmpty()) {
                        TextButton(onClick = onOpenGigs) {
                            Text("View all")
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            when (gigsState) {
                is UiState.Loading -> item { LoadingCard() }
                is UiState.Error -> item { ErrorStateCard(message = gigsState.message) }
                is UiState.Success -> {
                    if (gigsState.data.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Outlined.ReceiptLong,
                                title = "No gigs logged yet",
                                subtitle = "Add your first side job to track earnings and share a clean payment request with your handle.",
                                actionLabel = "Log First Gig",
                                onAction = onNewGig,
                            )
                        }
                    } else {
                        items(gigsState.data.take(4), key = { it.id }) { gig ->
                            OverviewGigRow(
                                gig = gig,
                                onClick = { onSelectGig(gig) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class OverviewStats(
    val paidTotalCents: Long,
    val paidThisWeekCents: Long,
    val pendingTotalCents: Long,
    val draftTotalCents: Long,
    val pendingCount: Int,
    val goalCents: Long,
    val goalProgress: Float,
)

@Composable
private fun HeroEarningsCard(
    stats: OverviewStats,
    payoutPlatform: String,
    onClickGoal: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_home_banner_1798719743707)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClickGoal)
            .testTag("hero_earnings_card"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_home_banner_1798719743707,
                contentDescription = stringResource(R.string.cd_banner_bg),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize(),
            )
            // Soft scrim so typography stays effortlessly legible across themes
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "PAID THIS WEEK",
                        style = MaterialTheme.typography.labelSmall,
                        color = Mint400,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = payoutPlatform,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = formatCurrency(stats.paidThisWeekCents),
                    style = MaterialTheme.typography.displayLarge,
                    fontFamily = JetBrainsMonoFamily,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Total paid all time: ${formatCurrency(stats.paidTotalCents)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.80f),
                )

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Weekly goal: ${formatCompactCurrency(stats.goalCents)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                    Text(
                        text = "${(stats.goalProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Mint400,
                    )
                }

                Spacer(Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = { stats.goalProgress },
                    color = Mint400,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )
            }
        }
    }
}

@Composable
private fun CompactStatCard(
    label: String,
    value: String,
    caption: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OverviewGigRow(
    gig: Gig,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_gig_card_${gig.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryIconBadge(category = gig.parsedCategory)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = gig.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = gig.clientName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatCurrency(gig.amountCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                StatusPill(status = gig.parsedStatus)
            }
        }
    }
}
