package com.example

import com.example.security.SensitiveDataFilter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveDataFilterTest {

    @Test
    fun blocksVerificationAndBankingCodes() {
        val otp = SensitiveDataFilter.sanitizeNotification(
            "O seu código de verificação é 482913",
            includePreview = true
        )
        assertTrue(otp.wasFiltered)
        assertFalse(otp.safePreview.contains("482913"))

        val mbway = SensitiveDataFilter.sanitizeNotification(
            "MB Way: transferência de 50 euros",
            includePreview = true
        )
        assertTrue(mbway.wasFiltered)
    }

    @Test
    fun allowsNonSensitiveNotificationWithoutPreviewByDefault() {
        val res = SensitiveDataFilter.sanitizeNotification(
            "Olá! Já cheguei ao treino de futebol.",
            includePreview = false
        )
        assertFalse(res.wasFiltered)
        assertFalse(res.safePreview.contains("futebol"))
    }

    @Test
    fun allowsNonSensitivePreviewWhenExplicitlyAuthorized() {
        val res = SensitiveDataFilter.sanitizeNotification(
            "Olá! Já cheguei ao treino de futebol.",
            includePreview = true
        )
        assertFalse(res.wasFiltered)
        assertTrue(res.safePreview.contains("futebol"))
    }
}
