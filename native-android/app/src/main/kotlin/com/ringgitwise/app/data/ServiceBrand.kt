package com.ringgitwise.app.data

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.ringgitwise.app.R

/**
 * How a bank or eWallet is presented in the app: its logo, or a short wordmark when it has none,
 * and the colour of its receipts. Logos belong to their owners and only identify the service used.
 */
data class ServiceBrand(
    val id: String,
    val name: String,
    val mark: String,
    val color: Color,
    val onColor: Color,
    val keywords: List<String>,
    @DrawableRes val logo: Int = 0
)

object ServiceBrands {
    private val White = Color.White
    private val Ink = Color(0xFF15181C)

    private val LOGOS = mapOf(
        "tng" to R.drawable.logo_tng,
        "mae" to R.drawable.logo_mae,
        "cimb" to R.drawable.logo_cimb,
        "grab" to R.drawable.logo_grab,
        "shopee" to R.drawable.logo_shopee,
        "samsung_pay" to R.drawable.logo_samsung_pay,
        "google_wallet" to R.drawable.logo_google_wallet,
        "boost_bank" to R.drawable.logo_boost_bank,
        "boost" to R.drawable.logo_boost,
        "setel" to R.drawable.logo_setel,
        "bigpay" to R.drawable.logo_bigpay,
        "atome" to R.drawable.logo_atome,
        "pbb" to R.drawable.logo_pbb,
        "rhb" to R.drawable.logo_rhb,
        "hlb" to R.drawable.logo_hlb,
        "ambank" to R.drawable.logo_ambank,
        "gxbank" to R.drawable.logo_gxbank,
        "aeon_bank" to R.drawable.logo_aeon_bank,
        "ryt_bank" to R.drawable.logo_ryt_bank,
        "bank_islam" to R.drawable.logo_bank_islam,
        "bank_rakyat" to R.drawable.logo_bank_rakyat,
        "uob" to R.drawable.logo_uob,
        "ocbc" to R.drawable.logo_ocbc,
        "hsbc" to R.drawable.logo_hsbc,
        "scb" to R.drawable.logo_scb,
        "alliance" to R.drawable.logo_alliance,
        "affin" to R.drawable.logo_affin,
        "bsn" to R.drawable.logo_bsn,
        "wise" to R.drawable.logo_wise,
        "duitnow" to R.drawable.logo_duitnow
    )

    private fun brand(id: String, name: String, mark: String, hex: Long, on: Color, vararg keywords: String) =
        ServiceBrand(id, name, mark, Color(hex), on, keywords.toList(), LOGOS[id] ?: 0)

    val CASH = brand("cash", "Cash", "RM", 0xFF2F6B4F, White, "cash", "tunai")
    val DUITNOW = brand("duitnow", "DuitNow QR", "QR", 0xFFD6246E, White, "duitnow")
    val CARD = brand("card", "Card", "CARD", 0xFF3D4754, White, "card", "visa", "mastercard")
    private val OTHER = brand("other", "Other", "RM", 0xFF59636E, White)

    /** Order matters for keyword lookup: specific names come before generic ones. */
    val all: List<ServiceBrand> = listOf(
        brand("tng", "Touch 'n Go eWallet", "TNG", 0xFF0A5BC4, White, "touch 'n go", "touch n go", "touch ’n go", "tng"),
        brand("mae", "MAE by Maybank", "MAE", 0xFFFFC83D, Ink, "maybank", "mae"),
        brand("cimb", "CIMB OCTO", "CIMB", 0xFFB5121B, White, "cimb"),
        brand("grab", "GrabPay", "Grab", 0xFF00823B, White, "grab"),
        brand("shopee", "ShopeePay", "SPay", 0xFFD23F20, White, "shopee", "spaylater"),
        brand("samsung_pay", "Samsung Pay", "S Pay", 0xFF1B3FAB, White, "samsung"),
        brand("google_wallet", "Google Wallet", "GPay", 0xFF2F6DE0, White, "google"),
        brand("boost_bank", "Boost Bank", "Boost", 0xFF141414, White, "boost bank"),
        brand("boost", "Boost", "Boost", 0xFFE0352B, White, "boost"),
        brand("setel", "Setel", "Setel", 0xFF00727A, White, "setel"),
        brand("bigpay", "BigPay", "BIG", 0xFF0B7C92, White, "bigpay"),
        brand("atome", "Atome", "Atome", 0xFFE9F14B, Ink, "atome"),
        brand("pbb", "Public Bank", "PBB", 0xFFC2141C, White, "public bank", "pbb"),
        brand("rhb", "RHB Bank", "RHB", 0xFF0067B1, White, "rhb"),
        brand("hlb", "HLB Connect", "HLB", 0xFF0B2E6F, White, "hong leong", "hlb"),
        brand("ambank", "AmBank", "Am", 0xFFD11F2E, White, "ambank", "amonline"),
        brand("gxbank", "GXBank", "GX", 0xFF1B0B3B, White, "gxbank", "gx bank"),
        brand("aeon_bank", "AEON Bank", "AEON", 0xFFB5148C, White, "aeon bank"),
        brand("ryt_bank", "Ryt Bank", "Ryt", 0xFF0A0AE0, White, "ryt"),
        brand("bank_islam", "Bank Islam", "BIMB", 0xFFC2204B, White, "bank islam", "bimb"),
        brand("bank_rakyat", "Bank Rakyat", "BR", 0xFF0067A8, White, "bank rakyat", "irakyat"),
        brand("uob", "UOB TMRW", "UOB", 0xFF0B3B8C, White, "uob"),
        brand("ocbc", "OCBC Malaysia", "OCBC", 0xFFD0202B, White, "ocbc"),
        brand("hsbc", "HSBC Malaysia", "HSBC", 0xFFC8102E, White, "hsbc"),
        brand("scb", "Standard Chartered", "SC", 0xFF0B6FB8, White, "standard chartered"),
        brand("alliance", "Alliance Bank", "ABMB", 0xFF1D4E9E, White, "alliance"),
        brand("affin", "Affin Bank", "Affin", 0xFF0062A3, White, "affin"),
        brand("bsn", "BSN", "BSN", 0xFF007C89, White, "bsn"),
        brand("wise", "Wise", "Wise", 0xFF9FE870, Color(0xFF163300), "wise"),
        DUITNOW,
        CARD,
        CASH
    )

    private val byId = all.associateBy { it.id }

    /** The service behind a payment. A captured source id wins over the free-text method. */
    fun of(tx: Transaction): ServiceBrand = byId[tx.sourceId] ?: forMethod(tx.method)

    fun forSource(sourceId: String, method: String): ServiceBrand = byId[sourceId] ?: forMethod(method)

    fun forMethod(method: String): ServiceBrand {
        val m = method.trim().lowercase()
        if (m.isEmpty()) return OTHER
        all.firstOrNull { it.name.equals(method.trim(), ignoreCase = true) }?.let { return it }
        return all.firstOrNull { b -> b.keywords.any { containsWord(m, it) } }
            ?: OTHER.copy(id = "other:$m", name = method.trim())
    }

    /** Whole-word match, so "mae" never matches inside an unrelated word. */
    private fun containsWord(text: String, word: String): Boolean {
        var i = text.indexOf(word)
        while (i >= 0) {
            val before = text.getOrNull(i - 1)
            if (before == null || !before.isLetterOrDigit()) {
                val after = text.getOrNull(i + word.length)
                if (word.length > 4 || after == null || !after.isLetterOrDigit()) return true
            }
            i = text.indexOf(word, i + 1)
        }
        return false
    }
}
