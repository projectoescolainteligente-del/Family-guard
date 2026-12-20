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
    val validMozPhone = remember(phoneDigits) {
        phoneDigits.matches(Regex("^8[2-7]\\d{7}$"))
    }

    // Compute progress fraction & hero badge strictly from confirmed state (never assume paid)
    val (badgeText, badgeColor) = when {
        isManualActive -> "Activada" to SafeEmerald
        isPaidActive -> "Paga" to SafeEmerald
        isTrialActive -> "Teste" to SkyGlow
        else -> "Por renovar" to WarningAmber
    }
    val (validityLabel, validityDetail, progressFraction, progressColor) = when {
        isManualActive -> QuadState(
            "Activação manual (Admin)",
            "Acesso activo",
            1f,
            SafeEmerald
        )
        isPaidActive -> QuadState(
            "Validade paga restante",
            "$paidDaysLeft de $BILLING_DURATION_DAYS dias",
            (paidDaysLeft.toFloat() / BILLING_DURATION_DAYS.toFloat()).coerceIn(0.05f, 1f),
            if (paidDaysLeft <= 5) WarningAmber else SafeEmerald
        )
        isTrialActive -> QuadState(
            "Teste gratuito restante",
            "$trialDaysLeft de 5 dias",
            (trialDaysLeft.toFloat() / 5f).coerceIn(0.08f, 1f),
            if (trialDaysLeft <= 1) WarningAmber else SkyGlow
        )
        else -> QuadState(
            "Sem validade activa",
            "Renove para manter o acesso completo",
            0f,
            WarningAmber
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Subscrição e Pagamentos",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Commercial Hero Card: 200 MT / 30 dias / Teste gratuito de 5 dias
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

        // Separated state overview: Free trial vs Paid validity vs Manual admin activation
        PremiumCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Resumo da sua conta",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                BillingStateRow(
                    icon = Icons.Rounded.HourglassBottom,
                    accent = if (isTrialActive) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Teste gratuito (5 dias)",
                    subtitle = when {
                        userProfile?.trialEndsAtMs == null -> "Sem registo de teste"
                        isTrialActive -> "Activo • termina em ${DeviceInfoHelper.formatDateTime(userProfile.trialEndsAtMs)}"
                        else -> "Terminado em ${DeviceInfoHelper.formatDateTime(userProfile.trialEndsAtMs)}"
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                BillingStateRow(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    accent = if (isPaidActive) SafeEmerald else WarningAmber,
                    title = "Validade paga ($BILLING_AMOUNT_MZN MT / $BILLING_DURATION_DAYS dias)",
                    subtitle = when {
                        subscription == null -> "Sem subscrição paga registada"
                        isPaidActive -> "Activa • válida até ${DeviceInfoHelper.formatDateTime(subscription.paidUntilMs)}"
                        else -> "Expirada • último vencimento ${DeviceInfoHelper.formatDateTime(subscription.paidUntilMs)}"
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                BillingStateRow(
                    icon = Icons.Rounded.AdminPanelSettings,
                    accent = if (isManualActive) SafeEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Activação manual (Administrador)",
                    subtitle = if (isManualActive) {
                        "Activa pelo administrador (independente do pagamento)"
                    } else {
                        "Não aplicada"
                    }
                )
            }
        }

        // Premium Renewal Checkout Card
        PremiumCard(
            cornerRadius = 22.dp,
            borderColor = ElectricBlue.copy(alpha = 0.35f),
            elevation = 2.dp,
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricBlue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Renovar $BILLING_AMOUNT_MZN MT • $BILLING_DURATION_DAYS dias",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isCoGuardian) {
                                "Titularidade individual: cobre apenas a sua conta."
                            } else {
                                "Plano individual por encarregado (não partilhado)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Escolha o método de pagamento",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                PaymentMethodSelector(
                    selectedMethod = selectedMethod,
                    onSelectMethod = { selectedMethod = it }
                )

                OutlinedTextField(
                    value = phoneDigits,
                    onValueChange = { raw ->
                        phoneDigits = raw.filter(Char::isDigit).take(9)
                    },
                    label = { Text("Número ${selectedMethod.labelPt} (+258)") },
                    placeholder = { Text("Ex.: 841234567") },
                    prefix = { Text("+258 ") },
                    singleLine = true,
                    isError = phoneDigits.isNotEmpty() && !validMozPhone,
                    supportingText = {
                        Text(
                            when {
                                phoneDigits.isNotEmpty() && !validMozPhone ->
                                    "Introduza 9 dígitos começados por 82–87."
                                else ->
                                    "Renovações antecipadas somam $BILLING_DURATION_DAYS dias à validade restante."
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("billing_phone_input")
                )

                if (!pendingIdempotencyKey.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ElectricBlue.copy(alpha = 0.09f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (!pendingOrderId.isNullOrBlank()) {
                                    "Pagamento pendente • Pedido $pendingOrderId"
                                } else {
                                    "Tentativa protegida contra duplicação"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ElectricBlue
                            )
                            Text(
                                text = "Ref.: ${pendingIdempotencyKey.take(8)}… (aguarda confirmação)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (onClearPendingAttempt != null) {
                            TextButton(onClick = onClearPendingAttempt) {
                                Text("Limpar")
                            }
                        }
                    }
                }

                if (isBusy) {
                    LoadingState(message = "A comunicar de forma segura com o servidor de pagamentos...")
                }

                val statusTint = when {
                    !isEligibleForCheckout -> AlertRed
                    isServerLive && BILLING_CHECKOUT_ENABLED -> SafeEmerald
                    else -> WarningAmber
                }
                val statusMessage = when {
                    !isEligibleForCheckout ->
                        "Apenas contas de encarregado elegíveis e não suspensas podem iniciar pagamentos."
                    isServerLive && BILLING_CHECKOUT_ENABLED ->
                        "Pagamentos seguros activos. A subscrição só é activada após confirmação efectiva pelo PAY."
                    else ->
                        "A confirmar disponibilidade de pagamentos no servidor. Toque abaixo para actualizar."
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(statusTint.copy(alpha = 0.11f))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = if (isServerLive && isEligibleForCheckout && BILLING_CHECKOUT_ENABLED) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.Info
                        },
                        contentDescription = null,
                        tint = statusTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val canInitiateCheckout = BILLING_CHECKOUT_ENABLED &&
                    isServerLive &&
                    isEligibleForCheckout &&
                    !isBusy &&
                    validMozPhone &&
                    onStartCheckout != null

                PrimaryButton(
                    text = when {
                        isBusy -> "A processar pedido..."
                        !isEligibleForCheckout -> "Renovação indisponível"
                        isServerLive && BILLING_CHECKOUT_ENABLED ->
                            "Renovar $BILLING_AMOUNT_MZN MT"
                        else -> "A confirmar servidor..."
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
                        Text(if (isBusy) "A consultar..." else "Actualizar estado da subscrição")
                    }
                }
            }
        }

        // Organized Payment History
        if (orders.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = "Sem pagamentos registados",
                description = "O histórico das suas renovações M-Pesa, e-Mola ou mKesh aparecerá aqui após cada tentativa."
            )
        } else {
            PremiumCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                text = "Histórico de pagamentos",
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
                                        .size(36.dp)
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
                                        text = "${order.amountMzn} MT • ${providerEnum.labelPt}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            append("${order.durationDays} dias")
                                            if (displayTs != null) {
                                                append(" • ${DeviceInfoHelper.formatDateTime(displayTs)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusBadge(
                                text = when (statusEnum) {
                                    BillingOrderStatus.PAID -> "Confirmado"
                                    BillingOrderStatus.PENDING -> "Pendente"
                                    BillingOrderStatus.FAILED -> "Falhado"
                                    BillingOrderStatus.CANCELLED -> "Cancelado"
                                    BillingOrderStatus.REFUNDED -> "Reembolsado"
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
private fun BillingStateRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (accent == SafeEmerald) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Activo",
                tint = SafeEmerald,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
