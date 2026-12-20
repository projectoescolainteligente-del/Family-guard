package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom

object ChildLockHelper {
    private const val PREFIX = "sha256"
    private const val MIN_LENGTH = 4
    private const val MAX_LENGTH = 24
    private val secureRandom = SecureRandom()

    fun isValidPassword(rawPassword: String): Boolean {
        val trimmed = rawPassword.trim()
        return trimmed.length in MIN_LENGTH..MAX_LENGTH
    }

    fun hashPassword(rawPassword: String): String {
        val normalized = rawPassword.trim()
        require(normalized.length in MIN_LENGTH..MAX_LENGTH) {
            "A senha deve ter entre $MIN_LENGTH e $MAX_LENGTH caracteres."
        }
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        val saltHex = salt.toHex()
        val digestHex = computeDigestHex(saltHex, normalized)
        return "$PREFIX\$$saltHex\$$digestHex"
    }

    fun verifyPassword(rawPassword: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        val normalized = rawPassword.trim()
        if (normalized.isEmpty()) return false
        val parts = storedHash.split("$")
        if (parts.size != 3 || parts[0] != PREFIX) return false
        val saltHex = parts[1]
        val expectedHex = parts[2]
        if (saltHex.isEmpty() || expectedHex.isEmpty()) return false
        val actualBytes = computeDigestHex(saltHex, normalized).toByteArray(Charsets.UTF_8)
        val expectedBytes = expectedHex.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    private fun computeDigestHex(saltHex: String, normalizedPassword: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val input = "$saltHex:$normalizedPassword".toByteArray(Charsets.UTF_8)
        return md.digest(input).toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }
}
