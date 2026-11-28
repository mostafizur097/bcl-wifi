package com.nrsuite.pro.core.security

/**
 * Privacy-conscious log sanitizer that redacts private keys, passwords, and bearer tokens
 * before persisting any runtime or session logs.
 */
object LogSanitizer {
    private val pemPrivateKeyRegex = Regex(
        "-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z0-9 ]*PRIVATE KEY-----",
        RegexOption.IGNORE_CASE
    )
    private val secretAssignmentRegex = Regex(
        "(?i)(password|passphrase|secret|token|apikey|api_key|private_key)\\s*[:=]\\s*\\S+"
    )
    private val bearerRegex = Regex("(?i)Bearer\\s+[A-Za-z0-9\\-._~+/]+=*")

    fun redact(input: String): String {
        var result = input.replace(pemPrivateKeyRegex, "[REDACTED_PRIVATE_KEY]")
        result = result.replace(secretAssignmentRegex) { match ->
            val key = match.groupValues.getOrNull(1).orEmpty()
            "$key=[REDACTED]"
        }
        result = result.replace(bearerRegex, "Bearer [REDACTED]")
        return result
    }
}
