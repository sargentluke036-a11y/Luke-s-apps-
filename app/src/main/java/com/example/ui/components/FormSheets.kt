package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BillingUnit
import com.example.data.Gig
import com.example.data.GigCategory
import com.example.data.ServiceOffering
import com.example.data.parseCurrencyToCents
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GigEditorSheet(
    editingGig: Gig? = null,
    prefillService: ServiceOffering? = null,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        clientName: String,
        category: GigCategory,
        amountCents: Long,
        hoursWorked: Double,
        notes: String,
        markRequestedImmediately: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(editingGig, prefillService) {
        mutableStateOf(editingGig?.title ?: prefillService?.title.orEmpty())
    }
    var clientName by remember(editingGig) {
        mutableStateOf(editingGig?.clientName.orEmpty())
    }
    var category by remember(editingGig, prefillService) {
        mutableStateOf(
            editingGig?.parsedCategory
                ?: prefillService?.parsedCategory
                ?: GigCategory.FREELANCE
        )
    }
    var amountText by remember(editingGig, prefillService) {
        val cents = editingGig?.amountCents ?: prefillService?.rateCents
        mutableStateOf(
            if (cents != null && cents > 0L) String.format(Locale.US, "%.2f", cents / 100.0) else ""
        )
    }
    var hoursText by remember(editingGig, prefillService) {
        val hrs = editingGig?.hoursWorked
            ?: prefillService?.let { it.estimatedMinutes / 60.0 }
            ?: 0.0
        mutableStateOf(if (hrs > 0.0) String.format(Locale.US, "%.1f", hrs) else "")
    }
    var notes by remember(editingGig, prefillService) {
        mutableStateOf(editingGig?.notes ?: prefillService?.description.orEmpty())
    }
    var markRequested by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (editingGig != null) "Edit Gig" else "Log New Gig",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Record real work completed or scheduled to generate a clean payment request.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 80) title = it; validationError = null },
                label = { Text("Job title") },
                placeholder = { Text("e.g., Lawn mowing & edging") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gig_title_input"),
            )

            OutlinedTextField(
                value = clientName,
                onValueChange = { if (it.length <= 60) clientName = it; validationError = null },
                label = { Text("Client name") },
                placeholder = { Text("e.g., Sarah Jenkins") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gig_client_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; validationError = null },
                    label = { Text("Amount ($)") },
                    placeholder = { Text("45.00") },
                    prefix = { Text("$") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gig_amount_input"),
                )
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it; validationError = null },
                    label = { Text("Hours (opt)") },
                    placeholder = { Text("1.5") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gig_hours_input"),
                )
            }

            Column {
                Text(
                    text = "Category",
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
                    GigCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 400) notes = it },
                label = { Text("Details or line items (optional)") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gig_notes_input"),
            )

            if (editingGig == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mark as Requested right away",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Turn on if you've already asked the client to pay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = markRequested,
                        onCheckedChange = { markRequested = it },
                    )
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val cents = parseCurrencyToCents(amountText)
                        val hrs = hoursText.trim().ifEmpty { "0" }.toDoubleOrNull()
                        when {
                            title.trim().isEmpty() -> validationError = "Please enter a job title."
                            clientName.trim().isEmpty() -> validationError = "Please enter a client name."
                            cents == null -> validationError = "Enter a valid dollar amount greater than $0."
                            hrs == null || hrs < 0.0 || hrs > 500.0 -> validationError = "Hours must be between 0 and 500."
                            else -> onSave(
                                title.trim(),
                                clientName.trim(),
                                category,
                                cents,
                                hrs,
                                notes.trim(),
                                markRequested,
                            )
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("save_gig_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (editingGig != null) "Save Changes" else "Save Gig")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceEditorSheet(
    editingService: ServiceOffering? = null,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        category: GigCategory,
        rateCents: Long,
        billingUnit: BillingUnit,
        description: String,
        estimatedMinutes: Long,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(editingService) { mutableStateOf(editingService?.title.orEmpty()) }
    var category by remember(editingService) { mutableStateOf(editingService?.parsedCategory ?: GigCategory.FREELANCE) }
    var rateText by remember(editingService) {
        mutableStateOf(
            if (editingService != null) String.format(Locale.US, "%.2f", editingService.rateCents / 100.0) else ""
        )
    }
    var billingUnit by remember(editingService) { mutableStateOf(editingService?.parsedUnit ?: BillingUnit.FLAT) }
    var description by remember(editingService) { mutableStateOf(editingService?.description.orEmpty()) }
    var minutesText by remember(editingService) {
        mutableStateOf((editingService?.estimatedMinutes ?: 60L).toString())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (editingService != null) "Edit Service" else "New Service Template",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 60) title = it; validationError = null },
                label = { Text("Service name") },
                placeholder = { Text("e.g., Furniture assembly") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_title_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it; validationError = null },
                    label = { Text("Rate ($)") },
                    prefix = { Text("$") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("service_rate_input"),
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it; validationError = null },
                    label = { Text("Est. minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("service_minutes_input"),
                )
            }

            Column {
                Text(
                    text = "Billing unit",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BillingUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = billingUnit == unit,
                            onClick = { billingUnit = unit },
                            label = { Text(unit.label) },
                        )
                    }
                }
            }

            Column {
                Text(
                    text = "Category",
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
                    GigCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 240) description = it },
                label = { Text("What's included (optional)") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_desc_input"),
            )

            if (validationError != null) {
                Text(
                    text = validationError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val cents = parseCurrencyToCents(rateText)
                        val mins = minutesText.trim().toLongOrNull()
                        when {
                            title.trim().isEmpty() -> validationError = "Please enter a service name."
                            cents == null || cents < 100L -> validationError = "Rate must be at least $1.00."
                            mins == null || mins !in 5L..1440L -> validationError = "Minutes must be between 5 and 1440."
                            else -> onSave(title.trim(), category, cents, billingUnit, description.trim(), mins)
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("save_service_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (editingService != null) "Save Changes" else "Add Service")
                }
            }
        }
    }
}
