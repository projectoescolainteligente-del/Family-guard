package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ADMIN_EMAIL = "masquil0000@gmail.com"
const val FREE_TRIAL_DAYS = 5
const val FREE_TRIAL_DURATION_MS = 5L * 24L * 60L * 60L * 1000L // 432_000_000 ms

const val BILLING_PLAN_ID = "individual_200mzn_30d"
const val BILLING_AMOUNT_MZN = 200
const val BILLING_CURRENCY = "MZN"
const val BILLING_DURATION_DAYS = 30
const val BILLING_DURATION_MS = 30L * 24L * 60L * 60L * 1000L // 2_592_000_000 ms

data class BillingPlanOption(
    val planId: String,
    val amountMzn: Int,
    val durationDays: Int,
    val labelPt: String,
    val badge: String? = null
)

val BILLING_PLANS: List<BillingPlanOption> = listOf(
    BillingPlanOption(
        planId = "individual_70mzn_7d",
        amountMzn = 70,
        durationDays = 7,
        labelPt = "Semanal"
    ),
    BillingPlanOption(
        planId = BILLING_PLAN_ID,
        amountMzn = BILLING_AMOUNT_MZN,
        durationDays = BILLING_DURATION_DAYS,
        labelPt = "Mensal",
        badge = "Popular"
    ),
    BillingPlanOption(
        planId = "individual_500mzn_90d",
        amountMzn = 500,
        durationDays = 90,
        labelPt = "Trimestral",
        badge = "Poupe 100 MT"
    )
)

fun findBillingPlan(planId: String?): BillingPlanOption? =
    BILLING_PLANS.firstOrNull { it.planId == planId }

enum class BillingSubscriptionStatus(val labelPt: String) {
    PENDING("Pendente"),
    ACTIVE("Activa"),
    EXPIRED("Expirada"),
    CANCELLED("Cancelada");

    companion object {
        fun fromRaw(raw: String?): BillingSubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: EXPIRED
    }
}

enum class BillingOrderStatus(val labelPt: String) {
    PENDING("Pendente"),
    PAID("Pago"),
    FAILED("Falhou"),
    CANCELLED("Cancelado"),
    REFUNDED("Reembolsado");

    companion object {
        fun fromRaw(raw: String?): BillingOrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class BillingPaymentMethod(val labelPt: String, val selectable: Boolean) {
    MPESA("M-Pesa", true),
    EMOLA("e-Mola", true),
    MKESH("mKesh", true),
    BANK("Banco", false),
    NONE("Nenhum", false),
    OTHER("Outro", false);

    companion object {
        fun fromRaw(raw: String?): BillingPaymentMethod =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class AccountStatus(val labelPt: String) {
    TRIAL("Teste grátis"),
    ACTIVE("Activa"),
    SUSPENDED("Suspensa");

    companion object {
        fun fromRaw(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: TRIAL
    }
}

enum class UserRole(val labelPt: String) {
    PARENT("Pai / Encarregado"),
    CHILD("Filho");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: PARENT
    }
}

enum class NotificationCategory(val labelPt: String) {
    SOCIAL("Social"),
    MESSAGE("Mensagens"),
    SYSTEM("Sistema"),
    SAFETY("Segurança"),
    EDUCATION("Educação"),
    OTHER("Outros");

    companion object {
        fun fromRaw(raw: String?): NotificationCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class MessageDirection(val labelPt: String) {
    INCOMING("Recebida"),
    OUTGOING("Enviada");

    companion object {
        fun fromRaw(raw: String?): MessageDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INCOMING
    }
}

enum class CallLogType(val labelPt: String) {
    INCOMING("Recebida"),
    OUTGOING("Efectuada"),
    MISSED("Perdida"),
    REJECTED("Rejeitada"),
    OTHER("Outra");

    companion object {
        fun fromRaw(raw: String?): CallLogType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ZoneType(val labelPt: String) {
    HOME("Casa"),
    SCHOOL("Escola"),
    OTHER("Zona Segura");

    companion object {
        fun fromRaw(raw: String?): ZoneType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class AppCategory(val labelPt: String) {
    SOCIAL("Social"),
    VIDEO("Vídeo"),
    GAMES("Jogos"),
    EDUCATION("Educação"),
    COMMUNICATION("Comunicação"),
    UTILITIES("Utilitários"),
    OTHER("Outros");

    companion object {
        fun fromRaw(raw: String?): AppCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class AlertType(val labelPt: String, val defaultThreshold: Int) {
    SOS("Pedido de emergência SOS", 0),
    LOW_BATTERY("Bateria fraca", 20),
    OFFLINE("Dispositivo offline", 30),
    GEOFENCE_ENTER("Entrada em zona segura", 0),
    GEOFENCE_EXIT("Saída de zona segura", 0),
    SCREEN_LIMIT("Limite de utilização atingido", 180),
    NEW_APP("Instalação de nova aplicação", 0),
    SYNC_PAUSED("Interrupção da sincronização", 60),
    PERMISSION_CHANGED("Alteração de permissões", 0);

    companion object {
        fun fromRaw(raw: String?): AlertType =
            entries.firstOrNull { it.name == raw } ?: PERMISSION_CHANGED
    }
}

enum class AlertSeverity(val labelPt: String) {
    INFO("Informativo"),
    WARNING("Aviso"),
    CRITICAL("Crítico");

    companion object {
        fun fromRaw(raw: String?): AlertSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class AiReportType(val labelPt: String) {
    DAILY("Relatório Diário"),
    WEEKLY("Relatório Semanal"),
    SAFETY("Verificação de Segurança"),
    LIMITS("Sugestão de Limites");

    companion object {
        fun fromRaw(raw: String?): AiReportType =
            entries.firstOrNull { it.name == raw } ?: DAILY
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val role: String = UserRole.PARENT.name,
    val biometricEnabled: Boolean = false,
    val photoUrl: String? = null,
    val linkedFamilyOwnerUid: String? = null,
    val linkedFamilyLabel: String? = null,
    val accountStatus: String = AccountStatus.TRIAL.name,
    val trialStartedAtMs: Long? = null,
    val trialEndsAtMs: Long? = null,
    val trialDeviceHash: String? = null,
    val activatedByAdmin: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isSuspended(): Boolean = accountStatus == AccountStatus.SUSPENDED.name

    fun isTrialExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (accountStatus != AccountStatus.TRIAL.name) return false
        val end = trialEndsAtMs ?: return false
        return nowMs > end
    }

    fun remainingTrialDays(nowMs: Long = System.currentTimeMillis()): Int {
        val end = trialEndsAtMs ?: return 0
        val diff = end - nowMs
        if (diff <= 0L) return 0
        return kotlin.math.ceil(diff.toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)).toInt()
    }

    fun canViewNotifications(nowMs: Long = System.currentTimeMillis()): Boolean {
        return when (accountStatus) {
            AccountStatus.ACTIVE.name -> true
            AccountStatus.TRIAL.name -> {
                val end = trialEndsAtMs ?: return false
                nowMs <= end
            }
            AccountStatus.SUSPENDED.name -> false
            else -> false
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ChildProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val age: Int? = null,
    val deviceModel: String = "Android",
    val online: Boolean = true,
    val batteryPercent: Int = 100,
    val charging: Boolean = false,
    val lastSyncMs: Long = 0L,
    val dailyScreenTimeMinutes: Int = 0,
    val dailyLimitMinutes: Int = 180,
    val studySchedule: String = "15:00 - 18:00",
    val bedtimeSchedule: String = "21:30 - 07:00",
    val sharingNotifications: Boolean = true,
    val sharingLocation: Boolean = true,
    val sharingAppUsage: Boolean = true,
    val linkedDeviceUid: String? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastLocationLabel: String? = null,
    val lastLocationTimeMs: Long? = null,
    val parentUnlockHash: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PairingCode(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val childId: String = "",
    val childName: String = "",
    val familyLabel: String = "Família",
    val expiresAtMs: Long = 0L,
    val used: Boolean = false,
    val claimedByUid: String? = null,
    val childDeviceModel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LinkedDevice(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val deviceUid: String = "",
    val childId: String = "",
    val childName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val appName: String = "",
    val packageName: String? = null,
    val category: String = NotificationCategory.OTHER.name,
    val contentPreview: String = "",
    val sensitiveFiltered: Boolean = false,
    val direction: String = MessageDirection.INCOMING.name,
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallLogRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val phoneNumber: String = "",
    val contactName: String? = null,
    val callType: String = CallLogType.OTHER.name,
    val durationSeconds: Int = 0,
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafeZone(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val name: String = "",
    val zoneType: String = ZoneType.HOME.name,
    val latitude: Double = 38.7223,
    val longitude: Double = -9.1393,
    val radiusMeters: Int = 250,
    val alertOnEnter: Boolean = true,
    val alertOnExit: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationPoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double? = null,
    val label: String? = null,
    val zoneEvent: String? = null,
    val recordedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppUsageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val appName: String = "",
    val packageName: String? = null,
    val category: String = AppCategory.OTHER.name,
    val minutesToday: Int = 0,
    val weeklyMinutes: Int = 0,
    val dailyLimitMinutes: Int = 60,
    val blockedDuringStudy: Boolean = false,
    val blockedDuringRest: Boolean = false,
    val newlyInstalled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val childName: String = "",
    val alertType: String = AlertType.PERMISSION_CHANGED.name,
    val severity: String = AlertSeverity.INFO.name,
    val title: String = "",
    val message: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val batteryPercent: Int? = null,
    val acknowledged: Boolean = false,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertPreference(
    @DocumentId val id: String = "",
    val userId: String = "",
    val alertType: String = AlertType.LOW_BATTERY.name,
    val enabled: Boolean = true,
    val thresholdValue: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val details: String = "",
    val targetChildId: String? = null,
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiInsight(
    @DocumentId val id: String = "",
    val userId: String = "",
    val childId: String = "",
    val reportType: String = AiReportType.DAILY.name,
    val summary: String = "",
    val riskLevel: String = "LOW",
    val cyberbullyingNote: String? = null,
    val recommendations: List<String> = emptyList(),
    val generatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GuardianMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val roleLabel: String = "Encarregado",
    val permissionsSummary: String? = null,
    val guardianUid: String? = null,
    val inviteCode: String? = null,
    val status: String = "REGISTERED",
    val addedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GuardianInvite(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val familyLabel: String = "Família",
    val roleLabel: String = "Encarregado",
    val invitedEmail: String? = null,
    val expiresAtMs: Long = 0L,
    val used: Boolean = false,
    val claimedByUid: String? = null,
    val claimedByName: String? = null,
    val claimedByEmail: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BillingSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planId: String = BILLING_PLAN_ID,
    val amountMzn: Int = BILLING_AMOUNT_MZN,
    val currency: String = BILLING_CURRENCY,
    val durationDays: Int = BILLING_DURATION_DAYS,
    val status: String = BillingSubscriptionStatus.EXPIRED.name,
    val currentPeriodStartMs: Long = 0L,
    val paidUntilMs: Long = 0L,
    val lastOrderId: String? = null,
    val paymentMethod: String? = null,
    val notes: String? = null,
    val cancelledAtMs: Long? = null,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isActivePaid(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == BillingSubscriptionStatus.ACTIVE.name && paidUntilMs > nowMs

    fun remainingPaidDays(nowMs: Long = System.currentTimeMillis()): Int {
        if (!isActivePaid(nowMs)) return 0
        val diff = paidUntilMs - nowMs
        return kotlin.math.ceil(diff.toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)).toInt()
    }
}

@Keep
@IgnoreExtraProperties
data class BillingOrder(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val userId: String = "",
    val planId: String = BILLING_PLAN_ID,
    val amountMzn: Int = BILLING_AMOUNT_MZN,
    val currency: String = BILLING_CURRENCY,
    val durationDays: Int = BILLING_DURATION_DAYS,
    val status: String = BillingOrderStatus.PENDING.name,
    val provider: String = BillingPaymentMethod.NONE.name,
    val externalReference: String? = null,
    val paidAtMs: Long? = null,
    val periodStartMs: Long? = null,
    val periodEndMs: Long? = null,
    val failureReason: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
