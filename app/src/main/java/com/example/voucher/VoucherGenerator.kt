package com.example.voucher

import com.example.data.db.VoucherBatchEntity
import com.example.data.db.VoucherEntity
import java.security.SecureRandom

enum class PasswordPattern(val label: String, val charset: String) {
    NUMERIC("Digits (0-9)", "0123456789"),
    ALPHANUM("Alphanumeric", "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"),
    ALPHA_LOWER("Lowercase (a-z)", "abcdefghijkmnopqrstuvwxyz"),
    ALPHA_UPPER("Uppercase (A-Z)", "ABCDEFGHJKLMNPQRSTUVWXYZ")
}

data class VoucherGenerationRequest(
    val batchName: String,
    val count: Int,
    val prefix: String,
    val passwordPattern: PasswordPattern,
    val passwordLength: Int,
    val sameUserAndPassword: Boolean,
    val profileName: String,
    val durationLabel: String,
    val validityLabel: String,
    val rateLimit: String,
    val dataLimitBytes: Long,
    val sharedUsers: Int,
    val price: String,
    val targetMode: String,
    val targetRouterId: Long? = null
)

data class GeneratedBatchResult(
    val batch: VoucherBatchEntity,
    val vouchers: List<VoucherEntity>
)

object VoucherGenerator {
    private val secureRandom = SecureRandom()

    fun generate(
        request: VoucherGenerationRequest,
        existingUsernames: Set<String>
    ): Result<GeneratedBatchResult> {
        val cleanBatch = request.batchName.trim()
        if (cleanBatch.isEmpty()) return Result.failure(IllegalArgumentException("Batch name is required"))
        val count = request.count.coerceIn(1, 2000)
        val pwLen = request.passwordLength.coerceIn(4, 16)
        val prefix = request.prefix.trim().uppercase().take(8)
        val charset = request.passwordPattern.charset

        val reserved = existingUsernames.map { it.lowercase() }.toMutableSet()
        val cards = ArrayList<VoucherEntity>(count)
        val maxAttempts = count * 30
        var attempts = 0

        while (cards.size < count && attempts < maxAttempts) {
            attempts++
            val userBody = randomString(charset, pwLen.coerceAtLeast(5))
            val username = if (prefix.isNotEmpty()) "$prefix$userBody" else userBody
            if (!reserved.add(username.lowercase())) continue
            val password = if (request.sameUserAndPassword) username else randomString(charset, pwLen)
            cards += VoucherEntity(
                batchId = 0,
                batchName = cleanBatch,
                username = username,
                password = password,
                profileName = request.profileName.ifBlank { "default" },
                durationLabel = request.durationLabel.ifBlank { "1h" },
                validityLabel = request.validityLabel.ifBlank { "1d" },
                rateLimit = request.rateLimit.ifBlank { "2M/5M" },
                dataLimitBytes = request.dataLimitBytes.coerceAtLeast(0L),
                sharedUsers = request.sharedUsers.coerceIn(1, 50),
                price = request.price.trim(),
                status = "UNUSED",
                routerSyncState = if (request.targetMode == "REAL") "LOCAL_ONLY" else "LOCAL_ONLY"
            )
        }

        if (cards.size < count) {
            return Result.failure(IllegalStateException("Could not generate $count unique codes; try a longer code length or different prefix."))
        }

        val batch = VoucherBatchEntity(
            name = cleanBatch,
            profileName = request.profileName.ifBlank { "default" },
            prefix = prefix,
            count = cards.size,
            durationLabel = request.durationLabel.ifBlank { "1h" },
            rateLimit = request.rateLimit.ifBlank { "2M/5M" },
            dataLimitBytes = request.dataLimitBytes.coerceAtLeast(0L),
            price = request.price.trim(),
            sharedUsers = request.sharedUsers.coerceIn(1, 50),
            targetMode = request.targetMode,
            targetRouterId = request.targetRouterId
        )
        return Result.success(GeneratedBatchResult(batch, cards))
    }

    private fun randomString(charset: String, length: Int): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(charset[secureRandom.nextInt(charset.length)])
        }
        return sb.toString()
    }
}
