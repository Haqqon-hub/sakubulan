package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class MonthPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "",
    val incomeTarget: Long = 0L,
    val savingsTarget: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BudgetCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "",
    val name: String = "",
    val allocatedAmount: Long = 0L,
    val iconKey: String = "other",
    val colorHex: String = "#0B5C53",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class TransactionType(val labelId: String) {
    EXPENSE("Pengeluaran"),
    INCOME("Pemasukan");

    companion object {
        fun fromRaw(raw: String?): TransactionType {
            return entries.firstOrNull { it.name == raw } ?: EXPENSE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class TransactionItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val title: String = "",
    val amount: Long = 0L,
    val categoryId: String = "",
    val categoryName: String = "",
    val dayOfMonth: Long = 1L,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val transactionType: TransactionType
        get() = TransactionType.fromRaw(type)
}
