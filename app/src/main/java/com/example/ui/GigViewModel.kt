package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BillingUnit
import com.example.data.Gig
import com.example.data.GigCategory
import com.example.data.GigRepository
import com.example.data.GigStatus
import com.example.data.PayoutPlatform
import com.example.data.ServiceOffering
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.userFriendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GigViewModel(
    private val repository: GigRepository,
    val currentUserId: String,
    initialDisplayName: String,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile>> { profile ->
            UiState.Success(
                profile ?: UserProfile(
                    userId = currentUserId,
                    displayName = initialDisplayName.take(60),
                    payoutHandle = "",
                    payoutPlatform = PayoutPlatform.VENMO.label,
                    weeklyGoalCents = 50000L,
                    defaultNote = "Thank you for supporting my work!",
                )
            )
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing profile", fsError ?: error)
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Could not load payout settings.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val gigsState: StateFlow<UiState<List<Gig>>> = repository.observeGigs(currentUserId)
        .map<List<Gig>, UiState<List<Gig>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing gigs", fsError ?: error)
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Could not load gigs.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val servicesState: StateFlow<UiState<List<ServiceOffering>>> = repository.observeServices(currentUserId)
        .map<List<ServiceOffering>, UiState<List<ServiceOffering>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing services", fsError ?: error)
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Could not load services.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    fun saveProfile(
        displayName: String,
        payoutHandle: String,
        payoutPlatform: PayoutPlatform,
        weeklyGoalCents: Long,
        defaultNote: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProfile(
                userId = currentUserId,
                displayName = displayName,
                payoutHandle = payoutHandle,
                payoutPlatform = payoutPlatform,
                weeklyGoalCents = weeklyGoalCents,
                defaultNote = defaultNote,
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Payout settings saved")
                    onComplete(true)
                },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not save settings."))
                    onComplete(false)
                }
            )
        }
    }

    fun createGig(
        title: String,
        clientName: String,
        category: GigCategory,
        amountCents: Long,
        hoursWorked: Double,
        notes: String,
        markRequestedImmediately: Boolean,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createGig(
                userId = currentUserId,
                title = title,
                clientName = clientName,
                category = category,
                amountCents = amountCents,
                hoursWorked = hoursWorked,
                notes = notes,
                markRequestedImmediately = markRequestedImmediately,
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit(if (markRequestedImmediately) "Gig logged & marked requested" else "Gig added to ledger")
                    onComplete(true)
                },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not add gig."))
                    onComplete(false)
                }
            )
        }
    }

    fun updateGigDetails(
        gigId: String,
        title: String,
        clientName: String,
        category: GigCategory,
        amountCents: Long,
        hoursWorked: Double,
        notes: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateGigDetails(
                userId = currentUserId,
                gigId = gigId,
                title = title,
                clientName = clientName,
                category = category,
                amountCents = amountCents,
                hoursWorked = hoursWorked,
                notes = notes,
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Gig updated")
                    onComplete(true)
                },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not update gig."))
                    onComplete(false)
                }
            )
        }
    }

    fun markGigRequested(gig: Gig) {
        if (gig.parsedStatus != GigStatus.DRAFT) return
        viewModelScope.launch {
            val result = repository.markGigRequested(currentUserId, gig.id)
            result.fold(
                onSuccess = { _events.tryEmit("Marked as Requested") },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not update status."))
                }
            )
        }
    }

    fun markGigPaid(gig: Gig, onComplete: (Boolean) -> Unit = {}) {
        if (gig.parsedStatus == GigStatus.PAID) return
        viewModelScope.launch {
            val result = repository.markGigPaid(currentUserId, gig.id)
            result.fold(
                onSuccess = {
                    _events.tryEmit("Marked as Paid — locked in ledger")
                    onComplete(true)
                },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not mark gig paid."))
                    onComplete(false)
                }
            )
        }
    }

    fun deleteGig(gig: Gig) {
        viewModelScope.launch {
            val result = repository.deleteGig(currentUserId, gig.id)
            result.fold(
                onSuccess = { _events.tryEmit("Gig deleted") },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not delete gig."))
                }
            )
        }
    }

    fun createService(
        title: String,
        category: GigCategory,
        rateCents: Long,
        billingUnit: BillingUnit,
        description: String,
        estimatedMinutes: Long,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createService(
                userId = currentUserId,
                title = title,
                category = category,
                rateCents = rateCents,
                billingUnit = billingUnit,
                description = description,
                estimatedMinutes = estimatedMinutes,
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Service added")
                    onComplete(true)
                },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not add service."))
                    onComplete(false)
                }
            )
        }
    }

    fun updateService(
        serviceId: String,
        title: String,
        category: GigCategory,
        rateCents: Long,
        billingUnit: BillingUnit,
        description: String,
        estimatedMinutes: Long,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateService(
                userId = currentUserId,
                serviceId = serviceId,
                title = title,
                category = category,
                rateCents = rateCents,
                billingUnit = billingUnit,
                description = description,
                estimatedMinutes = estimatedMinutes,
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Service updated")
                    onComplete(true)
                },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not update service."))
                    onComplete(false)
                }
            )
        }
    }

    fun deleteService(service: ServiceOffering) {
        viewModelScope.launch {
            val result = repository.deleteService(currentUserId, service.id)
            result.fold(
                onSuccess = { _events.tryEmit("Service removed") },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not remove service."))
                }
            )
        }
    }

    fun addStarterServices() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addStarterServices(currentUserId)
            _isBusy.value = false
            result.fold(
                onSuccess = { _events.tryEmit("Starter service menu added") },
                onFailure = { error ->
                    _events.tryEmit(userFriendlyFirestoreMessage(error, "Could not add starter services."))
                }
            )
        }
    }

    private companion object {
        const val TAG = "GigViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
