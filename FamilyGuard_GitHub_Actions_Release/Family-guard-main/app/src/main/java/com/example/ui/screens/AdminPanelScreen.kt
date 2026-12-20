package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.ADMIN_EMAIL
import com.example.data.model.AccountStatus
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper

private enum class AdminFilter(val labelPt: String) {
    ALL("Todas"),
    EXPIRED("Expiradas"),
    TRIAL("Em teste"),
    ACTIVE("Activas"),
    SUSPENDED("Suspensas")
}

@Composable
fun AdminPanelScreen(
    accounts: List<UserProfile>,
    currentAdminUid: String,
    isBusy: Boolean,
    onActivate: (UserProfile) -> Unit,
    onSuspend: (UserProfile) -> Unit,
    onResetTrial: (UserProfile) -> Unit,
    onOpenParentMode: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AdminFilter.ALL) }
    val nowMs = System.currentTimeMillis()

    val totalCount = accounts.size
    val activeCount = remember(accounts) { accounts.count { it.accountStatus == AccountStatus.ACTIVE.name } }
    val trialCount = remember(accounts, nowMs) {
        accounts.count { it.accountStatus == AccountStatus.TRIAL.name && !it.isTrialExpired(nowMs) }
    }
    val expiredCount = remember(accounts, nowMs) {
        accounts.count { it.accountStatus == AccountStatus.TRIAL.name && it.isTrialExpired(nowMs) }
    }
    val suspendedCount = remember(accounts) { accounts.count { it.accountStatus == AccountStatus.SUSPENDED.name } }

    val filtered = remember(accounts, search, filter, nowMs) {
        accounts.filter { user ->
            val matchesSearch = search.isBlank() ||
                user.displayName.contains(search, ignoreCase = true) ||
                (user.email?.contains(search, ignoreCase = true) == true)
            val matchesFilter = when (filter) {
                AdminFilter.ALL -> true
                AdminFilter.EXPIRED -> user.accountStatus == AccountStatus.TRIAL.name && user.isTrialExpired(nowMs)
                AdminFilter.TRIAL -> user.accountStatus == AccountStatus.TRIAL.name && !user.isTrialExpired(nowMs)
                AdminFilter.ACTIVE -> user.accountStatus == AccountStatus.ACTIVE.name
                AdminFilter.SUSPENDED -> user.accountStatus == AccountStatus.SUSPENDED.name
            }
            matchesSearch && matchesFilter
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElectricBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Painel Administrador",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = ADMIN_EMAIL,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenParentMode,
                    modifier = Modifier.testTag("admin_open_parent_mode_button")
                ) {
                    Icon(Icons.Rounded.Dashboard, contentDescription = "Ver painel parental", tint = ElectricBlue)
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("admin_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Terminar sessão", tint = AlertRed)
                }
            }
        }

        // KPI Summary Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminStatCard("Total", totalCount.toString(), ElectricBlue, Modifier.weight(1f))
                    AdminStatCard("Activas", activeCount.toString(), SafeEmerald, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminStatCard("Em teste (5d)", trialCount.toString(), ElectricBlue, Modifier.weight(1f))
                    AdminStatCard("Expiradas / Susp.", "$expiredCount / $suspendedCount", WarningAmber, Modifier.weight(1f))
                }
            }
        }

        // Search & Filter
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Pesquisar por nome ou e-mail...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminFilter.entries.forEach { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(item.labelPt) }
                    )
                }
            }
        }

        item {
            Text(
                text = "Contas de encarregados (${filtered.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.SupervisorAccount,
                    title = "Nenhuma conta encontrada",
                    description = "As contas Google dos encarregados que iniciarem sessão no Family Guard aparecerão aqui automaticamente."
                )
            }
        } else {
            items(filtered, key = { it.id }) { account ->
                val isSelfAdmin = account.id == currentAdminUid ||
                    account.email.equals(ADMIN_EMAIL, ignoreCase = true)
                val expired = account.isTrialExpired(nowMs)
                val daysLeft = account.remainingTrialDays(nowMs)
                val isActive = account.accountStatus == AccountStatus.ACTIVE.name
                val isSuspended = account.accountStatus == AccountStatus.SUSPENDED.name

                val (pillText, pillColor) = when {
                    isSelfAdmin -> "Administrador" to ElectricBlue
                    isActive -> "Activa" to SafeEmerald
                    isSuspended -> "Suspensa" to AlertRed
                    expired -> "Teste terminado" to WarningAmber
                    else -> "Teste: ${daysLeft}d" to ElectricBlue
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, pillColor.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(pillColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = account.displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = pillColor
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.displayName.ifBlank { "Encarregado" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = account.email ?: "Conta Google (${account.id.take(8)}…)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(text = pillText, color = pillColor)
                        }

                        val trialInfo = when {
                            isSelfAdmin -> "Acesso administrativo permanente"
                            isActive -> "Activada pelo administrador • Notificações desbloqueadas"
                            isSuspended -> "Acesso bloqueado pelo administrador"
                            expired -> "Prazo de 5 dias terminado • Conta activa sem acesso a notificações"
                            else -> "Fim do teste grátis: ${account.trialEndsAtMs?.let { DeviceInfoHelper.formatDateTime(it) } ?: "5 dias"}"
                        }
                        Text(
                            text = trialInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!isSelfAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onActivate(account) },
                                    enabled = !isBusy && !isActive,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_activate_${account.id}"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Activar", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onSuspend(account) },
                                    enabled = !isBusy && !isSuspended,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_suspend_${account.id}"),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                                    border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.5f))
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Suspender", maxLines = 1)
                                }
                                IconButton(
                                    onClick = { onResetTrial(account) },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("admin_reset_trial_${account.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Renovar teste grátis de 5 dias",
                                        tint = ElectricBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AdminStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AccountSuspendedScreen(
    email: String?,
    onSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(AlertRed.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Block,
                    contentDescription = null,
                    tint = AlertRed,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Conta suspensa",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "A sua conta${if (!email.isNullOrBlank()) " ($email)" else ""} foi temporariamente suspensa pelo administrador do Family Guard. Assim que for reactivada, o acesso voltará automaticamente.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onSignOut,
                modifier = Modifier
                    .height(50.dp)
                    .testTag("suspended_sign_out_button"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Terminar sessão")
            }
        }
    }
}

@Composable
fun NotificationsTrialExpiredBanner(
    onOpenBilling: (() -> Unit)? = null,
    deviceTrialReused: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = WarningAmber.copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(WarningAmber.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.HourglassBottom,
                    contentDescription = null,
                    tint = WarningAmber,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = if (deviceTrialReused) {
                    "Teste de 5 dias já utilizado neste dispositivo"
                } else {
                    "Período de teste de 5 dias terminado"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (deviceTrialReused) {
                    "Este telemóvel já utilizou o teste gratuito de 5 dias com outra conta. Terminar sessão, apagar dados ou entrar com outro e-mail não renova o teste. Para aceder às notificações partilhadas, active a subscrição (200 MZN / 30 dias)."
                } else {
                    "A sua conta continua activa para localização GPS, zonas seguras, botão SOS, controlo de aplicações e relatórios. Para voltar a visualizar as notificações partilhadas, renove a subscrição (200 MZN / 30 dias) ou peça ao administrador para activar a sua conta."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (onOpenBilling != null) {
                OutlinedButton(
                    onClick = onOpenBilling,
                    modifier = Modifier.testTag("trial_banner_open_billing_button")
                ) {
                    Text("Ver subscrição e pagamentos")
                }
            }
        }
    }
}
