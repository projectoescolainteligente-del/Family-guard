package com.example.data.remote

import com.example.data.model.BILLING_AMOUNT_MZN
import com.example.data.model.BILLING_CURRENCY
import com.example.data.model.BILLING_DURATION_DAYS
import com.example.data.model.BILLING_PLAN_ID
import com.example.data.model.BillingPaymentMethod
import com.example.data.model.findBillingPlan
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

const val BILLING_WORKER_BASE_URL = "https://steep-disk-42e2.masquil0000.workers.dev"

/**
 * Live payment checkout is authorized, but the UI and ViewModel still require
 * the Worker root status to confirm `livePaymentsEnabled == true` and eligible guardian status.
 */
const val BILLING_CHECKOUT_ENABLED = true

sealed interface BillingApiResult<out T> {
    data class Success<T>(val data: T) : BillingApiResult<T>
    data class Disabled(val message: String) : BillingApiResult<Nothing>
    data class HttpError(val code: Int, val message: String, val rawCode: String = "") : BillingApiResult<Nothing>
    data class NetworkError(val message: String) : BillingApiResult<Nothing>
    data class AuthError(val message: String) : BillingApiResult<Nothing>
}

data class BillingCheckoutResponse(
    val orderId: String,
    val status: String,
    val amountMzn: Int,
    val currency: String,
    val durationDays: Int,
    val provider: String,
    val idempotencyKey: String
)

data class BillingOrderStatusResponse(
    val orderId: String,
    val status: String,
    val provider: String,
    val amountMzn: Int,
    val currency: String,
    val durationDays: Int,
    val externalReference: String?,
    val paidAtMs: Long?,
    val periodStartMs: Long?,
    val periodEndMs: Long?,
    val failureReason: String?
)

data class BillingSubscriptionResponse(
    val userId: String,
    val status: String,
    val planId: String,
    val amountMzn: Int,
    val currency: String,
    val durationDays: Int,
    val currentPeriodStartMs: Long,
    val paidUntilMs: Long,
    val lastOrderId: String?,
    val paymentMethod: String?
)

data class BillingServerStatus(
    val serverOnline: Boolean,
    val configured: Boolean,
    val livePaymentsEnabled: Boolean,
    val rateLimiterConfigured: Boolean,
    val price: Int,
    val currency: String,
    val validityDays: Int,
    val mode: String
) {
    val canAcceptLiveCheckout: Boolean
        get() = serverOnline &&
            configured &&
            livePaymentsEnabled &&
            price == BILLING_AMOUNT_MZN &&
            currency.equals(BILLING_CURRENCY, ignoreCase = true) &&
            validityDays == BILLING_DURATION_DAYS &&
            mode.equals("individual", ignoreCase = true)
}

/**
 * Prepared client for the Family Guard Cloudflare Billing Worker.
 *
 * Security invariants:
 * - Contains NO payment gateway credentials, Merchant ID, or technical service UID.
 * - Authenticates every request with the signed-in Google user's Firebase ID Token.
 * - Enforces HTTPS and disables redirects so bearer tokens are never forwarded.
 * - Gates real payment initiation behind [BILLING_CHECKOUT_ENABLED].
 */
class BillingApiClient(
    private val baseUrl: String = BILLING_WORKER_BASE_URL,
    private val checkoutEnabled: Boolean = BILLING_CHECKOUT_ENABLED,
    private val idTokenProvider: suspend () -> String? = {
        Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
    }
) {
    private val validOrderIdRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    private val validMozPhoneRegex = Regex("^\\+2588[2-7]\\d{7}$")
    private val validUuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /**
     * Reads public server readiness from GET / to confirm `livePaymentsEnabled == true`,
     * price (200 MZN), validity (30 days), and `mode == "individual"` before enabling checkout.
     */
    suspend fun getServerStatus(): BillingApiResult<BillingServerStatus> = withContext(Dispatchers.IO) {
        val url = try {
            URL("${baseUrl.trimEnd('/')}/")
        } catch (e: Exception) {
            return@withContext BillingApiResult.NetworkError("Endereço de facturação inválido.")
        }
        if (!url.protocol.equals("https", ignoreCase = true)) {
            return@withContext BillingApiResult.NetworkError("Apenas ligações HTTPS são permitidas.")
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()
            if (code !in 200..299) {
                return@withContext BillingApiResult.HttpError(code, defaultHttpMessage(code))
            }
            val json = JSONObject(rawResponse)
            BillingApiResult.Success(
                BillingServerStatus(
                    serverOnline = json.optString("server").equals("Online", ignoreCase = true),
                    configured = json.optBoolean("configured", false),
                    livePaymentsEnabled = json.optBoolean("livePaymentsEnabled", false),
                    rateLimiterConfigured = json.optBoolean("rateLimiterConfigured", false),
                    price = json.optInt("price", 0),
                    currency = json.optString("currency", ""),
                    validityDays = json.optInt("validityDays", 0),
                    mode = json.optString("mode", "")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BillingApiResult.NetworkError("Falha ao verificar servidor.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun createCheckout(
        provider: BillingPaymentMethod,
        phoneDigits: String,
        idempotencyKey: String,
        planId: String = BILLING_PLAN_ID
    ): BillingApiResult<BillingCheckoutResponse> {
        if (!checkoutEnabled) {
            return BillingApiResult.Disabled(
                "Pagamentos desactivados."
            )
        }
        val selectedPlan = findBillingPlan(planId)
            ?: return BillingApiResult.HttpError(400, "Plano inválido.")
        if (!provider.selectable) {
            return BillingApiResult.HttpError(400, "Escolha M-Pesa, e-Mola ou mKesh.")
        }
        val normalizedPhone = "+258${phoneDigits.filter(Char::isDigit)}"
        if (!validMozPhoneRegex.matches(normalizedPhone)) {
            return BillingApiResult.HttpError(400, "Número inválido (82–87).")
        }
        if (!validUuidRegex.matches(idempotencyKey)) {
            return BillingApiResult.HttpError(400, "Chave inválida.")
        }

        val body = JSONObject().apply {
            put("provider", provider.name)
            put("phoneNumber", normalizedPhone)
            put("planId", selectedPlan.planId)
            put("idempotencyKey", idempotencyKey)
        }

        return executeJsonRequest(
            method = "POST",
            path = "/v1/billing/checkout",
            bodyJson = body,
            extraHeaders = mapOf("Idempotency-Key" to idempotencyKey)
        ) { json ->
            val orderId = json.optString("orderId").ifBlank { json.optString("id") }
            BillingCheckoutResponse(
                orderId = orderId,
                status = json.optString("status", "PENDING"),
                amountMzn = json.optInt("amountMzn", selectedPlan.amountMzn),
                currency = json.optString("currency", BILLING_CURRENCY),
                durationDays = json.optInt("durationDays", selectedPlan.durationDays),
                provider = json.optString("provider", provider.name),
                idempotencyKey = idempotencyKey
            )
        }
    }

    suspend fun getOrder(orderId: String): BillingApiResult<BillingOrderStatusResponse> {
        val trimmed = orderId.trim()
        if (!validOrderIdRegex.matches(trimmed)) {
            return BillingApiResult.HttpError(400, "Pedido inválido.")
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return executeJsonRequest(
            method = "GET",
            path = "/v1/billing/orders/$encoded"
        ) { json ->
            BillingOrderStatusResponse(
                orderId = json.optString("orderId", trimmed),
                status = json.optString("status", "PENDING"),
                provider = json.optString("provider", BillingPaymentMethod.NONE.name),
                amountMzn = json.optInt("amountMzn", BILLING_AMOUNT_MZN),
                currency = json.optString("currency", BILLING_CURRENCY),
                durationDays = json.optInt("durationDays", BILLING_DURATION_DAYS),
                externalReference = json.optStringOrNull("externalReference"),
                paidAtMs = json.optLongOrNull("paidAtMs"),
                periodStartMs = json.optLongOrNull("periodStartMs"),
                periodEndMs = json.optLongOrNull("periodEndMs"),
                failureReason = json.optStringOrNull("failureReason")
            )
        }
    }

    suspend fun getSubscription(): BillingApiResult<BillingSubscriptionResponse> {
        return executeJsonRequest(
            method = "GET",
            path = "/v1/billing/subscription"
        ) { json ->
            BillingSubscriptionResponse(
                userId = json.optString("userId", ""),
                status = json.optString("status", "EXPIRED"),
                planId = json.optString("planId", BILLING_PLAN_ID),
                amountMzn = json.optInt("amountMzn", BILLING_AMOUNT_MZN),
                currency = json.optString("currency", BILLING_CURRENCY),
                durationDays = json.optInt("durationDays", BILLING_DURATION_DAYS),
                currentPeriodStartMs = json.optLong("currentPeriodStartMs", 0L),
                paidUntilMs = json.optLong("paidUntilMs", 0L),
                lastOrderId = json.optStringOrNull("lastOrderId"),
                paymentMethod = json.optStringOrNull("paymentMethod")
            )
        }
    }

    private suspend fun <T> executeJsonRequest(
        method: String,
        path: String,
        bodyJson: JSONObject? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        parser: (JSONObject) -> T
    ): BillingApiResult<T> = withContext(Dispatchers.IO) {
        val token = try {
            idTokenProvider()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext BillingApiResult.AuthError(
                "Erro na sessão Google."
            )
        }
        if (token.isNullOrBlank()) {
            return@withContext BillingApiResult.AuthError(
                "Inicie sessão com Google."
            )
        }

        val fullUrl = "${baseUrl.trimEnd('/')}$path"
        val url = try {
            URL(fullUrl)
        } catch (e: Exception) {
            return@withContext BillingApiResult.NetworkError("Endereço inválido.")
        }
        if (!url.protocol.equals("https", ignoreCase = true)) {
            return@withContext BillingApiResult.NetworkError("Ligação insegura bloqueada.")
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 45_000
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                if (bodyJson != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(bodyJson.toString())
                        writer.flush()
                    }
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()

            if (code in 200..299) {
                val json = if (rawResponse.isBlank()) JSONObject() else JSONObject(rawResponse)
                BillingApiResult.Success(parser(json))
            } else {
                val rawServerError = try {
                    JSONObject(rawResponse).optString("error")
                        .ifBlank { JSONObject(rawResponse).optString("message") }
                } catch (_: Exception) {
                    ""
                }
                BillingApiResult.HttpError(code, mapWorkerErrorMessage(code, rawServerError), rawServerError.trim().lowercase())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            BillingApiResult.NetworkError(
                "Servidor lento. Actualize o estado."
            )
        } catch (e: Exception) {
            BillingApiResult.NetworkError(
                "Sem ligação ao servidor."
            )
        } finally {
            conn?.disconnect()
        }
    }

    internal fun mapWorkerErrorMessage(code: Int, rawError: String): String {
        return when (rawError.trim().lowercase()) {
            "live_payments_disabled" ->
                "Pagamentos desactivados."
            "authentication_required" ->
                "Sessão necessária."
            "invalid_auth" ->
                "Sessão inválida. Entre novamente."
            "order_not_found" ->
                "Pedido não encontrado."
            "not_found" ->
                "Serviço não encontrado."
            "rate_limited", "too_many_requests", "try_again_later" ->
                "Muitos pedidos (máx. 6 por minuto)."
            "account_suspended" ->
                "Conta suspensa."
            "guardian_required", "not_eligible", "forbidden" ->
                "Apenas encarregados elegíveis."
            "idempotency_conflict", "pay_idempotency_conflict" ->
                "Pedido já enviado. Actualize o estado."
            "pending_checkout_exists" ->
                "Já existe pagamento pendente."
            "unresolved_order_review", "legacy_order_review_required" ->
                "Pedido anterior em revisão."
            "pay_checkout_unresolved_retry_same_key" ->
                "Confirmação pendente. Actualize."
            "pay_merchant_not_active" ->
                "Pagamento indisponível."
            "invalid_phone_for_provider" ->
                "Prefixo inválido para este método."
            "invalid_request", "pay_request_rejected" ->
                "Pedido recusado. Tente em 1 min."
            "invalid_checkout_request", "invalid_provider_or_phone" ->
                "Dados inválidos. Confira o número."
            "pay_auth_failed" ->
                "Falha no servidor PAY."
            "pay_query_failed", "payment_verification_failed", "payment_reference_missing", "unknown_pay_state" ->
                "Falha ao confirmar. Actualize."
            "auth_lookup_failed" ->
                "Falha ao validar sessão."
            "firestore_access_failed", "write_conflict", "atomic_commit_retry" ->
                "Serviço ocupado. Tente novamente."
            "billing_not_configured", "rate_limit_not_configured" ->
                "Pagamentos em manutenção."
            "order_history_review_required", "refund_manual_review" ->
                "Conta em revisão. Contacte suporte."
            else -> if (rawError.trim().lowercase().startsWith("billing_auth_")) {
                "Serviço indisponível."
            } else {
                defaultHttpMessage(code)
            }
        }
    }

    private fun defaultHttpMessage(code: Int): String = when (code) {
        401 -> "Sessão inválida."
        403 -> "Acesso negado."
        404 -> "Não encontrado."
        409 -> "Pedido já em curso."
        429 -> "Muitos pedidos. Aguarde."
        503 -> "Serviço indisponível."
        else -> "Erro no pagamento (HTTP $code)."
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (has(key) && !isNull(key)) optLong(key) else null
}
