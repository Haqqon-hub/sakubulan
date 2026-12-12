package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BudgetCategory
import com.example.data.FinanceRepository
import com.example.data.MonthPlan
import com.example.data.TransactionItem
import com.example.data.TransactionType
import com.example.util.MonthKeyHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PlannerTab {
    OVERVIEW,
    BUDGET,
    TRANSACTIONS
}

enum class TransactionFilter(val label: String) {
    ALL("Semua"),
    EXPENSE("Pengeluaran"),
    INCOME("Pemasukan")
}

data class CategoryProgress(
    val category: BudgetCategory,
    val spent: Long,
    val remaining: Long,
    val ratio: Float,
    val isOverBudget: Boolean
)

data class MonthlyDashboardData(
    val monthKey: String,
    val monthPlan: MonthPlan?,
    val categories: List<BudgetCategory>,
    val transactions: List<TransactionItem>,
    val totalIncome: Long,
    val incomeTarget: Long,
    val referenceIncome: Long,
    val totalExpense: Long,
    val totalAllocated: Long,
    val savingsTarget: Long,
    val remainingCash: Long,
    val unallocatedIncome: Long,
    val categoryProgress: List<CategoryProgress>,
    val uncategorizedExpense: Long
)

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(
    private val repository: FinanceRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedMonthKey = MutableStateFlow(MonthKeyHelper.currentMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val dashboardState: StateFlow<UiState<MonthlyDashboardData>> = _selectedMonthKey
        .flatMapLatest { monthKey ->
            combine(
                repository.observeMonthPlan(currentUserId, monthKey),
                repository.observeBudgetCategories(currentUserId, monthKey),
                repository.observeTransactions(currentUserId, monthKey)
            ) { plan, categories, transactions ->
                buildDashboardData(monthKey, plan, categories, transactions)
            }
                .map<MonthlyDashboardData, UiState<MonthlyDashboardData>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing monthly dashboard", rootError)
                    emit(
                        UiState.Error(
                            rootError.localizedMessage
                                ?: "Gagal memuat data keuangan bulanan."
                        )
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun buildDashboardData(
        monthKey: String,
        plan: MonthPlan?,
        categories: List<BudgetCategory>,
        transactions: List<TransactionItem>
    ): MonthlyDashboardData {
        val totalIncome = transactions
            .filter { it.transactionType == TransactionType.INCOME }
            .sumOf { it.amount }
        val expenses = transactions.filter { it.transactionType == TransactionType.EXPENSE }
        val totalExpense = expenses.sumOf { it.amount }
        val incomeTarget = plan?.incomeTarget ?: 0L
        val savingsTarget = plan?.savingsTarget ?: 0L
        val referenceIncome = if (totalIncome > 0L) totalIncome else incomeTarget
        val totalAllocated = categories.sumOf { it.allocatedAmount }

        val spentByCategory = expenses.groupBy { it.categoryId }.mapValues { (_, list) ->
            list.sumOf { it.amount }
        }
        val activeCategoryIds = categories.map { it.id }.toSet()
        val uncategorizedExpense = expenses
            .filter { it.categoryId.isBlank() || it.categoryId !in activeCategoryIds }
            .sumOf { it.amount }

        val progress = categories.map { cat ->
            val spent = spentByCategory[cat.id] ?: 0L
            val remaining = cat.allocatedAmount - spent
            val ratio = if (cat.allocatedAmount > 0L) {
                (spent.toFloat() / cat.allocatedAmount.toFloat()).coerceAtLeast(0f)
            } else if (spent > 0L) {
                1f
            } else {
                0f
            }
            CategoryProgress(
                category = cat,
                spent = spent,
                remaining = remaining,
                ratio = ratio,
                isOverBudget = cat.allocatedAmount in 1L until spent
            )
        }

        return MonthlyDashboardData(
            monthKey = monthKey,
            monthPlan = plan,
            categories = categories,
            transactions = transactions,
            totalIncome = totalIncome,
            incomeTarget = incomeTarget,
            referenceIncome = referenceIncome,
            totalExpense = totalExpense,
            totalAllocated = totalAllocated,
            savingsTarget = savingsTarget,
            remainingCash = referenceIncome - totalExpense,
            unallocatedIncome = referenceIncome - totalAllocated - savingsTarget,
            categoryProgress = progress,
            uncategorizedExpense = uncategorizedExpense
        )
    }

    fun selectPreviousMonth() {
        _selectedMonthKey.value = MonthKeyHelper.shiftMonthKey(_selectedMonthKey.value, -1)
    }

    fun selectNextMonth() {
        _selectedMonthKey.value = MonthKeyHelper.shiftMonthKey(_selectedMonthKey.value, 1)
    }

    fun saveMonthPlan(
        incomeTarget: Long,
        savingsTarget: Long,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        val monthKey = _selectedMonthKey.value
        runMutation(onDone = onDone, successMessage = "Target bulan ${MonthKeyHelper.formatMonthLabel(monthKey)} disimpan.") {
            repository.saveMonthPlan(monthKey, incomeTarget, savingsTarget, notes)
        }
    }

    fun saveBudgetCategory(
        categoryId: String?,
        name: String,
        allocatedAmount: Long,
        iconKey: String,
        colorHex: String,
        sortOrder: Long,
        onDone: () -> Unit = {}
    ) {
        val monthKey = _selectedMonthKey.value
        val msg = if (categoryId.isNullOrBlank()) "Kategori ditambahkan." else "Kategori diperbarui."
        runMutation(onDone = onDone, successMessage = msg) {
            repository.saveBudgetCategory(
                categoryId = categoryId,
                monthKey = monthKey,
                name = name,
                allocatedAmount = allocatedAmount,
                iconKey = iconKey,
                colorHex = colorHex,
                sortOrder = sortOrder
            )
        }
    }

    fun deleteBudgetCategory(categoryId: String, onDone: () -> Unit = {}) {
        runMutation(onDone = onDone, successMessage = "Kategori dihapus.") {
            repository.deleteBudgetCategory(categoryId)
        }
    }

    fun saveTransaction(
        transactionId: String?,
        type: TransactionType,
        title: String,
        amount: Long,
        categoryId: String,
        categoryName: String,
        dayOfMonth: Long,
        note: String?,
        onDone: () -> Unit = {}
    ) {
        val monthKey = _selectedMonthKey.value
        val msg = if (transactionId.isNullOrBlank()) {
            "${type.labelId} dicatat."
        } else {
            "Transaksi diperbarui."
        }
        runMutation(onDone = onDone, successMessage = msg) {
            repository.saveTransaction(
                transactionId = transactionId,
                monthKey = monthKey,
                type = type,
                title = title,
                amount = amount,
                categoryId = categoryId,
                categoryName = categoryName,
                dayOfMonth = dayOfMonth,
                note = note
            )
        }
    }

    fun deleteTransaction(transactionId: String, onDone: () -> Unit = {}) {
        runMutation(onDone = onDone, successMessage = "Transaksi dihapus.") {
            repository.deleteTransaction(transactionId)
        }
    }

    fun applyStarterCategories() {
        val monthKey = _selectedMonthKey.value
        runMutation(successMessage = "Template anggaran dasar diterapkan.") {
            repository.applyStarterCategories(monthKey)
        }
    }

    fun copyFromPreviousMonth() {
        val targetMonth = _selectedMonthKey.value
        val sourceMonth = MonthKeyHelper.shiftMonthKey(targetMonth, -1)
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.copyCategoriesFromMonth(sourceMonth, targetMonth)
            _isSaving.value = false
            result.fold(
                onSuccess = { count ->
                    if (count == 0) {
                        _snackbarEvents.emit("Belum ada anggaran di bulan ${MonthKeyHelper.formatMonthLabel(sourceMonth)}.")
                    } else {
                        _snackbarEvents.emit("$count kategori disalin dari ${MonthKeyHelper.formatMonthLabel(sourceMonth)}.")
                    }
                },
                onFailure = { error ->
                    _snackbarEvents.emit(error.localizedMessage ?: "Gagal menyalin anggaran.")
                }
            )
        }
    }

    private fun runMutation(
        onDone: () -> Unit = {},
        successMessage: String,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = block()
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.emit(successMessage)
                    onDone()
                },
                onFailure = { error ->
                    _snackbarEvents.emit(error.localizedMessage ?: "Terjadi kesalahan saat menyimpan.")
                }
            )
        }
    }

    private companion object {
        const val TAG = "FinanceViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
