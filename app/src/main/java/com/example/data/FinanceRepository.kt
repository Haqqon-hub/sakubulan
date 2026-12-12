package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun validateMonthKey(monthKey: String) {
        require(monthKey.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) {
            "Format bulan tidak valid."
        }
    }

    fun observeMonthPlan(userId: String, monthKey: String): Flow<MonthPlan?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        validateMonthKey(monthKey)
        val path = "users/$userId/month_plans/$monthKey"
        emitAll(
            db.collection("users").document(userId)
                .collection("month_plans").document(monthKey)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            MonthPlan::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeBudgetCategories(userId: String, monthKey: String): Flow<List<BudgetCategory>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        validateMonthKey(monthKey)
        val path = "users/$userId/budget_categories"
        emitAll(
            db.collection("users").document(userId)
                .collection("budget_categories")
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BudgetCategory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sortOrder }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String, monthKey: String): Flow<List<TransactionItem>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        validateMonthKey(monthKey)
        val path = "users/$userId/transactions"
        emitAll(
            db.collection("users").document(userId)
                .collection("transactions")
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TransactionItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<TransactionItem> { it.dayOfMonth }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun saveMonthPlan(
        monthKey: String,
        incomeTarget: Long,
        savingsTarget: Long,
        notes: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/month_plans/$monthKey"
        return try {
            val uid = requireUserId()
            validateMonthKey(monthKey)
            require(incomeTarget in 0L..1_000_000_000_000L) { "Target pemasukan tidak valid." }
            require(savingsTarget in 0L..1_000_000_000_000L) { "Target tabungan tidak valid." }
            val trimmedNotes = notes?.trim()?.take(300)

            val docRef = db.collection("users").document(uid)
                .collection("month_plans").document(monthKey)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "incomeTarget" to incomeTarget,
                    "savingsTarget" to savingsTarget,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (trimmedNotes != null) {
                    updatePayload["notes"] = trimmedNotes
                }
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "monthKey" to monthKey,
                    "incomeTarget" to incomeTarget,
                    "savingsTarget" to savingsTarget,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!trimmedNotes.isNullOrEmpty()) {
                    createPayload["notes"] = trimmedNotes
                }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveBudgetCategory(
        categoryId: String?,
        monthKey: String,
        name: String,
        allocatedAmount: Long,
        iconKey: String,
        colorHex: String,
        sortOrder: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budget_categories"
        return try {
            val uid = requireUserId()
            validateMonthKey(monthKey)
            val cleanName = name.trim()
            require(cleanName.length in 1..40) { "Nama kategori harus 1–40 karakter." }
            require(allocatedAmount in 0L..1_000_000_000_000L) { "Nominal anggaran tidak valid." }
            require(iconKey.length in 1..30) { "Ikon kategori tidak valid." }
            require(colorHex.matches(Regex("^#[0-9A-Fa-f]{6,8}$"))) { "Warna kategori tidak valid." }
            require(sortOrder in 0L..10_000L) { "Urutan tidak valid." }

            val colRef = db.collection("users").document(uid).collection("budget_categories")
            if (categoryId.isNullOrBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "monthKey" to monthKey,
                    "name" to cleanName,
                    "allocatedAmount" to allocatedAmount,
                    "iconKey" to iconKey,
                    "colorHex" to colorHex,
                    "sortOrder" to sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = colRef.document(categoryId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "allocatedAmount" to allocatedAmount,
                        "iconKey" to iconKey,
                        "colorHex" to colorHex,
                        "sortOrder" to sortOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (categoryId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteBudgetCategory(categoryId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budget_categories/$categoryId"
        return try {
            val uid = requireUserId()
            require(categoryId.isNotBlank()) { "ID kategori kosong." }
            val docRef = db.collection("users").document(uid)
                .collection("budget_categories").document(categoryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveTransaction(
        transactionId: String?,
        monthKey: String,
        type: TransactionType,
        title: String,
        amount: Long,
        categoryId: String,
        categoryName: String,
        dayOfMonth: Long,
        note: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            validateMonthKey(monthKey)
            val cleanTitle = title.trim()
            val cleanCategoryName = categoryName.trim().ifEmpty {
                if (type == TransactionType.INCOME) "Pemasukan" else "Lainnya"
            }.take(40)
            val cleanNote = note?.trim()?.take(200)
            require(cleanTitle.length in 1..80) { "Judul transaksi harus 1–80 karakter." }
            require(amount in 1L..1_000_000_000_000L) { "Nominal transaksi harus lebih dari 0." }
            require(dayOfMonth in 1L..31L) { "Tanggal harus antara 1 dan 31." }
            require(categoryId.length <= 128) { "ID kategori terlalu panjang." }

            val colRef = db.collection("users").document(uid).collection("transactions")
            if (transactionId.isNullOrBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "monthKey" to monthKey,
                    "type" to type.name,
                    "title" to cleanTitle,
                    "amount" to amount,
                    "categoryId" to categoryId,
                    "categoryName" to cleanCategoryName,
                    "dayOfMonth" to dayOfMonth,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!cleanNote.isNullOrEmpty()) {
                    payload["note"] = cleanNote
                }
                docRef.set(payload).await()
            } else {
                val docRef = colRef.document(transactionId)
                docPath = docRef.path
                val updatePayload = mutableMapOf<String, Any>(
                    "type" to type.name,
                    "title" to cleanTitle,
                    "amount" to amount,
                    "categoryId" to categoryId,
                    "categoryName" to cleanCategoryName,
                    "dayOfMonth" to dayOfMonth,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNote != null) {
                    updatePayload["note"] = cleanNote
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (transactionId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(transactionId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            require(transactionId.isNotBlank()) { "ID transaksi kosong." }
            val docRef = db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun applyStarterCategories(monthKey: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budget_categories"
        return try {
            val uid = requireUserId()
            validateMonthKey(monthKey)
            val colRef = db.collection("users").document(uid).collection("budget_categories")
            path = colRef.path

            val starters = listOf(
                Triple("Kebutuhan Pokok", 2_000_000L, "food" to "#0B5C53"),
                Triple("Tagihan & Rumah", 1_500_000L, "bills" to "#2E6F95"),
                Triple("Transportasi", 600_000L, "transport" to "#C88A2B"),
                Triple("Kesehatan", 400_000L, "health" to "#2A9D8F"),
                Triple("Hiburan & Jajan", 500_000L, "entertainment" to "#7B5EA7"),
                Triple("Lainnya", 300_000L, "other" to "#607D8B")
            )

            val batch = db.batch()
            starters.forEachIndexed { index, (name, amount, style) ->
                val docRef = colRef.document()
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "monthKey" to monthKey,
                        "name" to name,
                        "allocatedAmount" to amount,
                        "iconKey" to style.first,
                        "colorHex" to style.second,
                        "sortOrder" to index.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun copyCategoriesFromMonth(
        sourceMonthKey: String,
        targetMonthKey: String
    ): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budget_categories"
        return try {
            val uid = requireUserId()
            validateMonthKey(sourceMonthKey)
            validateMonthKey(targetMonthKey)
            val userDoc = db.collection("users").document(uid)
            val colRef = userDoc.collection("budget_categories")
            path = colRef.path

            val prevSnap = colRef.whereEqualTo("monthKey", sourceMonthKey).get().await()
            val prevCategories = prevSnap.toObjects(
                BudgetCategory::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.sortOrder }

            if (prevCategories.isEmpty()) {
                return Result.success(0)
            }

            val batch = db.batch()
            prevCategories.forEachIndexed { index, cat ->
                val newDoc = colRef.document()
                batch.set(
                    newDoc,
                    mapOf(
                        "userId" to uid,
                        "monthKey" to targetMonthKey,
                        "name" to cat.name.take(40),
                        "allocatedAmount" to cat.allocatedAmount.coerceAtLeast(0L),
                        "iconKey" to cat.iconKey.ifBlank { "other" }.take(30),
                        "colorHex" to if (cat.colorHex.matches(Regex("^#[0-9A-Fa-f]{6,8}$"))) cat.colorHex else "#0B5C53",
                        "sortOrder" to index.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Copy previous month plan targets if target month plan does not exist
            val targetPlanRef = userDoc.collection("month_plans").document(targetMonthKey)
            val targetPlanSnap = targetPlanRef.get().await()
            if (!targetPlanSnap.exists()) {
                val sourcePlanSnap = userDoc.collection("month_plans").document(sourceMonthKey).get().await()
                val sourcePlan = sourcePlanSnap.toObject(
                    MonthPlan::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (sourcePlan != null) {
                    batch.set(
                        targetPlanRef,
                        mapOf(
                            "userId" to uid,
                            "monthKey" to targetMonthKey,
                            "incomeTarget" to sourcePlan.incomeTarget,
                            "savingsTarget" to sourcePlan.savingsTarget,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(prevCategories.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
