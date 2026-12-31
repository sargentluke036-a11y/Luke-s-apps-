package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GigRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireOwnerUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")
        check(uid == expectedUserId) { "Signed-in account changed. Please try again." }
        return uid
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeGigs(userId: String): Flow<List<Gig>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/gigs"
        emitAll(
            db.collection("users").document(userId).collection("gigs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Gig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeServices(userId: String): Flow<List<ServiceOffering>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/services"
        emitAll(
            db.collection("users").document(userId).collection("services")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ServiceOffering::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProfile(
        userId: String,
        displayName: String,
        payoutHandle: String,
        payoutPlatform: PayoutPlatform,
        weeklyGoalCents: Long,
        defaultNote: String,
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanName = displayName.trim().take(60)
            val cleanHandle = normalizeHandle(payoutHandle).take(40)
            val cleanNote = defaultNote.trim().take(200)
            require(weeklyGoalCents in 100L..100_000_000L) {
                "Weekly goal must be between $1 and $1,000,000."
            }
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "payoutHandle" to cleanHandle,
                        "payoutPlatform" to payoutPlatform.label,
                        "weeklyGoalCents" to weeklyGoalCents,
                        "defaultNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "payoutHandle" to cleanHandle,
                        "payoutPlatform" to payoutPlatform.label,
                        "weeklyGoalCents" to weeklyGoalCents,
                        "defaultNote" to cleanNote,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createGig(
        userId: String,
        title: String,
        clientName: String,
        category: GigCategory,
        amountCents: Long,
        hoursWorked: Double,
        notes: String,
        markRequestedImmediately: Boolean = false,
    ): Result<String> {
        var docPath = "users/$userId/gigs"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanTitle = title.trim()
            val cleanClient = clientName.trim()
            val cleanNotes = notes.trim()
            require(cleanTitle.length in 1..80) { "Enter a job title (1–80 characters)." }
            require(cleanClient.length in 1..60) { "Enter a client name (1–60 characters)." }
            require(amountCents in 1L..100_000_000L) { "Enter a valid amount greater than $0." }
            require(hoursWorked in 0.0..500.0) { "Hours worked must be between 0 and 500." }
            require(cleanNotes.length <= 400) { "Notes must be 400 characters or fewer." }

            val docRef = db.collection("users").document(uid).collection("gigs").document()
            docPath = docRef.path
            val status = if (markRequestedImmediately) GigStatus.REQUESTED.name else GigStatus.DRAFT.name
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "clientName" to cleanClient,
                "category" to category.name,
                "amountCents" to amountCents,
                "hoursWorked" to hoursWorked,
                "status" to status,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (markRequestedImmediately) {
                payload["requestedAt"] = FieldValue.serverTimestamp()
            }
            @Suppress("UNCHECKED_CAST")
            val filtered = payload.filterValues { it != null } as Map<String, Any>
            docRef.set(filtered).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateGigDetails(
        userId: String,
        gigId: String,
        title: String,
        clientName: String,
        category: GigCategory,
        amountCents: Long,
        hoursWorked: Double,
        notes: String,
    ): Result<Unit> {
        val docPath = "users/$userId/gigs/$gigId"
        return try {
            val uid = requireOwnerUid(userId)
            require(gigId.isNotBlank()) { "Missing gig ID." }
            val cleanTitle = title.trim()
            val cleanClient = clientName.trim()
            val cleanNotes = notes.trim()
            require(cleanTitle.length in 1..80) { "Enter a job title (1–80 characters)." }
            require(cleanClient.length in 1..60) { "Enter a client name (1–60 characters)." }
            require(amountCents in 1L..100_000_000L) { "Enter a valid amount greater than $0." }
            require(hoursWorked in 0.0..500.0) { "Hours worked must be between 0 and 500." }
            require(cleanNotes.length <= 400) { "Notes must be 400 characters or fewer." }

            db.collection("users").document(uid).collection("gigs").document(gigId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "clientName" to cleanClient,
                        "category" to category.name,
                        "amountCents" to amountCents,
                        "hoursWorked" to hoursWorked,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markGigRequested(userId: String, gigId: String): Result<Unit> {
        val docPath = "users/$userId/gigs/$gigId"
        return try {
            val uid = requireOwnerUid(userId)
            require(gigId.isNotBlank()) { "Missing gig ID." }
            db.collection("users").document(uid).collection("gigs").document(gigId)
                .update(
                    mapOf(
                        "status" to GigStatus.REQUESTED.name,
                        "requestedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markGigPaid(userId: String, gigId: String): Result<Unit> {
        val docPath = "users/$userId/gigs/$gigId"
        return try {
            val uid = requireOwnerUid(userId)
            require(gigId.isNotBlank()) { "Missing gig ID." }
            db.collection("users").document(uid).collection("gigs").document(gigId)
                .update(
                    mapOf(
                        "status" to GigStatus.PAID.name,
                        "paidAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGig(userId: String, gigId: String): Result<Unit> {
        val docPath = "users/$userId/gigs/$gigId"
        return try {
            val uid = requireOwnerUid(userId)
            require(gigId.isNotBlank()) { "Missing gig ID." }
            db.collection("users").document(uid).collection("gigs").document(gigId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createService(
        userId: String,
        title: String,
        category: GigCategory,
        rateCents: Long,
        billingUnit: BillingUnit,
        description: String,
        estimatedMinutes: Long,
    ): Result<String> {
        var docPath = "users/$userId/services"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            require(cleanTitle.length in 1..60) { "Enter a service name (1–60 characters)." }
            require(rateCents in 100L..100_000_000L) { "Rate must be between $1 and $1,000,000." }
            require(cleanDesc.length <= 240) { "Description must be 240 characters or fewer." }
            require(estimatedMinutes in 5L..1440L) { "Estimated time must be between 5 and 1440 minutes." }

            val docRef = db.collection("users").document(uid).collection("services").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "category" to category.name,
                    "rateCents" to rateCents,
                    "billingUnit" to billingUnit.name,
                    "description" to cleanDesc,
                    "estimatedMinutes" to estimatedMinutes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateService(
        userId: String,
        serviceId: String,
        title: String,
        category: GigCategory,
        rateCents: Long,
        billingUnit: BillingUnit,
        description: String,
        estimatedMinutes: Long,
    ): Result<Unit> {
        val docPath = "users/$userId/services/$serviceId"
        return try {
            val uid = requireOwnerUid(userId)
            require(serviceId.isNotBlank()) { "Missing service ID." }
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            require(cleanTitle.length in 1..60) { "Enter a service name (1–60 characters)." }
            require(rateCents in 100L..100_000_000L) { "Rate must be between $1 and $1,000,000." }
            require(cleanDesc.length <= 240) { "Description must be 240 characters or fewer." }
            require(estimatedMinutes in 5L..1440L) { "Estimated time must be between 5 and 1440 minutes." }

            db.collection("users").document(uid).collection("services").document(serviceId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "category" to category.name,
                        "rateCents" to rateCents,
                        "billingUnit" to billingUnit.name,
                        "description" to cleanDesc,
                        "estimatedMinutes" to estimatedMinutes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteService(userId: String, serviceId: String): Result<Unit> {
        val docPath = "users/$userId/services/$serviceId"
        return try {
            val uid = requireOwnerUid(userId)
            require(serviceId.isNotBlank()) { "Missing service ID." }
            db.collection("users").document(uid).collection("services").document(serviceId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addStarterServices(userId: String): Result<Unit> {
        val colPath = "users/$userId/services"
        return try {
            val uid = requireOwnerUid(userId)
            val batch = db.batch()
            val colRef = db.collection("users").document(uid).collection("services")
            val starters = listOf(
                Triple("Lawn Mowing & Edging", GigCategory.YARD_WORK, 5000L to BillingUnit.FLAT),
                Triple("Furniture Assembly", GigCategory.HANDYMAN, 6500L to BillingUnit.FLAT),
                Triple("Local Errand / Pickup", GigCategory.ERRANDS, 3000L to BillingUnit.FLAT),
                Triple("1-on-1 Tutoring", GigCategory.TUTORING, 3500L to BillingUnit.HOURLY),
                Triple("Resume & Profile Polish", GigCategory.FREELANCE, 4500L to BillingUnit.FLAT),
            )
            starters.forEach { (title, cat, rateAndUnit) ->
                val docRef = colRef.document()
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "category" to cat.name,
                        "rateCents" to rateAndUnit.first,
                        "billingUnit" to rateAndUnit.second.name,
                        "description" to "Customizable template — tap Edit to adjust your rate.",
                        "estimatedMinutes" to if (rateAndUnit.second == BillingUnit.HOURLY) 60L else 90L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }
}
