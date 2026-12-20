package com.example.security

/**
 * Filters out sensitive notification contents (passwords, OTP/2FA codes, banking codes, card data)
 * before storing, syncing, or sending explicitly authorized previews to parents or AI analysis.
 */
object SensitiveDataFilter {

    private val SENSITIVE_KEYWORDS = listOf(
        "palavra-passe", "palavra passe", "password", "senha", "pin",
        "código de verificação", "codigo de verificacao", "verification code",
        "otp", "2fa", "código bancário", "codigo bancario", "mb way", "mbway",
        "iban", "cartão", "cartao", "cvv", "saldo", "transferência", "transferencia",
        "autenticação", "autenticacao", "token", "chave móvel", "chave movel",
        "login code", "security code", "one-time"
    )

    private val LONG_CODE_REGEX = Regex("\\b\\d{4,8}\\b")
    private val CARD_REGEX = Regex("\\b(?:\\d[ -]*?){13,16}\\b")

    data class FilterResult(
        val safePreview: String,
        val wasFiltered: Boolean
    )

    fun sanitizeNotification(rawText: String, includePreview: Boolean = false): FilterResult {
        val normalized = rawText.trim()
        if (normalized.isEmpty()) {
            return FilterResult(
                safePreview = "Nova notificação recebida (sem conteúdo partilhado).",
                wasFiltered = false
            )
        }

        val lower = normalized.lowercase()
        val hasKeyword = SENSITIVE_KEYWORDS.any { lower.contains(it) }
        val hasCardNumber = CARD_REGEX.containsMatchIn(normalized)
        val hasOtpCode = LONG_CODE_REGEX.containsMatchIn(normalized) &&
            (lower.contains("cód") || lower.contains("cod") || lower.contains("code") ||
                lower.contains("use") || lower.contains("verif") || lower.contains("sms"))

        if (hasKeyword || hasCardNumber || hasOtpCode) {
            return FilterResult(
                safePreview = "Conteúdo protegido automaticamente (dados sensíveis excluídos).",
                wasFiltered = true
            )
        }

        if (!includePreview) {
            return FilterResult(
                safePreview = "Notificação registada (pré-visualização desactivada por privacidade).",
                wasFiltered = false
            )
        }

        val trimmed = if (normalized.length > 180) normalized.take(177) + "..." else normalized
        return FilterResult(
            safePreview = trimmed,
            wasFiltered = false
        )
    }

    fun isPotentiallySensitiveText(text: String): Boolean {
        val lower = text.lowercase()
        return SENSITIVE_KEYWORDS.any { lower.contains(it) } || CARD_REGEX.containsMatchIn(text)
    }
}
