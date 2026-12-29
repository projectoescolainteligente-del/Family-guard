package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.BILLING_AMOUNT_MZN
import com.example.data.model.BILLING_DURATION_DAYS
import com.example.data.model.BillingOrder
import com.example.data.model.BillingOrderStatus
import com.example.data.model.BillingPaymentMethod
import com.example.data.model.BillingSubscription
import com.example.data.model.UserProfile
import com.example.data.remote.BILLING_CHECKOUT_ENABLED
import com.example.ui.components.EmptyState
import com.example.ui.components.LoadingState
import com.example.ui.components.PaymentMethodSelector
import com.example.ui.components.PremiumCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.SubscriptionCard
import com.example.ui.components.paymentStatusColor
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SkyGlow
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper

@Composable
fun BillingRenewalSection(
    userProfile: UserProfile?,
    subscription: BillingSubscription?,
    orders: List<BillingOrder>,
    isCoGuardian: Boolean = false,
    isServerLive: Boolean = false,
    isEligibleForCheckout: Boolean = false,
    isBusy: Boolean = false,
    pendingIdempotencyKey: String? = null,
    pendingOrderId: String? = null,
    onCheckServerStatus: (() -> Unit)? = null,
    onStartCheckout: ((BillingPaymentMethod, String) -> Unit)? = null,
    onRefreshWorkerStatus: (() -> Unit)? = null,
    onClearPendingAttempt: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onCheckServerStatus?.invoke()
    }

    val nowMs = System.currentTimeMillis()
    var selectedMethod by remember { mutableStateOf(BillingPaymentMethod.MPESA) }
    var phoneDigits by remember { mutableStateOf("") }

    val isTrialActive = userProfile?.accountStatus == AccountStatus.TRIAL.name &&
        !userProfile.isTrialExpired(nowMs)
    val isManualActive = userProfile?.accountStatus == AccountStatus.ACTIVE.name
    val isPaidActive = subscription?.isActivePaid(nowMs) == true
    val paidDaysLeft = subscription?.remainingPaidDays(nowMs) ?: 0
    val trialDaysLeft = userProfile?.remainingTrialDays(nowMs) ?: 0

    val expectedPrefixesLabel = when (selectedMethod) {
        BillingPaymentMethod.MPESA -> "84 ou 85"
        BillingPaymentMethod.EMOLA -> "86 ou 87"
        BillingPaymentMethod.MKESH -> "82 ou 83"
        else -> "82–87"
    }
    val validMozPhone = remember(phoneDigits, selectedMethod) {
        when (selectedMethod) {
            BillingPaymentMethod.MPESA -> phoneDigits.matches(Regex("^8[45]\\d{7}$"))
            BillingPaymentMethod.EMOLA -> phoneDigits.matches(Regex("^8[67]\\d{7}$"))
            BillingPaymentMethod.MKESH -> phoneDigits.matches(Regex("^8[23]\\d{7}$"))
            else -> phoneDigits.matches(Regex("^8[2-7]\\d{7}$"))
        }
    }
    val phoneErrorShort = remember(phoneDigits, selectedMethod, validMozPhone) {
        when {
            phoneDigits.isEmpty() || validMozPhone -> null
            phoneDigits.length < 2 -> "9 dígitos ($expectedPrefixesLabel)."
            else -> "Use $expectedPrefixesLabel no ${selectedMethod.labelPt}."
        }
    }

    val (badgeText, badgeColor) = when {
        isManualActive -> "Activada" to SafeEmerald
        isPaidActive -> "Paga" to SafeEmerald
        isTrialActive -> "Teste" to SkyGlow
        else -> "Por renovar" to WarningAmber
    }
    val (validityLabel, validityDetail, progressFraction, progressColor) = when {
        isManualActive -> QuadState(
            "Activação manual",
            "Acesso activo",
            1f,
            SafeEmerald
        )
        isPaidActive -> QuadState(
            "Plano activo",
            "$paidDaysLeft/$BILLING_DURATION_DAYS dias",
            (paidDaysLeft.toFloat() / BILLING_DURATION_DAYS.toFloat()).coerceIn(0.05f, 1f),
            if (paidDaysLeft <= 5) WarningAmber else SafeEmerald
        )
        isTrialActive -> QuadState(
            "Teste grátis",
            "$trialDaysLeft/5 dias",
            (trialDaysLeft.toFloat() / 5f).coerceIn(0.08f, 1f),
            if (trialDaysLeft <= 1) WarningAmber else SkyGlow
        )
        else -> QuadState(
            "Expirada",
            "Renove para continuar",
            0f,
            WarningAmber
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Subscrição e Pagamentos",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Hero Card: 200 MT / 30 dias / Teste gratuito de 5 dias
        SubscriptionCard(
            badgeText = badgeText,
            badgeColor = badgeColor,
            validityLabel = validityLabel,
            validityDetail = validityDetail,
            progressFraction = progressFraction,
            progressColor = progressColor,
            isCoGuardian = isCoGuardian,
            priceLabel = "$BILLING_AMOUNT_MZN MT",
            periodLabel = "$BILLING_DURATION_DAYS dias",
            trialSummary = "Teste gratuito de 5 dias"
        )

        // Compact 3-column status strip (Teste / Pago / Admin)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactBillingStat(
                icon = Icons.Rounded.HourglassBottom,
                label = "Teste 5d",
                value = when {
                    userProfile?.trialEndsAtMs == null -> "—"
                    isTrialActive -> "${trialDaysLeft}d"
                    else -> "Fim"
                },
                accent = if (isTrialActive) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            CompactBillingStat(
                icon = Icons.Rounded.AccountBalanceWallet,
                label = "Pago 30d",
                value = when {
                    subscription == null -> "Não"
                    isPaidActive -> "${paidDaysLeft}d"
                    else -> "Expir."
                },
                accent = if (isPaidActive) SafeEmerald else WarningAmber,
                modifier = Modifier.weight(1f)
            )
            CompactBillingStat(
                icon = Icons.Rounded.AdminPanelSettings,
                label = "Admin",
                value = if (isManualActive) "Activo" else "Não",
                accent = if (isManualActive) SafeEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }

        // Renewal Checkout Card
        PremiumCard(
            cornerRadius = 18.dp,
            borderColor = ElectricBlue.copy(alpha = 0.35f),
            elevation = 1.dp,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElectricBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Renovar acesso",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$BILLING_AMOUNT_MZN MT · +$BILLING_DURATION_DAYS dias · individual",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val statusTint = when {
                        !isEligibleForCheckout -> AlertRed
                        isServerLive && BILLING_CHECKOUT_ENABLED -> SafeEmerald
                        else -> WarningAmber
                    }
                    val statusLabel = when {
                        !isEligibleForCheckout -> "Indisponível"
                        isServerLive && BILLING_CHECKOUT_ENABLED -> "Activo"
                        else -> "A verificar"
                    }
                    StatusBadge(
                        text = statusLabel,
                        color = statusTint,
                        leadingDot = true
                    )
                }

                PaymentMethodSelector(
                    selectedMethod = selectedMethod,
                    onSelectMethod = { selectedMethod = it }
                )

                OutlinedTextField(
                    value = phoneDigits,
                    onValueChange = { raw ->
                        phoneDigits = raw.filter(Char::isDigit).take(9)
                    },
                    label = { Text("Número ${selectedMethod.labelPt}") },
                    placeholder = {
                        Text(
                            when (selectedMethod) {
                                BillingPaymentMethod.MPESA -> "841234567"
                                BillingPaymentMethod.EMOLA -> "861234567"
                                BillingPaymentMethod.MKESH -> "821234567"
                                else -> "841234567"
                            }
                        )
                    },
                    prefix = { Text("+258 ") },
                    singleLine = true,
                    isError = phoneErrorShort != null,
                    supportingText = {
                        Text(phoneErrorShort ?: "Prefixos: $expectedPrefixesLabel")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("billing_phone_input")
                )

                if (!pendingIdempotencyKey.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricBlue.copy(alpha = 0.09f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (!pendingOrderId.isNullOrBlank()) {
                                    "Pedido pendente (#${pendingOrderId.removePrefix("ord_").take(8).uppercase()})"
                                } else {
                                    "Tentativa em curso"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ElectricBlue
                            )
                            Text(
                                text = "Aguarde confirmação no telemóvel.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (onClearPendingAttempt != null) {
                            TextButton(
                                onClick = onClearPendingAttempt,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Limpar")
                            }
                        }
                    }
                }

                if (isBusy) {
                    LoadingState(message = "A processar...")
                }

                val canInitiateCheckout = BILLING_CHECKOUT_ENABLED &&
                    isServerLive &&
                    isEligibleForCheckout &&
                    !isBusy &&
                    validMozPhone &&
                    onStartCheckout != null

                PrimaryButton(
                    text = when {
                        isBusy -> "A processar..."
                        !isEligibleForCheckout -> "Indisponível"
                        isServerLive && BILLING_CHECKOUT_ENABLED -> "Pagar $BILLING_AMOUNT_MZN MT"
                        else -> "A verificar servidor..."
                    },
                    icon = if (isEligibleForCheckout && isServerLive) Icons.Rounded.Lock else Icons.Rounded.Info,
                    enabled = canInitiateCheckout,
                    isLoading = isBusy,
                    containerColor = ElectricBlue,
                    onClick = { onStartCheckout?.invoke(selectedMethod, phoneDigits) },
                    modifier = Modifier.testTag("billing_renew_button")
                )

                if (onRefreshWorkerStatus != null) {
                    OutlinedButton(
                        onClick = onRefreshWorkerStatus,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("billing_refresh_worker_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (isBusy) "A consultar..." else "Actualizar estado")
                    }
                }
            }
        }

        // Compact Payment History
        if (orders.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = "Sem pagamentos",
                description = "Os seus recibos M-Pesa, e-Mola e mKesh aparecem aqui."
            )
        } else {
            PremiumCard(cornerRadius = 18.dp, contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Histórico",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        StatusBadge(
                            text = "${orders.size}",
                            color = ElectricBlue,
                            leadingDot = false
                        )
                    }

                    orders.take(10).forEachIndexed { idx, order ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                        val statusEnum = BillingOrderStatus.fromRaw(order.status)
                        val providerEnum = BillingPaymentMethod.fromRaw(order.provider)
                        val statusColor = paymentStatusColor(order.status)
                        val statusIcon = when (statusEnum) {
                            BillingOrderStatus.PAID -> Icons.Rounded.CheckCircle
                            BillingOrderStatus.PENDING -> Icons.Rounded.HourglassBottom
                            BillingOrderStatus.FAILED, BillingOrderStatus.CANCELLED -> Icons.Rounded.ErrorOutline
                            BillingOrderStatus.REFUNDED -> Icons.Rounded.Refresh
                        }
                        val displayTs = order.paidAtMs ?: order.createdAt?.toDate()?.time
                        val shortFailure = order.failureReason?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
                            when {
                                raw.contains("insufficient", ignoreCase = true) -> "Saldo insuficiente"
                                raw.contains("cancel", ignoreCase = true) -> "Cancelado"
                                raw.contains("timeout", ignoreCase = true) -> "Tempo esgotado"
                                raw.contains("pin", ignoreCase = true) -> "PIN inválido"
                                else -> raw.take(40)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(statusColor.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "${order.amountMzn} MT · ${providerEnum.labelPt}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            if (displayTs != null) {
                                                append(DeviceInfoHelper.formatDateTime(displayTs))
                                            } else {
                                                append("${order.durationDays} dias")
                                            }
                                            if (shortFailure != null && statusEnum == BillingOrderStatus.FAILED) {
                                                append(" · $shortFailure")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (shortFailure != null && statusEnum == BillingOrderStatus.FAILED) {
                                            AlertRed
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            StatusBadge(
                                text = when (statusEnum) {
                                    BillingOrderStatus.PAID -> "Pago"
                                    BillingOrderStatus.PENDING -> "Pendente"
                                    BillingOrderStatus.FAILED -> "Falhou"
                                    BillingOrderStatus.CANCELLED -> "Cancelado"
                                    BillingOrderStatus.REFUNDED -> "Devolvido"
                                },
                                color = statusColor,
                                leadingDot = false
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class QuadState(
    val label: String,
    val detail: String,
    val progress: Float,
    val color: Color
)

@Composable
private fun CompactBillingStat(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    PremiumCard(
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
