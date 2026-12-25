package com.example.network

import com.example.domain.model.*

object RouterClientFactory {
    fun create(config: RouterConnectionConfig): RouterClient {
        return when (config.protocol) {
            RouterProtocol.REST_HTTPS, RouterProtocol.REST_HTTP -> MikroTikRestClient(config)
            RouterProtocol.API_SSL, RouterProtocol.API_TCP -> MikroTikApiProtocolClient(config)
        }
    }
}

/**
 * Safely pushes hotspot vouchers to a real MikroTik router one by one,
 * checking existing router usernames first to prevent duplicates and
 * reporting exact per-card sync outcomes (never claiming partial failures succeeded).
 */
suspend fun pushVouchersSafely(
    client: RouterClient,
    vouchers: List<HotspotUser>
): Result<List<VoucherPushResult>> {
    val existingRes = client.fetchHotspotUsers()
    if (existingRes.isFailure) {
        return Result.failure(existingRes.exceptionOrNull() ?: RouterException("Cannot read existing Hotspot users"))
    }
    val existingNames = existingRes.getOrThrow().map { it.name.lowercase() }.toMutableSet()
    val results = mutableListOf<VoucherPushResult>()
    for (v in vouchers) {
        if (!existingNames.add(v.name.lowercase())) {
            results += VoucherPushResult(v.name, success = false, skippedDuplicate = true, error = "Already exists on router")
            continue
        }
        val addRes = client.addHotspotUser(v)
        if (addRes.isSuccess) {
            results += VoucherPushResult(v.name, success = true)
        } else {
            results += VoucherPushResult(v.name, success = false, error = addRes.exceptionOrNull()?.message ?: "Add failed")
        }
    }
    return Result.success(results)
}
