package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BudgetCategory
import com.example.data.MonthPlan
import com.example.data.TransactionItem
import com.example.data.TransactionType
import com.example.util.CategoryCatalog
import com.example.util.MonthKeyHelper
import com.example.util.formatRupiah

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    monthKey: String,
    categories: List<BudgetCategory>,
    initialType: TransactionType,
    initialCategoryId: String,
    editingTransaction: TransactionItem?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        transactionId: String?,
        type: TransactionType,
        title: String,
        amount: Long,
        categoryId: String,
        categoryName: String,
        dayOfMonth: Long,
        note: String?
    ) -> Unit,
    onDelete: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(editingTransaction, initialType) {
        mutableStateOf(editingTransaction?.transactionType ?: initialType)
    }
    var title by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.title ?: "")
    }
    var amountDigits by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.amount?.toString() ?: "")
    }
    var selectedCategoryId by remember(editingTransaction, initialCategoryId, categories) {
        mutableStateOf(
            editingTransaction?.categoryId?.takeIf { id -> categories.any { it.id == id } }
                ?: initialCategoryId.takeIf { id -> categories.any { it.id == id } }
                ?: categories.firstOrNull()?.id.orEmpty()
        )
    }
    var incomeSource by remember(editingTransaction) {
        mutableStateOf(
            if (editingTransaction?.transactionType == TransactionType.INCOME) {
                editingTransaction.categoryName
            } else {
                "Gaji"
            }
        )
    }
    val maxDay = MonthKeyHelper.daysInMonth(monthKey).toLong()
    var dayOfMonth by remember(editingTransaction, monthKey) {
        mutableLongStateOf(
            (editingTransaction?.dayOfMonth ?: MonthKeyHelper.currentDayOfMonth()).coerceIn(1L, maxDay)
        )
    }
    var note by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.note ?: "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (editingTransaction == null) "Catat Transaksi" else "Ubah Transaksi",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (editingTransaction != null) {
                    IconButton(
                        onClick = { onDelete(editingTransaction.id) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus transaksi",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TransactionType.entries.forEachIndexed { index, itemType ->
                    SegmentedButton(
                        selected = type == itemType,
                        onClick = { type = itemType },
                        shape = SegmentedButtonDefaults.itemShape(index, TransactionType.entries.size)
                    ) {
                        Text(itemType.labelId)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = amountDigits,
                onValueChange = { input ->
                    amountDigits = input.filter { it.isDigit() }.take(12)
                    validationError = null
                },
                label = { Text("Nominal (Rp)") },
                prefix = { Text("Rp ") },
                supportingText = {
                    val parsed = amountDigits.toLongOrNull() ?: 0L
                    if (parsed > 0L) {
                        Text(formatRupiah(parsed))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transaction_amount_input")
            )

            val quickAmounts = if (type == TransactionType.EXPENSE) {
                listOf("25 rb" to 25_000L, "50 rb" to 50_000L, "100 rb" to 100_000L, "500 rb" to 500_000L)
            } else {
                listOf("500 rb" to 500_000L, "1 jt" to 1_000_000L, "5 jt" to 5_000_000L, "10 jt" to 10_000_000L)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                quickAmounts.forEach { (label, value) ->
                    SuggestionChip(
                        onClick = {
                            amountDigits = value.toString()
                            validationError = null
                        },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(80)
                    validationError = null
                },
                label = {
                    Text(if (type == TransactionType.EXPENSE) "Keterangan pengeluaran" else "Sumber pemasukan")
                },
                placeholder = {
                    Text(if (type == TransactionType.EXPENSE) "Misal: Makan siang, Listrik" else "Misal: Gaji bulanan, Bonus")
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transaction_title_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (type == TransactionType.EXPENSE) {
                Text(
                    text = "Kategori Anggaran",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (categories.isEmpty()) {
                    Text(
                        text = "Belum ada kategori anggaran. Transaksi akan dicatat sebagai Lainnya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = CategoryCatalog.iconFor(cat.iconKey),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Jenis Pemasukan",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                val sources = listOf("Gaji", "Usaha", "Freelance", "Bonus", "Lainnya")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    sources.forEach { src ->
                        FilterChip(
                            selected = incomeSource == src,
                            onClick = {
                                incomeSource = src
                                if (title.isBlank()) title = src
                            },
                            label = { Text(src) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tanggal",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { if (dayOfMonth > 1L) dayOfMonth -= 1L },
                        enabled = dayOfMonth > 1L
                    ) {
                        Text("-")
                    }
                    Text(
                        text = "$dayOfMonth ${MonthKeyHelper.formatMonthLabel(monthKey)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = { if (dayOfMonth < maxDay) dayOfMonth += 1L },
                        enabled = dayOfMonth < maxDay
                    ) {
                        Text("+")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("Catatan (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (validationError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val amount = amountDigits.toLongOrNull() ?: 0L
                    val cleanTitle = title.trim()
                    when {
                        amount <= 0L -> validationError = "Masukkan nominal lebih dari Rp 0."
                        cleanTitle.isEmpty() -> validationError = "Masukkan keterangan transaksi."
                        else -> {
                            val chosenCat = categories.firstOrNull { it.id == selectedCategoryId }
                            val finalCategoryId = if (type == TransactionType.EXPENSE) chosenCat?.id.orEmpty() else ""
                            val finalCategoryName = if (type == TransactionType.EXPENSE) {
                                chosenCat?.name ?: "Lainnya"
                            } else {
                                incomeSource.ifBlank { "Pemasukan" }
                            }
                            onSave(
                                editingTransaction?.id,
                                type,
                                cleanTitle,
                                amount,
                                finalCategoryId,
                                finalCategoryName,
                                dayOfMonth,
                                note.trim().takeIf { it.isNotEmpty() }
                            )
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_transaction_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan Transaksi")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorSheet(
    editingCategory: BudgetCategory?,
    defaultSortOrder: Long,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        categoryId: String?,
        name: String,
        allocatedAmount: Long,
        iconKey: String,
        colorHex: String,
        sortOrder: Long
    ) -> Unit,
    onDelete: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(editingCategory) { mutableStateOf(editingCategory?.name ?: "") }
    var amountDigits by remember(editingCategory) {
        mutableStateOf(editingCategory?.allocatedAmount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var iconKey by remember(editingCategory) { mutableStateOf(editingCategory?.iconKey ?: "food") }
    var colorHex by remember(editingCategory) { mutableStateOf(editingCategory?.colorHex ?: "#0B5C53") }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (editingCategory == null) "Tambah Kategori Anggaran" else "Ubah Kategori",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (editingCategory != null) {
                    IconButton(
                        onClick = { onDelete(editingCategory.id) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_category_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus kategori",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(40)
                    validationError = null
                },
                label = { Text("Nama kategori") },
                placeholder = { Text("Misal: Belanja Dapur, Transportasi") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_name_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = amountDigits,
                onValueChange = { input ->
                    amountDigits = input.filter { it.isDigit() }.take(12)
                    validationError = null
                },
                label = { Text("Batas anggaran bulanan (Rp)") },
                prefix = { Text("Rp ") },
                supportingText = {
                    val parsed = amountDigits.toLongOrNull() ?: 0L
                    if (parsed > 0L) Text(formatRupiah(parsed))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_amount_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("500 rb" to 500_000L, "1 jt" to 1_000_000L, "2 jt" to 2_000_000L, "3 jt" to 3_000_000L).forEach { (label, value) ->
                    SuggestionChip(
                        onClick = { amountDigits = value.toString() },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Pilih Ikon",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CategoryCatalog.options.forEach { opt ->
                    val selected = iconKey == opt.iconKey
                    FilterChip(
                        selected = selected,
                        onClick = {
                            iconKey = opt.iconKey
                            if (editingCategory == null) {
                                colorHex = opt.defaultColorHex
                            }
                        },
                        label = { Text(opt.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Warna Aksen",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CategoryCatalog.colorSwatches.forEach { hex ->
                    val swatchColor = CategoryCatalog.parseColor(hex)
                    val selected = colorHex.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .then(
                                if (selected) {
                                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (validationError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    val cleanName = name.trim()
                    val amount = amountDigits.toLongOrNull() ?: 0L
                    if (cleanName.isEmpty()) {
                        validationError = "Nama kategori tidak boleh kosong."
                    } else {
                        onSave(
                            editingCategory?.id,
                            cleanName,
                            amount,
                            iconKey,
                            colorHex,
                            editingCategory?.sortOrder ?: defaultSortOrder
                        )
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_category_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan Kategori")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthPlanEditorSheet(
    monthKey: String,
    currentPlan: MonthPlan?,
    totalAllocatedCategories: Long,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (incomeTarget: Long, savingsTarget: Long, notes: String?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var incomeDigits by remember(currentPlan) {
        mutableStateOf(currentPlan?.incomeTarget?.takeIf { it > 0L }?.toString() ?: "")
    }
    var savingsDigits by remember(currentPlan) {
        mutableStateOf(currentPlan?.savingsTarget?.takeIf { it > 0L }?.toString() ?: "")
    }
    var notes by remember(currentPlan) {
        mutableStateOf(currentPlan?.notes ?: "")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Target ${MonthKeyHelper.formatMonthLabel(monthKey)}",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Tetapkan perkiraan pemasukan dan target tabungan agar alokasi kategori lebih terarah.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = incomeDigits,
                onValueChange = { incomeDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                label = { Text("Perkiraan pemasukan bulanan (Rp)") },
                prefix = { Text("Rp ") },
                supportingText = {
                    val parsed = incomeDigits.toLongOrNull() ?: 0L
                    if (parsed > 0L) Text(formatRupiah(parsed))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plan_income_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = savingsDigits,
                onValueChange = { savingsDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                label = { Text("Target tabungan bulan ini (Rp)") },
                prefix = { Text("Rp ") },
                supportingText = {
                    val parsed = savingsDigits.toLongOrNull() ?: 0L
                    if (parsed > 0L) Text(formatRupiah(parsed))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plan_savings_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(300) },
                label = { Text("Catatan rencana bulan ini (opsional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            val incVal = incomeDigits.toLongOrNull() ?: 0L
            val savVal = savingsDigits.toLongOrNull() ?: 0L
            if (incVal > 0L) {
                val leftover = incVal - savVal - totalAllocatedCategories
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (leftover >= 0L) {
                        "Setelah tabungan & kategori (${formatRupiah(totalAllocatedCategories)}), tersisa ${formatRupiah(leftover)} belum dialokasikan."
                    } else {
                        "Total alokasi + tabungan melebihi target pemasukan sebesar ${formatRupiah(-leftover)}."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (leftover >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    onSave(
                        incomeDigits.toLongOrNull() ?: 0L,
                        savingsDigits.toLongOrNull() ?: 0L,
                        notes.trim()
                    )
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_plan_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan Target")
            }
        }
    }
}
