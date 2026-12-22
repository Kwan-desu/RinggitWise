package com.ringgitwise.app.data

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class Transaction(
    val id: String = newId("tx"),
    val date: String, // YYYY-MM-DD
    val time: String = "",
    val title: String,
    val amount: Double,
    val type: String = "debit", // "debit" (expense), "credit" (money in) or "transfer" (own-wallet top up)
    val category: String = "Mamak & Dining",
    val method: String = "DuitNow QR",
    val note: String = "",
    val isHelpBuy: Boolean = false, // True if bought on behalf of someone else
    val claimRecipient: String = "", // Recipient / Friend's name (e.g. "Ah Ming", "Sarah")
    val isSettled: Boolean = false, // false = Pending Claim / Unpaid, true = Settled
    val sourceId: String = "", // PaymentSource id when the entry was captured from a notification
    val sourceText: String = "", // Original notification text, shown on the receipt. Never sent to Gemini
    val shares: List<SplitShare> = emptyList() // What friends owe when the payment was split with them
) {
    val isClaim: Boolean get() = isHelpBuy || category.contains("Tolong Beli", ignoreCase = true)
    val isIncome: Boolean get() = type == "credit"
    val isTransfer: Boolean get() = type == "transfer"

    /**
     * The one rule for what counts towards spending, used by every screen, the widget and exports.
     * Money in and own-wallet top ups never count. A claim counts until the friend pays it back.
     * Of a split payment only the user's own share ever counts, see [spent].
     */
    val countsAsSpend: Boolean get() = spent > 0

    /** The part of [amount] that is the user's own spending. Totals add this up, never [amount]. */
    val spent: Double
        get() = when {
            isIncome || isTransfer || (isClaim && isSettled) -> 0.0
            isSplit -> Split.yours(amount, shares).coerceAtLeast(0.0)
            else -> amount.coerceAtLeast(0.0)
        }
}

data class Category(
    val id: String,
    val name: String,
    val color: Color,
    val colorHex: String,
    val iconKey: String = "",
    val isCustom: Boolean = false
)

@Serializable
data class CustomCategory(
    val id: String = newId("cat"),
    val name: String,
    val colorHex: String = "#10B981",
    val iconKey: String = "tag"
) {
    fun toCategory(): Category {
        val parsedColor = try {
            Color(android.graphics.Color.parseColor(colorHex))
        } catch (_: Exception) {
            Color(0xFF10B981)
        }
        return Category(
            id = id,
            name = name,
            color = parsedColor,
            colorHex = colorHex,
            iconKey = iconKey,
            isCustom = true
        )
    }
}

val CATEGORY_COLORS = listOf(
    "#10B981", "#38BDF8", "#A856EA", "#F59E0B",
    "#F43F5E", "#EC4899", "#06B6D4", "#84CC16",
    "#F97316", "#6366F1", "#14B8A6", "#EAB308"
)

val CATEGORY_ICON_KEYS = listOf(
    "tag", "restaurant", "cafe", "fastfood",
    "groceries", "shopping", "car", "fuel",
    "flight", "home", "bills", "health",
    "fitness", "gaming", "movie", "school",
    "work", "pets", "gift", "beauty",
    "tech", "savings", "charity", "payments"
)

object CategoryRegistry {
    @Volatile
    var customCategories: List<CustomCategory> = emptyList()

    fun allCategories(custom: List<CustomCategory> = customCategories): List<Category> {
        val customMapped = custom.map { it.toCategory() }
        val defaultFiltered = DEFAULT_CATEGORIES.filter { def ->
            customMapped.none { it.name.equals(def.name, ignoreCase = true) }
        }
        return customMapped + defaultFiltered
    }

    fun findCategory(name: String, custom: List<CustomCategory> = customCategories): Category? {
        val trimmed = name.trim()
        custom.find { it.name.equals(trimmed, ignoreCase = true) }?.let { return it.toCategory() }
        DEFAULT_CATEGORIES.find { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
        return null
    }

    fun resolveColor(name: String, custom: List<CustomCategory> = customCategories): Color {
        findCategory(name, custom)?.let { return it.color }
        val palette = CATEGORY_COLORS.mapNotNull {
            try { Color(android.graphics.Color.parseColor(it)) } catch (_: Exception) { null }
        }
        if (palette.isEmpty()) return Color(0xFF10B981)
        val idx = (name.trim().lowercase().hashCode() and 0x7FFFFFFF) % palette.size
        return palette[idx]
    }

    fun resolveColorHex(name: String, custom: List<CustomCategory> = customCategories): String {
        findCategory(name, custom)?.let { return it.colorHex }
        val idx = (name.trim().lowercase().hashCode() and 0x7FFFFFFF) % CATEGORY_COLORS.size
        return CATEGORY_COLORS[idx]
    }
}

@Serializable
data class GeminiProposedAction(
    val actionType: String, // "ADD", "DELETE", "UPDATE"
    val title: String = "",
    val amount: Double = 0.0,
    val type: String = "debit", // "debit" or "credit"
    val category: String = "Mamak & Dining",
    val method: String = "DuitNow QR",
    val date: String = "",
    val time: String = "",
    val note: String = "",
    val targetId: String = "", // for delete/update
    val isHelpBuy: Boolean = false,
    val claimRecipient: String = ""
)

@Serializable
data class GeminiExecutionResult(
    val success: Boolean,
    val summary: String,
    val actions: List<GeminiProposedAction> = emptyList(),
    val rawResponse: String = "",
    val errorMessage: String? = null,
    val model: String = "", // the one that answered, which can be the backup
    val lookedAt: String = "" // which records it was shown, in words
)

/** Where an entry goes when nothing in it suggests a category. */
const val CATEGORY_OTHER = "Others"

val DEFAULT_CATEGORIES = listOf(
    Category("c1", "Parking & Tolls", Color(0xFFF43F5E), "#F43F5E"),
    Category("c2", "Mamak & Dining", Color(0xFFF59E0B), "#F59E0B"),
    Category("c3", "Drinks & Cafe", Color(0xFF06B6D4), "#06B6D4"),
    Category("c4", "Groceries", Color(0xFF10B981), "#10B981"),
    Category("c5", "Fuel & Transport", Color(0xFF54B3D6), "#54B3D6"),
    Category("c6", "Shopping & Online", Color(0xFFA856EA), "#A856EA"),
    Category("c7", "Utilities & Bills", Color(0xFF64748B), "#64748B"),
    Category("c8", "Healthcare & Pharmacy", Color(0xFFEC4899), "#EC4899"),
    Category("c9", "Snacks & Desserts", Color(0xFFC856DB), "#C856DB"),
    Category("c10", "Top Up (Credit)", Color(0xFF85F8CE), "#85F8CE"),
    Category("c11", "Tolong Beli (Help Buy)", Color(0xFF38BDF8), "#38BDF8"),
    Category("c12", CATEGORY_OTHER, Color(0xFF8A94A0), "#8A94A0")
)

fun formatRM(amount: Double): String {
    return String.format(Locale.US, "RM %,.2f", amount)
}
