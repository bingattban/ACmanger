package com.najimwifi.app.backup

import org.json.JSONObject

internal enum class DriveFailureReason {
    API_DISABLED, SCOPE_INSUFFICIENT, ACCOUNT_POLICY, QUOTA, UNKNOWN
}

internal fun classifyDriveFailureReasons(reasons: Iterable<String>): DriveFailureReason {
    val known = reasons.toSet()
    return when {
        known.any { it in setOf("accessNotConfigured", "SERVICE_DISABLED", "API_DISABLED") } -> DriveFailureReason.API_DISABLED
        known.any { it in setOf("insufficientPermissions", "ACCESS_TOKEN_SCOPE_INSUFFICIENT") } -> DriveFailureReason.SCOPE_INSUFFICIENT
        known.any { it in setOf("domainPolicy", "ORG_RESTRICTION_VIOLATION", "appNotAuthorizedToFile", "insufficientFilePermissions") } -> DriveFailureReason.ACCOUNT_POLICY
        known.any { it in setOf("rateLimitExceeded", "userRateLimitExceeded", "dailyLimitExceeded", "quotaExceeded", "storageQuotaExceeded", "RATE_LIMIT_EXCEEDED") } -> DriveFailureReason.QUOTA
        else -> DriveFailureReason.UNKNOWN
    }
}

internal fun parseDriveFailureReason(payload: String): DriveFailureReason {
    val error = runCatching { JSONObject(payload).optJSONObject("error") }.getOrNull()
        ?: return DriveFailureReason.UNKNOWN
    val reasons = mutableListOf<String>()
    for (key in listOf("errors", "details")) {
        val entries = error.optJSONArray(key) ?: continue
        for (index in 0 until entries.length()) {
            entries.optJSONObject(index)?.optString("reason")?.let(reasons::add)
        }
    }
    return classifyDriveFailureReasons(reasons)
}
