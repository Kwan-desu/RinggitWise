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
    val id: String = newId("cap"),
    val date: String,
    val time: String,
    val title: String,
    val amount: Double,
    val category: String,
    val method: String,
    val sourceId: String,
    val sourceApp: String,
    val rawSnippet: String,
    val capturedAtMs: Long = System.currentTimeMillis(),
    val type: String = "debit" // "debit", or "transfer" for an own-wallet top up
) {
    fun toTransaction(asTolongBeli: Boolean = false): Transaction = Transaction(
        date = date,
        time = time,
        title = title,
        amount = amount,
        type = if (asTolongBeli) "debit" else type,
        category = if (asTolongBeli) "Tolong Beli (Help Buy)" else category,
        method = method,
        note = "Auto-captured from $sourceApp",
        isHelpBuy = asTolongBeli,
        sourceId = sourceId,
        sourceText = rawSnippet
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
            packageNames = setOf("com.tpaay.bigpay")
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
            packageNames = setOf("com.cimb.cimbocto")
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
            packageNames = setOf("com.personal.adb")
        ),
        PaymentSource(
            id = "boost_bank",
            displayName = "Boost Bank",
            methodLabel = "Boost Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("co.myboostbank.boostberhad")
        ),
        PaymentSource(
            id = "ryt_bank",
            displayName = "Ryt Bank",
            methodLabel = "Ryt Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("my.rytbank.app")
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
            packageNames = setOf("com.irakyatmob.bkrm")
        ),
        PaymentSource(
            id = "uob",
            displayName = "UOB TMRW",
            methodLabel = "UOB TMRW",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.uob.mightymy")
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
            packageNames = setOf("air.app.scb.breeze.android.main.my.prod")
        ),
        PaymentSource(
            id = "alliance",
            displayName = "Alliance Bank",
            methodLabel = "Alliance Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.alliance.AOPMobileApp")
        ),
        PaymentSource(
            id = "affin",
            displayName = "AffinAlways (Affin Bank)",
            methodLabel = "Affin Bank",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.affin.mobilebanking")
        ),
        PaymentSource(
            id = "bsn",
            displayName = "myBSN",
            methodLabel = "BSN",
            group = PaymentSourceGroup.BANK,
            packageNames = setOf("com.bsn.mybsn")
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

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val otpRegex = rx(
        """\b(otp|tac|pac|secure2u|approve this|authori[sz]e|verification code|one[- ]time|passcode|login attempt|reset password|pin code)\b"""
    )

    /** Always advertising, whatever else the message says. */
    private val hardPromoRegex = rx(
        """\b(stand a chance|win\s+(?:rm|myr)|lucky draw|earn up to|limited time|exclusive offer|apply now|invite friends|up to \d+%)"""
    )

    /** Words that real receipts also use ("you earned 15 reward points"). */
    private val softPromoRegex = rx("""\b(cashback|voucher|promo|promocode|discount|reward points|referral|instal?ment plan)\b""")

    private val completedRegex = rx(
        """\b(you(?:'ve| have)? (?:paid|spent)|paid\s+(?:rm|myr)|spent\s+(?:rm|myr)|payment (?:of|to|successful|was successful)|successful payment|charged|debited|deducted|transaction of|order confirmed|dibayar|membayar)\b|(?:visa|mastercard|amex|mydebit|card)\b.{0,8}\d{4}"""
    )

    private val failedRegex = rx(
        """\b(failed|declined|unsuccessful|rejected|cancell?ed|refund(?:ed)?|revers(?:ed|al)|insufficient|expired|unable to process|tidak berjaya|gagal|ditolak(?!\s+dari))\b"""
    )

    /** Announces a future payment or a temporary hold, not money that has left. */
    private val notYetRegex = rx(
        """\b(is due|due (?:on|date|in|soon)|upcoming|scheduled|reminder|temporary hold|on hold|pre-?auth\w*|pending|overdue|minimum payment|will be (?:charged|debited|deducted)|akan (?:ditolak|dicaj))\b"""
    )

    private val incomingRegex = rx(
        """\b(you(?:'ve| have)? received|received\s+(?:rm|myr)|credited|money received|incoming (?:transfer|duitnow)|transferred to your|deposited|top[\s-]*up successful|reload successful|added to your wallet|duitnow received|telah menerima|dikreditkan|cash in|(?:paid|sent) you|to you(?!r)|kepada anda)\b""" +
            """|(?<!charged )(?<!debited )\bto your (?:\w+ ){0,2}(?:account|wallet)\b""" +
            """|\btransfer(?:red)? (?:of )?(?:rm|myr)\s*[\d,.]+ from (?!your|my|savings|current|acc|a/c)"""
    )

    private val debitSignalRegex = rx(
        """\b(paid|payment|spent|spend|charged|purchased?|deducted|debited|sent\s+(?:rm|myr)|transferred\s+(?:rm|myr)|transfer of|duitnow\s*(?:qr|rm|to)|qr\s*pay|scan\s*&\s*pay|tap\s*&\s*pay|card ending|debit card|credit card|used at|transaction of|bayaran|dibayar|membayar|pembelian|ditolak dari(?:pada)?|auto[- ]debit|order confirmed|e-?wallet payment|pay with)\b"""
    )

    /**
     * The whole number is always taken: the letters "RM" must start a word, and the digits must
     * end where the match ends, so RM1250.00 can never be read as RM125.
     */
    private val amountRegex = rx(
        """(?<![A-Za-z0-9])(?:RM|MYR)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)(?![0-9])"""
    )
    /** A payment word after the label wins: "Ref RM123456: Paid RM 15.00" is a payment of RM 15. */
    private val notPaymentBefore = rx(
        """\b(balance|baki|bal|available|avail|limit|ref(?:erence)?(?: no)?|cashback|earned|voucher|discount|saved?|rebate)\b(?![^.]*\b(?:paid|spent|charged|debited|deducted|dibayar|membayar)\b)[^.]*$"""
    )
    private val notPaymentAfter = rx("""^\s*(?:in |of )?(cashback|voucher|discount|off|rebate|reward|balance|minimum)\b""")
    private val paymentBefore = rx("""\b(paid|payment|spent|charged|deducted|debited|transferred|transfer|sent|purchase|transaction|bayaran|dibayar|membayar|duitnow)\b[^.]*$""")

    private val merchantPattern1 = rx("""(?:paid|payment|sent|transferred|transfer|bayaran|dibayar|membayar|duitnow)\s+(?:of\s+)?(?:RM|MYR)\s*[0-9,.]+\s+(?:to|kepada|at|di)\s+([^\n;|]+)""")
    private val merchantPattern2 = rx("""(?:RM|MYR)\s*[0-9,.]+\s+(?:was\s+|has been\s+)?(?:charged\s+|spent\s+|paid\s+)?(?:at|to|di|kepada|for)\s+([^\n;|]+)""")
    private val merchantPattern3 = rx("""\b(?:at|to|di|kepada)\s+([A-Za-z0-9][^\n;|]{2,60})""")

    private val trailingNoiseRegex = rx(
        """\s+(?:via\s+.*|using\s+.*|with\s+.*|from\s+your\s+.*|on\s+\d{1,2}[\s/].*|at\s+\d{1,2}[:.].*|(?:is|was|has)\s+.*|successful(?:ly)?.*|berjaya.*|and\s+(?:earned|you).*|ref[:\s].*|card ending.*)$"""
    )

    /** A bank payment that only moves the user's own money into an eWallet. */
    private val walletTopUpRegex = rx(
        """^(?:touch\s*['’]?n\s*go|tng)(?!.*\b(?:rfid|toll|parking)\b)|^(?:grabpay|bigpay|mae)\b(?!.*\bcafe\b)|\b(?:grab|shopee|shopeepay|boost|setel|tng)\b.*\b(?:e-?wallet|wallet|reload|top[\s-]*up)\b"""
    )

    /** Payment-method wording that says nothing about what was bought. */
    private val methodNoise = rx(
        """touch\s*['’]?n\s*go(?:\s*e-?wallet)?|tng\s*e-?wallet|grabpay|shopeepay|(?:credit|debit)\s*card|(?:available\s*)?credit\s*limit|bill payment"""
    )

    private val genericTitles = setOf(
        "samsung pay", "samsung wallet", "google wallet", "payment successful",
        "transaction alert", "transfer successful", "mae", "touch 'n go ewallet",
        "cimb octo", "grab", "grabpay", "shopee", "shopeepay", "boost", "setel",
        "bigpay", "atome", "public bank", "rhb", "hlb connect", "amonline",
        "gxbank", "aeon bank", "boost bank", "ryt bank", "bank islam",
        "bank rakyat", "uob tmrw", "ocbc", "hsbc", "standard chartered",
        "alliance bank", "affinalways", "mybsn", "wise", "notification",
        "payment alert", "debit alert", "card transaction", "duitnow", "duitnow qr", "duitnow transfer"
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
        val combined = "$cleanTitle\n$body".trim()
        if (combined.isBlank()) return null

        if (otpRegex.containsMatchIn(combined)) return null
        if (hardPromoRegex.containsMatchIn(combined)) return null
        if (softPromoRegex.containsMatchIn(combined) && !completedRegex.containsMatchIn(combined)) return null
        if (failedRegex.containsMatchIn(combined)) return null
        if (notYetRegex.containsMatchIn(combined)) return null
        if (incomingRegex.containsMatchIn(combined)) return null

        if (source.group != PaymentSourceGroup.WALLET && !debitSignalRegex.containsMatchIn(combined)) {
            return null
        }

        val amount = findAmount(combined) ?: return null
        if (amount <= 0.0 || amount > 500_000.0) return null

        val merchant = extractMerchant(body, cleanTitle).ifBlank { "${source.displayName} Payment" }
        val isTopUp = source.group == PaymentSourceGroup.BANK && walletTopUpRegex.containsMatchIn(merchant)

        val category = when {
            isTopUp -> "Top Up (Credit)"
            else -> {
                val context = combined
                    .replace(source.displayName, " ", ignoreCase = true)
                    .replace(source.methodLabel, " ", ignoreCase = true)
                    .replace(methodNoise, " ")
                StatementParser.autoCategorize(merchant, "")
                    .takeIf { it != CATEGORY_OTHER }
                    ?: StatementParser.autoCategorize("", context)
                        .takeIf { it != CATEGORY_OTHER }
                    ?: if (source.id == "setel") "Fuel & Transport" else CATEGORY_OTHER
            }
        }

        val dt = Date(timestampMs)
        return PendingCapturedTx(
            date = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(dt),
            time = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(dt),
            title = merchant,
            amount = amount,
            category = category,
            method = source.methodLabel,
            sourceId = source.id,
            sourceApp = source.displayName,
            rawSnippet = combined.replace(WHITESPACE, " ").take(240),
            capturedAtMs = timestampMs,
            type = if (isTopUp) "transfer" else "debit"
        )
    }

    /** Picks the amount that was paid, skipping balances, limits, references and rewards. */
    private fun findAmount(text: String): Double? {
        val candidates = amountRegex.findAll(text).filter { m ->
            val before = clauseBefore(text, m.range.first)
            val after = text.substring(m.range.last + 1).take(24)
            !notPaymentBefore.containsMatchIn(before) && !notPaymentAfter.containsMatchIn(after)
        }.toList()
        val best = candidates.firstOrNull { paymentBefore.containsMatchIn(clauseBefore(text, it.range.first)) }
            ?: candidates.firstOrNull()
        return best?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    }

    /** Text leading up to [end] within the same sentence. Dots inside numbers do not end it. */
    private fun clauseBefore(text: String, end: Int): String {
        val head = text.substring(0, end)
        val cut = Regex("""(?<!\d)\.|\.(?=\s)|[;\n•|!]""").findAll(head).lastOrNull()?.range?.last ?: -1
        return head.substring(cut + 1)
    }

    private fun extractMerchant(body: String, title: String): String {
        for (pattern in listOf(merchantPattern1, merchantPattern2, merchantPattern3)) {
            val m = pattern.find(body)?.groupValues?.getOrNull(1) ?: continue
            val cleaned = cleanMerchantName(m)
            if (cleaned.isNotBlank() && !cleaned.startsWith("your ", ignoreCase = true)) return cleaned
        }
        if (title.isNotBlank() && !amountRegex.containsMatchIn(title) &&
            title.lowercase(Locale.ROOT) !in genericTitles
        ) return cleanMerchantName(title)
        return ""
    }

    private val WHITESPACE = Regex("\\s+")

    /** Ends at the first real full stop, so "MR. D.I.Y. TRADING SDN. BHD." stays in one piece. */
    private fun cutSentence(raw: String): String {
        for (i in raw.indices) {
            if (raw[i] != '.') continue
            val next = raw.getOrNull(i + 1)
            if (next != null && !next.isWhitespace()) continue
            val word = raw.substring(0, i).takeLastWhile { !it.isWhitespace() }
            val abbreviation = word.contains('.') || word.length == 1 ||
                word.lowercase(Locale.ROOT) in setOf("mr", "mrs", "ms", "dr", "sdn", "bhd", "jln", "no", "st", "co")
            if (!abbreviation) return raw.substring(0, i)
        }
        return raw
    }

    private fun cleanMerchantName(raw: String): String {
        var s = cutSentence(raw).replace(WHITESPACE, " ").trim()
        s = s.replace(trailingNoiseRegex, "")
        s = s.trim(' ', '-', ':', ',', '|', '•', '*', '!')
        if (s.endsWith(".") && !s.dropLast(1).contains('.')) s = s.dropLast(1)
        return s.take(48).trimEnd()
    }
}
