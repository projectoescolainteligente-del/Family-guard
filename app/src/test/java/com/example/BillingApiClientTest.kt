package com.example

import com.example.data.model.AccountStatus
import com.example.data.model.BILLING_AMOUNT_MZN
import com.example.data.model.BILLING_CURRENCY
import com.example.data.model.BILLING_DURATION_DAYS
import com.example.data.model.BILLING_PLAN_ID
import com.example.data.model.BillingPaymentMethod
import com.example.data.model.BillingSubscription
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.remote.BILLING_CHECKOUT_ENABLED
import com.example.data.remote.BILLING_WORKER_BASE_URL
import com.example.data.remote.BillingApiClient
import com.example.data.remote.BillingApiResult
import com.example.data.remote.BillingServerStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingApiClientTest {

    @Test
    fun `authorized live checkout uses HTTPS worker and exact 200 MZN 30d individual plan`() {
        assertTrue(BILLING_CHECKOUT_ENABLED)
        assertEquals("https://steep-disk-42e2.masquil0000.workers.dev", BILLING_WORKER_BASE_URL)
        assertTrue(BILLING_WORKER_BASE_URL.startsWith("https://"))
        assertEquals("individual_200mzn_30d", BILLING_PLAN_ID)
        assertEquals(200, BILLING_AMOUNT_MZN)
        assertEquals("MZN", BILLING_CURRENCY)
        assertEquals(30, BILLING_DURATION_DAYS)
    }

    @Test
    fun `BillingServerStatus allows live checkout only when all server invariants match`() {
        val valid = BillingServerStatus(
            serverOnline = true,
            configured = true,
            livePaymentsEnabled = true,
            rateLimiterConfigured = true,
            price = 200,
            currency = "MZN",
            validityDays = 30,
            mode = "individual"
        )
        assertTrue(valid.canAcceptLiveCheckout)
        assertFalse(valid.copy(livePaymentsEnabled = false).canAcceptLiveCheckout)
        assertFalse(valid.copy(configured = false).canAcceptLiveCheckout)
        assertFalse(valid.copy(serverOnline = false).canAcceptLiveCheckout)
        assertFalse(valid.copy(price = 100).canAcceptLiveCheckout)
        assertFalse(valid.copy(price = 50).canAcceptLiveCheckout)
        assertFalse(valid.copy(currency = "USD").canAcceptLiveCheckout)
        assertFalse(valid.copy(validityDays = 60).canAcceptLiveCheckout)
        assertFalse(valid.copy(mode = "family").canAcceptLiveCheckout)
    }

    @Test
    fun `createCheckout returns Disabled when live payments are off without requesting auth token`() = runBlocking {
        var tokenRequested = false
        val client = BillingApiClient(
            checkoutEnabled = false,
            idTokenProvider = {
                tokenRequested = true
                "should-not-be-used"
            }
        )
        val result = client.createCheckout(
            provider = BillingPaymentMethod.MPESA,
            phoneDigits = "841234567",
            idempotencyKey = "11111111-1111-4111-8111-111111111111"
        )
        assertTrue(result is BillingApiResult.Disabled)
        assertFalse(tokenRequested)
    }

    @Test
    fun `getSubscription and getOrder reject missing or invalid auth tokens`() = runBlocking {
        val noTokenClient = BillingApiClient(
            checkoutEnabled = false,
            idTokenProvider = { null }
        )
        assertTrue(noTokenClient.getSubscription() is BillingApiResult.AuthError)
        assertTrue(noTokenClient.getOrder("ord_001") is BillingApiResult.AuthError)

        val blankTokenClient = BillingApiClient(
            checkoutEnabled = false,
            idTokenProvider = { "   " }
        )
        assertTrue(blankTokenClient.getSubscription() is BillingApiResult.AuthError)
    }

    @Test
    fun `getOrder rejects invalid order ids including path traversal`() = runBlocking {
        val client = BillingApiClient(
            checkoutEnabled = false,
            idTokenProvider = { "fake-token" }
        )
        val traversal = client.getOrder("../secret")
        assertTrue(traversal is BillingApiResult.HttpError)
        assertEquals(400, (traversal as BillingApiResult.HttpError).code)

        val empty = client.getOrder("   ")
        assertTrue(empty is BillingApiResult.HttpError)
        assertEquals(400, (empty as BillingApiResult.HttpError).code)
    }

    @Test
    fun `mapWorkerErrorMessage translates real worker error codes to Portuguese`() {
        val client = BillingApiClient(checkoutEnabled = false, idTokenProvider = { null })
        assertTrue(client.mapWorkerErrorMessage(503, "live_payments_disabled").contains("desactivados", ignoreCase = true))
        assertTrue(client.mapWorkerErrorMessage(401, "authentication_required").contains("Sessão", ignoreCase = true))
        assertTrue(client.mapWorkerErrorMessage(401, "invalid_auth").contains("inválida", ignoreCase = true))
        assertTrue(client.mapWorkerErrorMessage(404, "order_not_found").contains("não encontrado", ignoreCase = true))
        assertTrue(client.mapWorkerErrorMessage(429, "rate_limited").contains("6 por minuto", ignoreCase = true))
        assertTrue(client.mapWorkerErrorMessage(403, "account_suspended").contains("suspensa", ignoreCase = true))
        assertTrue(client.mapWorkerErrorMessage(403, "guardian_required").contains("encarregados", ignoreCase = true))
        assertFalse(client.mapWorkerErrorMessage(503, "live_payments_disabled").contains("_"))
    }

    @Test
    fun `individual billing eligibility and paid subscription validity are accurate`() {
        val now = 1_700_000_000_000L
        val activePaid = BillingSubscription(
            userId = "guardian_a",
            status = "ACTIVE",
            currentPeriodStartMs = now - 10_000L,
            paidUntilMs = now + 10L * 86_400_000L
        )
        val expiredPaid = activePaid.copy(paidUntilMs = now - 1_000L)
        assertTrue(activePaid.isActivePaid(now))
        assertFalse(expiredPaid.isActivePaid(now))

        val suspendedParent = UserProfile(
            userId = "parent_s",
            role = UserRole.PARENT.name,
            accountStatus = AccountStatus.SUSPENDED.name
        )
        val childAccount = UserProfile(
            userId = "child_1",
            role = UserRole.CHILD.name,
            accountStatus = AccountStatus.TRIAL.name
        )
        val missingTrialEnd = UserProfile(
            userId = "parent_no_end",
            role = UserRole.PARENT.name,
            accountStatus = AccountStatus.TRIAL.name,
            trialEndsAtMs = null
        )
        val activeTrial = missingTrialEnd.copy(trialEndsAtMs = now + 86_400_000L)
        assertTrue(suspendedParent.isSuspended())
        assertEquals(UserRole.CHILD.name, childAccount.role)
        assertFalse(missingTrialEnd.canViewNotifications(now))
        assertTrue(activeTrial.canViewNotifications(now))
    }
}
