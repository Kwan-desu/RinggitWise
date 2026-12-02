package com.ringgitwise.app.data

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PaymentSourceGroup(val label: String) {
    WALLET("Tap-to-Pay & Wallets"),
    EWALLET("eWallets"),
    BANK("Malaysian Banks")
}

data class PaymentSource(
    val id: String,
    val displayName: String,
    val methodLabel: String,
    val group: PaymentSourceGroup,
    val packageNames: Set<String>
)

@Serializable
data class PendingCapturedTx(
    val id: String = "cap_${System.currentTimeMillis()}_${(1000..9999).random()}",
    val date: String,
    val time: String,
    val title: String,
    val amount: Double,
    val category: String,
    val method: String,
    val sourceId: String,
    val sourceApp: String,
    val rawSnippet: String,
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    fun toTransaction(asTolongBeli: Boolean = false): Transaction = Transaction(
        date = date,
        time = time,
        title = title,
        amount = amount,
        type = "debit",
        category = if (asTolongBeli) "Tolong Beli (Help Buy)" else category,
        method = method,
        note = "Auto-captured from $sourceApp",
        isHelpBuy = asTolongBeli
    )
}

@Serializable
data class RecentCaptureFingerprint(
    val amountCents: Long,
    val timestampMs: Long,
    val notifKey: String,
    val sourceId: String,
    val contentHash: String = "",
    val merchantNorm: String = "",
    val recordedAtMs: Long = 0L
)

object PaymentSourceRegistry {
    val sources: List<PaymentSource> = listOf(
        // Tap-to-Pay & Wallets
        PaymentSource(
            id = "samsung_pay",
            displayName = "Samsung Pay / Wallet",
            methodLabel = "Samsung Pay",
            group = PaymentSourceGroup.WALLET,
            packageNames = setOf(
                "com.samsung.android.spay",
                "com.samsung.android.spaymini",
                "com.samsung.android.samsungpay.gear",
                "com.samsung.android.spayfw"
            )
        ),
        PaymentSource(
            id = "google_wallet",
            displayName = "Google Wallet",
            methodLabel = "Google Wallet",
            group = PaymentSourceGroup.WALLET,
            packageNames = setOf("com.google.android.apps.walletnfcrel")
        ),

        // eWallets
        PaymentSource(
            id = "tng",
            displayName = "Touch 'n Go eWallet",
            methodLabel = "Touch 'n Go eWallet",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("my.com.tngdigital.ewallet")
        ),
        PaymentSource(
            id = "grab",
            displayName = "Grab / GrabPay",
            methodLabel = "GrabPay",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("com.grabtaxi.passenger")
        ),
        PaymentSource(
            id = "shopee",
            displayName = "Shopee / ShopeePay",
            methodLabel = "ShopeePay",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("com.shopee.my")
        ),
        PaymentSource(
            id = "boost",
            displayName = "Boost",
            methodLabel = "Boost",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("my.com.myboost")
        ),
        PaymentSource(
            id = "setel",
            displayName = "Setel",
            methodLabel = "Setel",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("com.setel.mobile")
        ),
        PaymentSource(
            id = "bigpay",
            displayName = "BigPay",
            methodLabel = "BigPay",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("com.tpa.bigpay")
        ),
        PaymentSource(
            id = "atome",
            displayName = "Atome",
            methodLabel = "Atome",
            group = PaymentSourceGroup.EWALLET,
            packageNames = setOf("my.atome.paylater")
        ),

        // Malaysian Banks & Digital Banks
        PaymentSource(
            id = "mae",
            displayName = "MAE / Maybank2u",
            methodLabel = "MAE by Maybank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf(
                "my.com.maybank2u.life",
                "com.maybank2u.life",
                "my.com.maybank2u.m2umobile"
            )
        ),
        PaymentSource(
            id = "cimb",
            displayName = "CIMB OCTO / Clicks",
            methodLabel = "CIMB OCTO",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf(
                "com.cimbmalaysia.octo",
                "my.com.cimb.cimbclicks"
            )
        ),
        PaymentSource(
            id = "pbb",
            displayName = "Public Bank (MyPB / PB engage)",
            methodLabel = "Public Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf(
                "com.pbb.mypb",
                "com.pbb.pbengage",
                "com.publicbank.pbengage"
            )
        ),
        PaymentSource(
            id = "rhb",
            displayName = "RHB Mobile Banking",
            methodLabel = "RHB Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.rhbgroup.rhbmobilebanking")
        ),
        PaymentSource(
            id = "hlb",
            displayName = "HLB Connect (Hong Leong)",
            methodLabel = "HLB Connect",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.hongleongconnect.mobileconnect")
        ),
        PaymentSource(
            id = "ambank",
            displayName = "AmOnline (AmBank)",
            methodLabel = "AmBank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf(
                "com.ambank.ambankonline",
                "my.com.ambank.amonline"
            )
        ),
        PaymentSource(
            id = "gxbank",
            displayName = "GXBank",
            methodLabel = "GXBank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.gxbank.app")
        ),
        PaymentSource(
            id = "aeon_bank",
            displayName = "AEON Bank",
            methodLabel = "AEON Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.aeonbank.mobile")
        ),
        PaymentSource(
            id = "boost_bank",
            displayName = "Boost Bank",
            methodLabel = "Boost Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.boostbank.app")
        ),
        PaymentSource(
            id = "ryt_bank",
            displayName = "Ryt Bank",
            methodLabel = "Ryt Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.rytbank.app")
        ),
        PaymentSource(
            id = "bank_islam",
            displayName = "Bank Islam (BIMB / GO)",
            methodLabel = "Bank Islam",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf(
                "com.bankislam.bimbmobile",
                "com.bankislam.go"
            )
        ),
        PaymentSource(
            id = "bank_rakyat",
            displayName = "Bank Rakyat (iRakyat)",
            methodLabel = "Bank Rakyat",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.bankrakyat.irakyat")
        ),
        PaymentSource(
            id = "uob",
            displayName = "UOB TMRW",
            methodLabel = "UOB TMRW",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.uob.mighty.app")
        ),
        PaymentSource(
            id = "ocbc",
            displayName = "OCBC Malaysia",
            methodLabel = "OCBC Malaysia",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.ocbc.mobilemy")
        ),
        PaymentSource(
            id = "hsbc",
            displayName = "HSBC Malaysia",
            methodLabel = "HSBC Malaysia",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf(
                "com.hsbc.hsbcmalaysia",
                "my.com.hsbc.hsbcmalaysia"
            )
        ),
        PaymentSource(
            id = "scb",
            displayName = "Standard Chartered MY",
            methodLabel = "Standard Chartered",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.scb.my.mobile")
        ),
        PaymentSource(
            id = "alliance",
            displayName = "Alliance Bank",
            methodLabel = "Alliance Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.alliancebank.allianceonline")
        ),
        PaymentSource(
            id = "affin",
            displayName = "AffinAlways (Affin Bank)",
            methodLabel = "Affin Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.affinbank.affinalways")
        ),
        PaymentSource(
            id = "bsn",
            displayName = "myBSN",
            methodLabel = "BSN",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.com.bsn.mybsn")
        ),
        PaymentSource(
            id = "wise",
            displayName = "Wise",
            methodLabel = "Wise",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.transferwise.android")
        )
    )

    private val packageIndex: Map<String, PaymentSource> = buildMap {
        sources.forEach { src ->
            src.packageNames.forEach { pkg -> put(pkg, src) }
        }
    }

    fun findByPackage(packageName: String): PaymentSource? {
        packageIndex[packageName]?.let { return it }
        if (packageName.startsWith("com.samsung.android.spay")) {
            return sources.firstOrNull { it.id == "samsung_pay" }
        }
        return null
    }
}

object NotificationTransactionParser {

    private val otpRegex = Regex(
        """\b(otp|tac|pac|secure2u|approve this|authori[sz]e|verification code|one[- ]time|passcode|login attempt|reset password|pin code)\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoRegex = Regex(
        """\b(cashback|voucher|promo|promocode|discount|stand a chance|win\s+rm|win\s+myr|lucky draw|earn up to|reward points|limited time|exclusive offer|apply now|instal?ment plan|referral|invite friends|up to \d+%)\b""",
        RegexOption.IGNORE_CASE
    )

    private val failedRegex = Regex(
        """\b(failed|declined|unsuccessful|rejected|cancell?ed|refund(?:ed)?|revers(?:ed|al)|insufficient|expired|unable to process|tidak berjaya)\b""",
        RegexOption.IGNORE_CASE
    )

    private val incomingCreditRegex = Regex(
        """\b(you(?:'ve| have)? received|received\s+(?:rm|myr)|credited|money received|incoming transfer|transferred to your|deposited|top[\s-]*up successful|reload successful|added to your wallet|duitnow received|telah menerima|dikreditkan|salary credited|cash in)\b""",
        RegexOption.IGNORE_CASE
    )

    private val debitSignalRegex = Regex(
        """\b(paid|payment|spent|spend|charged|purchase[d]?|deducted|debited|sent\s+(?:rm|myr)|transferred\s+(?:rm|myr)|transfer of|duitnow\s*qr|qr\s*pay|scan\s*&\s*pay|tap\s*&\s*pay|card ending|debit card|credit card|used at|transaction of|bayaran|dibayar|pembelian|tolak|ditolak|berjaya dibayar|successful payment|auto[- ]debit|bill payment|order confirmed|e-?wallet payment|paid via|pay with)\b""",
        RegexOption.IGNORE_CASE
    )

    private val amountRegex = Regex(
        """(?:RM|MYR)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val merchantPattern1 = Regex(
        """(?:paid|payment|sent|transferred|bayaran|dibayar)\s+(?:of\s+)?(?:RM|MYR)\s*[0-9,.]+\s+(?:to|kepada|at|di)\s+([^\n.;|]+)""",
        RegexOption.IGNORE_CASE
    )

    private val merchantPattern2 = Regex(
        """(?:RM|MYR)\s*[0-9,.]+\s+(?:at|to|di|kepada|for)\s+([^\n.;|]+)""",
        RegexOption.IGNORE_CASE
    )

    private val merchantPattern3 = Regex(
        """(?:at|to|di|kepada)\s+([A-Za-z0-9][^\n.;|]{2,48}?)(?:\s+(?:on|via|using|with|was|is|has|successfully|ref|card|ending|at\s+\d)\b|$)""",
        RegexOption.IGNORE_CASE
    )

    private val trailingNoiseRegex = Regex(
        """\s+(?:via\s+DuitNow.*|using\s+.*|with\s+your\s+.*|on\s+\d{1,2}\s+[A-Za-z]+.*|was\s+successful.*|successfully.*|ref[:\s].*)$""",
        RegexOption.IGNORE_CASE
    )

    private val genericTitles = setOf(
        "samsung pay", "samsung wallet", "google wallet", "payment successful",
        "transaction alert", "transfer successful", "mae", "touch 'n go ewallet",
        "cimb octo", "grab", "grabpay", "shopee", "shopeepay", "boost", "setel",
        "bigpay", "atome", "public bank", "rhb", "hlb connect", "amonline",
        "gxbank", "aeon bank", "boost bank", "ryt bank", "bank islam",
        "bank rakyat", "uob tmrw", "ocbc", "hsbc", "standard chartered",
        "alliance bank", "affinalways", "mybsn", "wise", "notification",
        "payment alert", "debit alert", "card transaction"
    )

    private val redactedRegex = Regex(
        """^(?:contents hidden|sensitive notification content hidden|hidden content)$""",
        RegexOption.IGNORE_CASE
    )

    private val legalSuffixRegex = Regex(
        """\b(sdn\.?\s*bhd\.?|bhd\.?|plt|enterprise|trading|malaysia|my)\b""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeMerchant(raw: String): String {
        val cleaned = raw
            .lowercase(Locale.ROOT)
            .replace(legalSuffixRegex, " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned
    }

    fun parse(
        packageName: String,
        title: String,
        text: String,
        bigText: String = "",
        timestampMs: Long = System.currentTimeMillis(),
        extraTextLines: List<String> = emptyList(),
        subText: String = ""
    ): PendingCapturedTx? {
        val source = PaymentSourceRegistry.findByPackage(packageName) ?: return null
        return parseWithSource(source, title, text, bigText, timestampMs, extraTextLines, subText)
    }

    fun parseWithSource(
        source: PaymentSource,
        title: String,
        text: String,
        bigText: String = "",
        timestampMs: Long = System.currentTimeMillis(),
        extraTextLines: List<String> = emptyList(),
        subText: String = ""
    ): PendingCapturedTx? {
        val cleanTitle = title.trim()
        val fallbackLine = extraTextLines.lastOrNull { it.isNotBlank() }?.trim().orEmpty()
        val primaryBody = bigText.ifBlank { text }.trim()
        val body = when {
            primaryBody.isNotBlank() && amountRegex.containsMatchIn(primaryBody) -> primaryBody
            fallbackLine.isNotBlank() && amountRegex.containsMatchIn(fallbackLine) -> fallbackLine
            primaryBody.isNotBlank() -> primaryBody
            fallbackLine.isNotBlank() -> fallbackLine
            else -> subText.trim()
        }
        if (redactedRegex.matches(body) || redactedRegex.matches(cleanTitle)) return null
        val combined = "$cleanTitle $body".trim()
        if (combined.isBlank()) return null

        if (otpRegex.containsMatchIn(combined)) return null
        if (promoRegex.containsMatchIn(combined)) return null
        if (failedRegex.containsMatchIn(combined)) return null
        if (incomingCreditRegex.containsMatchIn(combined)) return null

        if (source.group != PaymentSourceGroup.WALLET && !debitSignalRegex.containsMatchIn(combined)) {
            return null
        }

        val amountMatch = amountRegex.find(combined) ?: return null
        val amount = amountMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0 || amount > 500_000.0) return null

        val rawMerchant = extractMerchant(body, cleanTitle, source)
        val merchant = cleanMerchantName(rawMerchant).ifBlank { "${source.displayName} Payment" }

        var category = StatementParser.autoCategorize(merchant, combined)
        if (source.id == "setel" && merchant == "${source.displayName} Payment") {
            category = "Fuel & Transport"
        }

        val dt = Date(timestampMs)
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(dt)
        val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(dt)

        return PendingCapturedTx(
            date = dateStr,
            time = timeStr,
            title = merchant,
            amount = amount,
            category = category,
            method = source.methodLabel,
            sourceId = source.id,
            sourceApp = source.displayName,
            rawSnippet = combined.replace(Regex("\\s+"), " ").take(160),
            capturedAtMs = timestampMs
        )
    }

    private fun extractMerchant(body: String, title: String, source: PaymentSource): String {
        merchantPattern1.find(body)?.groupValues?.getOrNull(1)?.let { m ->
            val cleaned = cleanMerchantName(m)
            if (cleaned.isNotBlank()) return cleaned
        }
        merchantPattern2.find(body)?.groupValues?.getOrNull(1)?.let { m ->
            val cleaned = cleanMerchantName(m)
            if (cleaned.isNotBlank()) return cleaned
        }
        merchantPattern3.find(body)?.groupValues?.getOrNull(1)?.let { m ->
            val cleaned = cleanMerchantName(m)
            if (cleaned.isNotBlank()) return cleaned
        }

        if (title.isNotBlank() &&
            !amountRegex.containsMatchIn(title) &&
            title.lowercase(Locale.ROOT) !in genericTitles
        ) {
            val cleaned = cleanMerchantName(title)
            if (cleaned.isNotBlank()) return cleaned
        }

        return "${source.displayName} Payment"
    }

    private fun cleanMerchantName(raw: String): String {
        var s = raw.replace(trailingNoiseRegex, "")
        s = s.replace(Regex("\\s+"), " ").trim()
        s = s.trim(' ', '-', ':', '.', ',', '|', '•', '*')
        if (s.length > 48) s = s.take(48).trimEnd()
        return s
    }
}
