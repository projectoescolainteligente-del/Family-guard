package com.example

import com.example.data.model.ChildProfile
import com.example.data.model.UserRole
import com.example.ui.findUnpairedChild
import com.example.ui.isNotificationsAllowedForRole
import com.example.ui.isTrialAddBlocked
import com.example.ui.screens.extractPairingCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingCodeExtractTest {

    @Test
    fun keepsCleanSixCharCode() {
        assertEquals("FG92K4", extractPairingCode("FG92K4"))
    }

    @Test
    fun normalizesLowercaseSpacesAndPunctuation() {
        assertEquals("FG92K4", extractPairingCode("  fg 92-k4  "))
    }

    @Test
    fun extractsCodeFromQrPayload() {
        assertEquals("AB12CD", extractPairingCode("FAMILYGUARD:ab12cd:child_123"))
        assertEquals("XY89ZW", extractPairingCode("familyguard:xy-89 zw:c9"))
    }

    @Test
    fun truncatesOverlongInputToSixCharacters() {
        assertEquals("ABCDEF", extractPairingCode("ABCDEFGH123"))
    }

    @Test
    fun returnsEmptyForBlankOrSymbolOnlyInput() {
        assertEquals("", extractPairingCode("   "))
        assertEquals("", extractPairingCode("---"))
        assertEquals("", extractPairingCode("FAMILYGUARD:"))
    }

    @Test
    fun findUnpairedChildDetectsNullOrBlankDeviceUid() {
        val paired = ChildProfile(id = "c1", name = "Ana", linkedDeviceUid = "dev_123")
        val unpairedNull = ChildProfile(id = "c2", name = "Bruno", linkedDeviceUid = null)
        val unpairedBlank = ChildProfile(id = "c3", name = "Carla", linkedDeviceUid = "   ")

        assertNull(findUnpairedChild(emptyList()))
        assertNull(findUnpairedChild(listOf(paired)))
        assertEquals("c2", findUnpairedChild(listOf(paired, unpairedNull))?.id)
        assertEquals("c3", findUnpairedChild(listOf(paired, unpairedBlank))?.id)
    }

    @Test
    fun trialAllowsFirstProfileThenBlocksAdditionalProfiles() {
        val child = ChildProfile(id = "c1", name = "Ana", linkedDeviceUid = "dev_123")

        assertFalse(isTrialAddBlocked(isTrialRestricted = true, children = emptyList()))
        assertTrue(isTrialAddBlocked(isTrialRestricted = true, children = listOf(child)))
        assertFalse(isTrialAddBlocked(isTrialRestricted = false, children = listOf(child)))
    }

    @Test
    fun notificationsAllowedOnlyInParentMode() {
        assertTrue(isNotificationsAllowedForRole(UserRole.PARENT))
        assertFalse(isNotificationsAllowedForRole(UserRole.CHILD))
    }
}
