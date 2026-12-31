package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class GigCategory(val label: String) {
    ERRANDS("Errands"),
    YARD_WORK("Yard Work"),
    TUTORING("Tutoring"),
    FREELANCE("Freelance"),
    RESALE("Resale"),
    HANDYMAN("Handyman"),
    DELIVERY("Delivery"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): GigCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class GigStatus(val label: String) {
    DRAFT("Draft"),
    REQUESTED("Requested"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String): GigStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class BillingUnit(val label: String, val shortSuffix: String) {
    FLAT("Flat Rate", "flat"),
    HOURLY("Hourly", "/hr"),
    ITEM("Per Item", "/item");

    companion object {
        fun fromRaw(raw: String): BillingUnit =
            entries.firstOrNull { it.name == raw } ?: FLAT
    }
}

enum class PayoutPlatform(val label: String) {
    VENMO("Venmo"),
    CASH_APP("Cash App"),
    PAYPAL("PayPal"),
    ZELLE("Zelle"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): PayoutPlatform =
            entries.firstOrNull { it.label == raw } ?: VENMO
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val payoutHandle: String = "",
    val payoutPlatform: String = PayoutPlatform.VENMO.label,
    val weeklyGoalCents: Long = 50000L,
    val defaultNote: String = "Thank you for supporting my work!",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Gig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val clientName: String = "",
    val category: String = GigCategory.OTHER.name,
    val amountCents: Long = 0L,
    val hoursWorked: Double = 0.0,
    val status: String = GigStatus.DRAFT.name,
    val notes: String = "",
    @ServerTimestamp val requestedAt: Timestamp? = null,
    @ServerTimestamp val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: GigCategory get() = GigCategory.fromRaw(category)
    val parsedStatus: GigStatus get() = GigStatus.fromRaw(status)
    val hourlyYieldCents: Long?
        get() = if (hoursWorked > 0.0) (amountCents / hoursWorked).toLong() else null
}

@Keep
@IgnoreExtraProperties
data class ServiceOffering(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = GigCategory.OTHER.name,
    val rateCents: Long = 0L,
    val billingUnit: String = BillingUnit.FLAT.name,
    val description: String = "",
    val estimatedMinutes: Long = 60L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: GigCategory get() = GigCategory.fromRaw(category)
    val parsedUnit: BillingUnit get() = BillingUnit.fromRaw(billingUnit)
}

fun formatCurrency(cents: Long): String {
    val format = NumberFormat.getCurrencyInstance(Locale.US)
    return format.format(cents / 100.0)
}

fun formatCompactCurrency(cents: Long): String {
    val dollars = cents / 100.0
    return if (cents % 100L == 0L) {
        "$${(cents / 100L)}"
    } else {
        String.format(Locale.US, "$%.2f", dollars)
    }
}

fun parseCurrencyToCents(input: String): Long? {
    val sanitized = input.trim().replace("$", "").replace(",", "")
    if (sanitized.isEmpty()) return null
    val parsed = sanitized.toDoubleOrNull() ?: return null
    val cents = Math.round(parsed * 100.0)
    return if (cents > 0L && cents <= 100_000_000L) cents else null
}

fun normalizeHandle(raw: String): String {
    return raw.trim().replace("\\s+".toRegex(), "")
}

fun buildVenmoProfileUrl(handle: String): String? {
    val clean = handle.trim().removePrefix("@").trim()
    if (clean.isEmpty() || !clean.matches(Regex("^[a-zA-Z0-9_\\-.]{2,40}$"))) return null
    return "https://venmo.com/u/$clean"
}

fun buildPaymentRequestText(gig: Gig, profile: UserProfile): String {
    val amount = formatCurrency(gig.amountCents)
    val handle = profile.payoutHandle.trim()
    val platform = profile.payoutPlatform.ifBlank { PayoutPlatform.VENMO.label }
    val sender = profile.displayName.trim()
    val lines = mutableListOf<String>()

    lines += "Hi ${gig.clientName.trim()},"
    lines += ""
    lines += "Payment request for: ${gig.title.trim()}"
    lines += "Amount due: $amount"
    if (gig.hoursWorked > 0.0) {
        val hoursLabel = if (gig.hoursWorked % 1.0 == 0.0) {
            "${gig.hoursWorked.toInt()} hr"
        } else {
            String.format(Locale.US, "%.1f hr", gig.hoursWorked)
        }
        lines += "Time logged: $hoursLabel"
    }
    if (gig.notes.isNotBlank()) {
        lines += "Details: ${gig.notes.trim()}"
    }
    lines += ""
    if (handle.isNotEmpty()) {
        val displayHandle = if (platform == "Venmo" || platform == "Cash App") {
            if (handle.startsWith("@") || handle.startsWith("$")) handle else if (platform == "Venmo") "@$handle" else "$$handle"
        } else {
            handle
        }
        lines += "You can send payment on $platform to: $displayHandle"
        if (platform == "Venmo") {
            buildVenmoProfileUrl(handle)?.let { url ->
                lines += "Profile link: $url"
            }
        }
    } else {
        lines += "Please let me know when you're ready to settle via $platform."
    }
    val closing = profile.defaultNote.trim()
    if (closing.isNotEmpty()) {
        lines += ""
        lines += closing
    }
    if (sender.isNotEmpty()) {
        lines += "— $sender"
    }
    return lines.joinToString("\n")
}
