package com.ringgitwise.app.notification

import com.ringgitwise.app.data.NotificationTransactionParser
import com.ringgitwise.app.data.RecentCaptureFingerprint
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Pure, deterministic deduplication engine for payment notifications and routine captures.
 *
 * Handles:
 * 1. Re-posted / updated notifications with the same Android sbn.key (24h window)
 * 2. Exact content re-deliveries with a new notification ID (6h window)
 * 3. Cross-app duplicates (e.g. Samsung Pay + MAE/CIMB/PBB bank alert, or Routine + Listener):
 *    - Same amount within 5 minutes regardless of merchant wording
 *    - Same amount + matching merchant within 15 minutes (handles delayed bank push alerts)
 * 4. Same-app burst duplicates (e.g. bank app sending two alerts back-to-back):
 *    - Same amount within 30 seconds regardless of merchant
 *    - Same amount + matching/generic merchant within 3 minutes
 */
object AutoCaptureDeduplicator {
    const val RETENTION_MS = 86_400_000L // 24 hours
    const val SAME_KEY_WINDOW_MS = 86_400_000L // 24 hours
    const val SAME_CONTENT_WINDOW_MS = 21_600_000L // 6 hours
    const val CROSS_APP_AMOUNT_WINDOW_MS = 300_000L // 5 minutes
    const val CROSS_APP_MERCHANT_WINDOW_MS = 900_000L // 15 minutes
    const val SAME_APP_INSTANT_BURST_MS = 30_000L // 30 seconds
    const val SAME_APP_MERCHANT_WINDOW_MS = 180_000L // 3 minutes
    const val MAX_FINGERPRINTS = 100

    data class Decision(
        val isDuplicate: Boolean,
        val reason: String?,
        val updatedFingerprints: List<RecentCaptureFingerprint>
    )

    fun evaluate(
        existing: List<RecentCaptureFingerprint>,
        amount: Double,
        timestampMs: Long,
        notifKey: String,
        sourceId: String,
        merchant: String = "",
        rawSnippet: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): Decision {
        val amountCents = (amount * 100.0).roundToLong()
        val merchantNorm = NotificationTransactionParser.normalizeMerchant(merchant)
        val contentHash = computeContentHash(sourceId, amountCents, rawSnippet)

        val active = existing.filter { fp ->
            val anchor = if (fp.recordedAtMs > 0L) fp.recordedAtMs else fp.timestampMs
            nowMs - anchor <= RETENTION_MS
        }

        for (fp in active) {
            val timeDelta = abs(timestampMs - fp.timestampMs)
            val sameAmount = fp.amountCents == amountCents

            // 1. Same Android notification key + same amount (re-post / update / reconnect replay)
            if (notifKey.isNotBlank() && fp.notifKey == notifKey && sameAmount && timeDelta <= SAME_KEY_WINDOW_MS) {
                return Decision(true, "same_key", active)
            }

            // 2. Identical normalized content hash from same source (re-sent with a new notification ID)
            if (contentHash.isNotBlank() && fp.contentHash.isNotBlank() && fp.contentHash == contentHash && timeDelta <= SAME_CONTENT_WINDOW_MS) {
                return Decision(true, "same_content", active)
            }

            if (!sameAmount) continue

            val sameSource = fp.sourceId.equals(sourceId, ignoreCase = true)
            if (!sameSource) {
                // 3a. Cross-app duplicate (e.g. Samsung Pay + bank app, or Routine + Listener)
                if (timeDelta <= CROSS_APP_AMOUNT_WINDOW_MS) {
                    return Decision(true, "cross_app_amount", active)
                }
                // 3b. Delayed cross-app alert with overlapping merchant name
                if (timeDelta <= CROSS_APP_MERCHANT_WINDOW_MS && merchantsLikelyMatch(merchantNorm, fp.merchantNorm)) {
                    return Decision(true, "cross_app_merchant", active)
                }
            } else {
                // 4a. Same-app rapid double-push
                if (timeDelta <= SAME_APP_INSTANT_BURST_MS) {
                    return Decision(true, "same_app_burst", active)
                }
                // 4b. Same-app duplicate with matching or generic merchant within 3 min
                if (timeDelta <= SAME_APP_MERCHANT_WINDOW_MS &&
                    (merchantsLikelyMatch(merchantNorm, fp.merchantNorm) || isGenericMerchant(merchantNorm) || isGenericMerchant(fp.merchantNorm))
                ) {
                    return Decision(true, "same_app_merchant", active)
                }
            }
        }

        val newFp = RecentCaptureFingerprint(
            amountCents = amountCents,
            timestampMs = timestampMs,
            notifKey = notifKey,
            sourceId = sourceId,
            contentHash = contentHash,
            merchantNorm = merchantNorm,
            recordedAtMs = nowMs
        )
        val updated = (listOf(newFp) + active).take(MAX_FINGERPRINTS)
        return Decision(false, null, updated)
    }

    fun computeContentHash(sourceId: String, amountCents: Long, rawSnippet: String): String {
        val normalized = rawSnippet
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isBlank()) return ""
        val payload = "$sourceId|$amountCents|$normalized"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun merchantsLikelyMatch(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if (a.length >= 4 && b.contains(a)) return true
        if (b.length >= 4 && a.contains(b)) return true

        val tokensA = meaningfulTokens(a)
        val tokensB = meaningfulTokens(b)
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false

        val overlap = tokensA.intersect(tokensB).size
        val minSize = minOf(tokensA.size, tokensB.size)
        return overlap > 0 && overlap * 2 >= minSize
    }

    private fun isGenericMerchant(merchantNorm: String): Boolean {
        return merchantNorm.isBlank() || merchantNorm.endsWith(" payment") || merchantNorm == "payment"
    }

    private fun meaningfulTokens(normalized: String): Set<String> {
        val stopWords = setOf("the", "and", "for", "from", "payment", "transfer", "wallet", "ewallet", "bank", "pay")
        return normalized
            .split(" ")
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()
    }
}
