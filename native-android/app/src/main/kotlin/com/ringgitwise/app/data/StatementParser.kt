package com.ringgitwise.app.data

import java.text.SimpleDateFormat
import java.util.Locale

object StatementParser {

    fun autoCategorize(title: String, rawLine: String): String {
        val lower = "$title $rawLine".lowercase(Locale.ROOT)

        // 0. Tolong Beli is something the user typed on purpose, so it beats merchant guesses
        if (lower.contains(Regex("""\b(tolong\s*beli|help\s*buy|bought\s*for)\b"""))) {
            return "Tolong Beli (Help Buy)"
        }

        // 1. Parking & Tolls. "Touch 'n Go" alone is a payment method, not a toll
        if (lower.contains(Regex("""\b(parking|parkir|valet|toll|plazatoll|rfid|smarttag|mbpj)\b|plus\s*toll"""))) {
            return "Parking & Tolls"
        }

        // 2. Main Meals & Dining
        if (lower.contains(Regex("""\b(rice|katsu|curry|chicken|mee|nasi|kandar|roti|burger|lunch|dinner|breakfast|food|foodpanda|grabfood|dining|makan|mamak|restaurant|restoran|bistro|cafeteria|ayam|daging|ikan|soup|noodle|pasta|spaghetti|pizza|mcdonald'?s?|mcd|kfc|subway|marrybrown|texas|domino'?s?)\b"""))) {
            return "Mamak & Dining"
        }

        // 3. Drinks & Cafe
        if (lower.contains(Regex("""\b(americano|latte|cappuccino|coffee|kopi|teh|tea|tealive|zus|starbucks|chagee|boba|ice|drink|drinks|beverage|mocha|espresso)\b"""))) {
            return "Drinks & Cafe"
        }

        // 4. Snacks & Desserts
        if (lower.contains(Regex("""\b(waffle|cake|dessert|donut|doughnut|croissant|snack|cookie|bakery|aiskrim|pastry|pie)\b|ice\s*cream"""))) {
            return "Snacks & Desserts"
        }

        // 5. Fuel & Transport
        if (lower.contains(Regex("""\b(petronas|shell|petron|caltex|fuel|petrol|diesel|rapid|mrt|lrt|bus|bas|ktm|monorail|setel|grab)\b"""))) {
            return "Fuel & Transport"
        }

        // 6. Groceries & Supermarkets
        if (lower.contains(Regex("""\b(grocer|grocery|groceries|speedmart|lotus'?s?|jaya\s*grocer|village\s*grocer|supermarket|pasar|mydin|econsave)\b|family\s*mart|7-eleven|cu\s*mart"""))) {
            return "Groceries"
        }

        // 7. Shopping & Retail
        if (lower.contains(Regex("""\b(shopee|lazada|tiktok|uniqlo|padini|h&m|zara|boutique|netflix|spotify|harvey\s*norman)\b|mr\.?\s*d\.?i\.?y"""))) {
            return "Shopping & Online"
        }

        // 8. Utilities & Monthly Bills
        if (lower.contains(Regex("""\b(unifi|maxis|celcom|digi|tnb|astro|bill|bills|utility)\b|air\s*selangor|indah\s*water"""))) {
            return "Utilities & Bills"
        }

        // 9. Healthcare & Pharmacy
        if (lower.contains(Regex("""\b(clinic|klinik|hospital|pharmacy|farmasi|guardian|watsons|caring)\b"""))) {
            return "Healthcare & Pharmacy"
        }

        // 10. Top Up
        if (lower.contains(Regex("""\b(top\s*up|reload|deposit)\b"""))) {
            return "Top Up (Credit)"
        }

        // 11. Looser claim words
        if (lower.contains(Regex("""\b(claim|split|iou)\b"""))) {
            return "Tolong Beli (Help Buy)"
        }

        return CATEGORY_OTHER
    }

    /** ISO date for a statement or receipt date, or today when it cannot be a real date. */
    fun normalizeDate(rawDate: String): String = parseDate(rawDate.trim())
        ?: SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(java.util.Date())

    private fun parseDate(text: String): String? {
        Regex("""^(\d{4})[/-](\d{1,2})[/-](\d{1,2})$""").find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return iso(y.toInt(), mo.toInt(), d.toInt())
        }
        Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})$""").find(text)?.let { m ->
            val (d, mo, y) = m.destructured
            val year = if (y.length == 2) 2000 + y.toInt() else y.toInt()
            // Malaysian dates are day-first. Only swap when that cannot be a real date
            return iso(year, mo.toInt(), d.toInt()) ?: iso(year, d.toInt(), mo.toInt())
        }
        Regex("""^(\d{1,2})\s+([A-Za-z]{3})[A-Za-z]*\s+(\d{2,4})$""").find(text)?.let { m ->
            val (d, mon, y) = m.destructured
            val month = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
                .indexOf(mon.lowercase(Locale.ROOT)) + 1
            return iso(if (y.length == 2) 2000 + y.toInt() else y.toInt(), month, d.toInt())
        }
        return null
    }

    private fun iso(y: Int, m: Int, d: Int): String? {
        if (y !in 2000..2100 || m !in 1..12 || d < 1) return null
        val cal = java.util.GregorianCalendar(y, m - 1, 1)
        if (d > cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)) return null
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    private val failedRegex = Regex("""\b(failed|unsuccessful|declined|rejected|cancell?ed|gagal|tidak\s+berjaya)\b""", RegexOption.IGNORE_CASE)

    private class Money(val range: IntRange, val value: Double, val sign: Char?, val hasSen: Boolean, val hasPrefix: Boolean)

    private val moneyRegex = Regex(
        """(?<![\w.,/:-])([+-])?\s?((?:RM|MYR)\s*)?([+-])?(\d{1,3}(?:,\d{3})+|\d+)(\.\d{1,2})?(?:\s?(DR|CR)\b|([+-])(?=\s|\||$))?(?![\w.,:/-]*\d)(?![A-Za-z])""",
        RegexOption.IGNORE_CASE
    )

    private fun findMoney(text: String): List<Money> = moneyRegex.findAll(text).mapNotNull { m ->
        val g = m.groupValues
        val value = (g[4].replace(",", "") + g[5]).toDoubleOrNull() ?: return@mapNotNull null
        val sign = when {
            g[6].equals("CR", true) || g[7] == "+" || g[1] == "+" || g[3] == "+" -> '+'
            g[6].equals("DR", true) || g[7] == "-" || g[1] == "-" || g[3] == "-" -> '-'
            else -> null
        }
        Money(m.range, value, sign, g[5].isNotEmpty(), g[2].isNotEmpty())
    }.toList()

    /**
     * Finds the transaction amount on a statement row. Amounts with sen win over bare numbers,
     * which are usually order ids, and the last column of a row is its running balance.
     */
    private fun pickAmount(text: String): Pair<Money, Boolean>? {
        val all = findMoney(text)
        val usable = all.filter { it.hasSen }.ifEmpty { all.filter { it.hasPrefix } }
            .ifEmpty { all.takeLast(1).filter { text.substring(it.range.last + 1).isBlank() } }
        if (usable.isEmpty()) return null
        var start = usable.lastIndex
        while (start > 0 && text.substring(usable[start - 1].range.last + 1, usable[start].range.first).all { it.isWhitespace() || it == '|' }) start--
        val columns = usable.subList(start, usable.size)
        // "0.00 | 50.00 | 200.00" is debit, credit, balance
        val creditColumn = columns.size >= 3 && columns[0].value == 0.0
        val chosen = columns.firstOrNull { it.value > 0 } ?: return null
        return chosen to creditColumn
    }

    fun parseLine(line: String): Transaction? {
        val cleanLine = line.trim()
        if (cleanLine.length < 5) return null
        if (failedRegex.containsMatchIn(cleanLine)) return null

        // 1. Date at start (direct or indexed like "18 2026-10-16")
        val dateRegex = Regex("""^(?:#?\s*\d+[\s|]+)?(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{1,2}\s+[A-Za-z]{3,9}\s+\d{2,4}|\d{4}-\d{2}-\d{2})\b""")
        val dateMatch = dateRegex.find(cleanLine) ?: return null

        val rawDate = dateMatch.groupValues[1]
        var rest = cleanLine.substring(dateMatch.range.last + 1).trim()
        if (rest.startsWith("|")) rest = rest.substring(1).trim()

        // 2. Time
        val timeRegex = Regex("""^(\d{1,2}:\d{2}(?::\d{2})?\s*(?:AM|PM|am|pm)?)\b""", RegexOption.IGNORE_CASE)
        val timeMatch = timeRegex.find(rest)
        var time = ""
        if (timeMatch != null) {
            time = timeMatch.groupValues[1].trim()
            rest = rest.substring(timeMatch.range.last + 1).trim()
            if (rest.startsWith("|")) rest = rest.substring(1).trim()
        }

        // 3. Amount, its sign, and any trailing balance
        val (money, inCreditColumn) = pickAmount(rest) ?: return null
        val parsedAmt = money.value

        val type = when {
            cleanLine.contains(Regex("""\b(reload|top\s*up)\b""", RegexOption.IGNORE_CASE)) -> "transfer"
            money.sign == '+' || inCreditColumn -> "credit"
            money.sign == '-' -> "debit"
            cleanLine.contains(Regex("""\b(received|refund|reversal|cashback|cash\s*in|deposit|salary|gaji)\b""", RegexOption.IGNORE_CASE)) -> "credit"
            else -> "debit"
        }

        // 4. Title / Description
        var rawTitle = rest.substring(0, money.range.first).trim()
        rawTitle = rawTitle
            .replace(Regex("""[|#]"""), " ")
            .replace(Regex("""\b(Successful|Success|Completed|Failed|Berjaya|Pending)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(TR\d{8,26}|TNG\d{6,26}|\d{16,26})\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(DuitNow\s*QR\s*Payment|Quick\s*Reload\s*Payment|QR\s*Payment|Direct\s*Charge|Payment)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[\s\-:|]+|[\s\-:|]+$"""), "")
            .trim()

        if (rawTitle.isEmpty()) {
            rawTitle = when {
                cleanLine.contains("rfid", true) || cleanLine.contains("toll", true) -> "RFID Toll Charge"
                cleanLine.contains("parking", true) || cleanLine.contains("mbpj", true) -> "Parking Fee"
                cleanLine.contains("reload", true) || cleanLine.contains("top up", true) -> "Wallet Reload"
                else -> "E-Wallet Expense"
            }
        }

        val method = when {
            cleanLine.contains("apspace", true) || cleanLine.contains("campus", true) -> "Campus Card / APCard"
            cleanLine.contains("maybank", true) || cleanLine.contains("mae", true) -> "MAE by Maybank"
            cleanLine.contains("cimb", true) -> "CIMB OCTO"
            cleanLine.contains("grab", true) -> "GrabPay"
            else -> "Touch 'n Go eWallet"
        }

        val category = autoCategorize(rawTitle, cleanLine)

        return Transaction(
            date = normalizeDate(rawDate),
            time = time,
            title = rawTitle,
            amount = parsedAmt,
            type = type,
            category = category,
            method = method,
            note = if (time.isNotEmpty()) "Time: $time" else ""
        )
    }

    fun parseFullText(rawText: String): List<Transaction> {
        val lines = rawText.lines()
        val list = mutableListOf<Transaction>()
        for (line in lines) {
            val tx = parseLine(line)
            if (tx != null) {
                list.add(tx)
            }
        }
        return list
    }

    fun parseFinancialText(rawText: String): List<Transaction> {
        val cleanText = rawText.replace("\r", "").trim()
        if (cleanText.isEmpty()) return emptyList()

        // 1. Try parsing line-by-line statement table
        val statementResults = parseFullText(cleanText)
        if (statementResults.isNotEmpty()) {
            return statementResults
        }

        // 2. Try parsing single receipt / DuitNow slip
        val singleTx = parseSingleReceipt(cleanText)
        if (singleTx != null) {
            return listOf(singleTx)
        }

        return emptyList()
    }

    /** Method used when the text doesn't say how it was paid. */
    const val UNKNOWN_METHOD = "Receipt Scan"

    private val trailingAmount = Regex("""[\s:\-]*(?:\b(?:RM|MYR)\s*[\d,]+(?:\.\d{1,2})?|\s[\d,]+\.\d{2})\s*$""", RegexOption.IGNORE_CASE)

    private const val SEN = """(\d{1,3}(?:,\d{3})+\.\d{2}|\d{1,6}\.\d{2})(?!\d)"""
    private val strongTotal = Regex("""\b(grand\s*total|total\s*(?:amount|paid|due|payable|incl\w*)|nett?\s*total|amount\s*(?:paid|due)|jumlah\s*(?:besar|bayaran|perlu))\b""", RegexOption.IGNORE_CASE)
    private val weakTotal = Regex("""\b(total|jumlah|amount|bayaran|nilai)\b""", RegexOption.IGNORE_CASE)
    private val notTotal = Regex("""sub\s*-?\s*total|\b(discount|diskaun|rounding|change|baki|tender(?:ed)?|saving|saved|sst|gst|tax|qty|items?)\b""", RegexOption.IGNORE_CASE)

    /** The amount actually charged: a grand total, else the last plain total, else an RM amount. */
    private fun findReceiptTotal(lines: List<String>): Double? {
        val sen = Regex(SEN)
        fun valueOf(text: String) = sen.findAll(text).lastOrNull()?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.takeIf { it > 0 }
        fun labelled(label: Regex): Double? = lines.indices.mapNotNull { i ->
            val line = lines[i]
            if (!label.containsMatchIn(line)) return@mapNotNull null
            if (label === weakTotal && notTotal.containsMatchIn(line)) return@mapNotNull null
            // OCR often puts the value on the line below its label
            valueOf(line) ?: lines.getOrNull(i + 1)
                ?.takeIf { it.matches(Regex("""(?:RM|MYR)?\s*[\d,]+\.\d{2}""", RegexOption.IGNORE_CASE)) }
                ?.let(::valueOf)
        }.lastOrNull()

        labelled(strongTotal)?.let { return it }
        labelled(weakTotal)?.let { return it }
        val plain = lines.filterNot { notTotal.containsMatchIn(it) }
        return plain.firstNotNullOfOrNull { l -> if (Regex("""\b(?:RM|MYR)""", RegexOption.IGNORE_CASE).containsMatchIn(l)) valueOf(l) else null }
            ?: plain.firstNotNullOfOrNull(::valueOf)
            // A typed note such as "Mamak lunch RM 14"
            ?: lines.firstNotNullOfOrNull {
                Regex("""\b(?:RM|MYR)\s*(\d{1,3}(?:,\d{3})+|\d+(?:\.\d)?)(?![\d,])""", RegexOption.IGNORE_CASE).find(it)
                    ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.takeIf { v -> v > 0 }
            }
    }

    fun parseSingleReceipt(rawText: String): Transaction? {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty() || failedRegex.containsMatchIn(rawText)) return null

        // 1. Amount Extraction
        val amount = findReceiptTotal(lines)

        if (amount == null || amount <= 0) return null

        // 2. Date Extraction
        var dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(java.util.Date())
        val dateRegexes = listOf(
            Regex("""\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})\b"""),
            Regex("""\b(\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{2,4})\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
        )

        for (regex in dateRegexes) {
            val match = regex.find(rawText)
            if (match != null) {
                dateStr = normalizeDate(match.groupValues[1])
                break
            }
        }

        // 3. Time Extraction
        var timeStr = ""
        val timeMatch = Regex("""\b(\d{1,2}:\d{2}(?::\d{2})?\s*(?:AM|PM|am|pm)?)\b""").find(rawText)
        if (timeMatch != null) {
            timeStr = timeMatch.groupValues[1]
        }

        // 4. Merchant / Recipient Extraction
        var merchant = ""
        val recipientMatch = Regex(
            """^\s*(?:to|recipient(?:'s)?(?: name)?|penerima|merchant(?: name)?|paid\s*to|kepada)\b[ \t]*[:\-]?[ \t]*(\S.*)$""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
        ).find(rawText)
        if (recipientMatch != null) {
            merchant = recipientMatch.groupValues[1].trim()
        }

        if (merchant.isEmpty()) {
            val ignoreKeywords = listOf("receipt", "tax", "invoice", "successful", "completed", "duitnow", "transfer", "payment", "bank", "welcome")
            for (line in lines.take(6)) {
                val lower = line.lowercase(Locale.ROOT)
                if (line.length in 3..40 && !ignoreKeywords.any { lower.contains(it) } && !line.matches(Regex("""^[\d\s:./-]+$"""))) {
                    // "Mamak lunch RM 14.50" is called "Mamak lunch"
                    merchant = line.replace(trailingAmount, "").trim().ifEmpty { line }
                    break
                }
            }
        }

        if (merchant.isEmpty()) {
            merchant = "Scanned Receipt"
        }

        val category = autoCategorize(merchant, rawText)
        val method = when {
            rawText.contains("duitnow", true) -> "DuitNow QR"
            rawText.contains("touch", true) || rawText.contains("tng", true) -> "Touch 'n Go eWallet"
            rawText.contains("maybank", true) || rawText.contains("mae", true) -> "MAE by Maybank"
            rawText.contains("grab", true) -> "GrabPay"
            rawText.contains("card", true) || rawText.contains("visa", true) || rawText.contains("mastercard", true) -> "Card Payment"
            else -> UNKNOWN_METHOD
        }

        return Transaction(
            date = dateStr,
            time = timeStr,
            title = merchant,
            amount = amount,
            category = category,
            method = method,
            note = if (timeStr.isNotEmpty()) "OCR Time: $timeStr" else "Scanned via OCR"
        )
    }
}
