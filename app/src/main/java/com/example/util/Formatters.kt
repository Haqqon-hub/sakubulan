package com.example.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

private val IndonesianLocale: Locale = Locale.forLanguageTag("id-ID")

fun formatRupiah(amount: Long, showPlusForPositive: Boolean = false): String {
    val formatter = NumberFormat.getNumberInstance(IndonesianLocale)
    val formatted = formatter.format(abs(amount))
    return when {
        amount < 0L -> "-Rp $formatted"
        amount > 0L && showPlusForPositive -> "+Rp $formatted"
        else -> "Rp $formatted"
    }
}

fun formatCompactRupiah(amount: Long): String {
    val absVal = abs(amount)
    val prefix = if (amount < 0L) "-Rp " else "Rp "
    return when {
        absVal >= 1_000_000_000L -> String.format(IndonesianLocale, "%s%.1f M", prefix, absVal / 1_000_000_000.0)
        absVal >= 1_000_000L -> String.format(IndonesianLocale, "%s%.1f jt", prefix, absVal / 1_000_000.0)
        absVal >= 1_000L -> String.format(IndonesianLocale, "%s%.0f rb", prefix, absVal / 1_000.0)
        else -> "$prefix$absVal"
    }
}

fun formatNumberInput(digits: String): String {
    val clean = digits.filter { it.isDigit() }.toLongOrNull() ?: return ""
    return NumberFormat.getNumberInstance(IndonesianLocale).format(clean)
}

object MonthKeyHelper {
    private val monthNamesId = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    fun currentMonthKey(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun currentDayOfMonth(): Long {
        return Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toLong()
    }

    fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
        val (year, month) = parse(monthKey)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(
            Locale.US,
            "%04d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1
        )
    }

    fun formatMonthLabel(monthKey: String): String {
        val (year, month) = parse(monthKey)
        val name = monthNamesId.getOrElse(month - 1) { "Bulan" }
        return "$name $year"
    }

    fun formatShortMonthName(monthKey: String): String {
        val (_, month) = parse(monthKey)
        return monthNamesId.getOrElse(month - 1) { "" }.take(3)
    }

    fun daysInMonth(monthKey: String): Int {
        val (year, month) = parse(monthKey)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    private fun parse(monthKey: String): Pair<Int, Int> {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        return year to month
    }
}

data class CategoryVisualOption(
    val iconKey: String,
    val label: String,
    val icon: ImageVector,
    val defaultColorHex: String
)

object CategoryCatalog {
    val options: List<CategoryVisualOption> = listOf(
        CategoryVisualOption("food", "Makan", Icons.Rounded.Restaurant, "#0B5C53"),
        CategoryVisualOption("bills", "Tagihan", Icons.Rounded.ReceiptLong, "#2E6F95"),
        CategoryVisualOption("transport", "Transport", Icons.Rounded.DirectionsCar, "#C88A2B"),
        CategoryVisualOption("home", "Rumah", Icons.Rounded.Home, "#3D7A5A"),
        CategoryVisualOption("shopping", "Belanja", Icons.Rounded.ShoppingBag, "#B55D4C"),
        CategoryVisualOption("health", "Kesehatan", Icons.Rounded.Favorite, "#2A9D8F"),
        CategoryVisualOption("entertainment", "Hiburan", Icons.Rounded.ConfirmationNumber, "#7B5EA7"),
        CategoryVisualOption("education", "Edukasi", Icons.Rounded.School, "#3E6B89"),
        CategoryVisualOption("savings", "Tabungan", Icons.Rounded.Savings, "#0F7B5F"),
        CategoryVisualOption("other", "Lainnya", Icons.Rounded.Category, "#607D8B")
    )

    val colorSwatches: List<String> = listOf(
        "#0B5C53",
        "#2E6F95",
        "#C88A2B",
        "#2A9D8F",
        "#B55D4C",
        "#7B5EA7",
        "#3D7A5A",
        "#607D8B"
    )

    fun iconFor(key: String): ImageVector {
        return when (key) {
            "income" -> Icons.Rounded.AccountBalanceWallet
            else -> options.firstOrNull { it.iconKey == key }?.icon ?: Icons.Rounded.Category
        }
    }

    fun parseColor(hex: String, fallback: Color = Color(0xFF0B5C53)): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: Exception) {
            fallback
        }
    }
}
