package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PayoutPlatform
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.parseCurrencyToCents
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingCard
import java.util.Locale

@Composable
fun SettingsScreen(
    profileState: UiState<UserProfile>,
    userEmail: String?,
    isBusy: Boolean,
    onSaveProfile: (
        displayName: String,
        payoutHandle: String,
        payoutPlatform: PayoutPlatform,
        weeklyGoalCents: Long,
        defaultNote: String,
    ) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loadedProfile = (profileState as? UiState.Success)?.data

    var displayName by remember { mutableStateOf("") }
    var payoutHandle by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf(PayoutPlatform.VENMO) }
    var weeklyGoalText by remember { mutableStateOf("500.00") }
    var defaultNote by remember { mutableStateOf("Thank you for supporting my work!") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        loadedProfile?.displayName,
        loadedProfile?.payoutHandle,
        loadedProfile?.payoutPlatform,
        loadedProfile?.weeklyGoalCents,
        loadedProfile?.defaultNote,
    ) {
        if (loadedProfile != null) {
            displayName = loadedProfile.displayName
            payoutHandle = loadedProfile.payoutHandle
            selectedPlatform = PayoutPlatform.fromRaw(loadedProfile.payoutPlatform)
            weeklyGoalText = String.format(Locale.US, "%.2f", loadedProfile.weeklyGoalCents / 100.0)
            defaultNote = loadedProfile.defaultNote
        }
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
                Text(
                    text = "Payout & Goals",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Customize your payment-request handle and weekly income target.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (profileState is UiState.Loading) {
                item { LoadingCard() }
            }
            if (profileState is UiState.Error) {
                item { ErrorStateCard(message = profileState.message) }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "Public Payout Label",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        Column {
                            Text(
                                text = "Preferred platform",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PayoutPlatform.entries.forEach { platform ->
                                    FilterChip(
                                        selected = selectedPlatform == platform,
                                        onClick = { selectedPlatform = platform },
                                        label = { Text(platform.label) },
                                        modifier = Modifier.testTag("platform_${platform.name.lowercase()}"),
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = payoutHandle,
                            onValueChange = { if (it.length <= 40) payoutHandle = it; validationError = null },
                            label = { Text("${selectedPlatform.label} handle") },
                            placeholder = {
                                Text(
                                    when (selectedPlatform) {
                                        PayoutPlatform.VENMO -> "@your-handle"
                                        PayoutPlatform.CASH_APP -> "\$yourtag"
                                        else -> "email or @handle"
                                    }
                                )
                            },
                            supportingText = {
                                Text("Plain text handle included in shared payment requests. Never enter passwords.")
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payout_handle_input"),
                        )

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { if (it.length <= 60) displayName = it },
                            label = { Text("Your name on requests") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("display_name_input"),
                        )

                        OutlinedTextField(
                            value = weeklyGoalText,
                            onValueChange = { weeklyGoalText = it; validationError = null },
                            label = { Text("Weekly earnings goal ($)") },
                            prefix = { Text("$") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weekly_goal_input"),
                        )

                        OutlinedTextField(
                            value = defaultNote,
                            onValueChange = { if (it.length <= 200) defaultNote = it },
                            label = { Text("Default thank-you note") },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("default_note_input"),
                        )

                        if (validationError != null) {
                            Text(
                                text = validationError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Button(
                            onClick = {
                                val goalCents = parseCurrencyToCents(weeklyGoalText)
                                if (goalCents == null || goalCents < 100L) {
                                    validationError = "Enter a weekly goal of at least $1.00."
                                } else {
                                    onSaveProfile(
                                        displayName,
                                        payoutHandle,
                                        selectedPlatform,
                                        goalCents,
                                        defaultNote,
                                    )
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_profile_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Save Payout Settings")
                        }
                    }
                }
            }

            // Honest Transparency Notice
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "How GigLedger works",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "GigLedger helps you organize real side-hustle work, price your services, and share clean payment requests listing your handle. It never generates money automatically, links bank accounts, stores credentials, or processes transfers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Account card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Signed in",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = userEmail ?: "Google Account",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Sign out")
                        }
                    }
                }
            }
        }
    }
}
