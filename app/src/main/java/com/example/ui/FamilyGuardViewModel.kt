package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.friendlyFirestoreMessage
import com.example.data.local.AppPreferences
import com.example.data.local.LocalPrefsState
import com.example.data.local.NotificationDedupStore
import com.example.data.model.ADMIN_EMAIL
import com.example.data.model.AccountStatus
import com.example.data.model.AiInsight
import com.example.data.model.AiReportType
import com.example.data.model.AlertEvent
import com.example.data.model.AlertPreference
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.AppCategory
import com.example.data.model.AppUsageRecord
import com.example.data.model.AuditLog
import com.example.data.model.BILLING_PLAN_ID
import com.example.data.model.BillingOrder
import com.example.data.model.BILLING_PLAN_ID
import com.example.data.model.BillingOrderStatus
import com.example.data.model.BillingPaymentMethod
import com.example.data.model.BillingSubscription
import com.example.data.model.CallLogRecord
import com.example.data.model.ChildProfile
import com.example.data.model.GuardianInvite
import com.example.data.model.GuardianMember
import com.example.data.model.LocationPoint
import com.example.data.model.NotificationCategory
import com.example.data.model.PairingCode
import com.example.data.model.SafeZone
import com.example.data.model.SharedNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.ZoneType
import com.example.data.remote.BillingApiClient
import com.example.data.remote.BillingApiResult
import com.example.data.remote.BillingServerStatus
import com.example.data.repository.FamilyGuardRepository
import com.example.data.repository.ParentalAiRepository
import com.example.security.ChildLockHelper
import com.example.util.CallLogHelper
import com.example.util.DeviceInfoHelper
import com.example.util.LocationHelper
import com.example.util.UsageStatsHelper
import com.example.worker.SyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Success(val insight: AiInsight) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class BannerMessage(
    val text: String,
    val isError: Boolean = false
)

internal fun findUnpairedChild(children: List<ChildProfile>): ChildProfile? =
    children.firstOrNull { it.linkedDeviceUid.isNullOrBlank() }

internal fun isTrialAddBlocked(isTrialRestricted: Boolean, children: List<ChildProfile>): Boolean =
    isTrialRestricted && children.isNotEmpty()

internal fun isNotificationsAllowedForRole(role: UserRole): Boolean =
    role == UserRole.PARENT

class FamilyGuardViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val currentUserEmail: String?,
    private val repository: FamilyGuardRepository,
    private val aiRepository: ParentalAiRepository,
    private val preferences: AppPreferences,
    private val billingApiClient: BillingApiClient = BillingApiClient()
) : ViewModel() {

    val isAdmin: Boolean = currentUserEmail.equals(ADMIN_EMAIL, ignoreCase = true)

    private val _selectedChildId = MutableStateFlow<String?>(null)
    val selectedChildId: StateFlow<String?> = _selectedChildId.asStateFlow()

    private val _bannerMessage = MutableStateFlow<BannerMessage?>(null)
    val bannerMessage: StateFlow<BannerMessage?> = _bannerMessage.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _activePairingCode = MutableStateFlow<PairingCode?>(null)
    val activePairingCode: StateFlow<PairingCode?> = _activePairingCode.asStateFlow()

    private val _activeGuardianInvite = MutableStateFlow<GuardianInvite?>(null)
    val activeGuardianInvite: StateFlow<GuardianInvite?> = _activeGuardianInvite.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val isOnline: StateFlow<Boolean> = DeviceInfoHelper.observeOnlineStatus(appContext)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    private val _notificationsLimit = MutableStateFlow(800L)
    val notificationsLimit: StateFlow<Long> = _notificationsLimit.asStateFlow()

    private val _callLogsLimit = MutableStateFlow(400L)
    val callLogsLimit: StateFlow<Long> = _callLogsLimit.asStateFlow()

    val prefs: StateFlow<LocalPrefsState> = preferences.prefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalPrefsState())

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private fun <T> Flow<T>.guardStream(fallback: T, label: String): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        _bannerMessage.value = BannerMessage(
            text = friendlyFirestoreMessage(firestoreError ?: error) + " ($label)",
            isError = true
        )
        emit(fallback)
    }

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .guardStream(null, "Perfil")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeFamilyOwnerUid: StateFlow<String> = userProfile
        .map { it?.linkedFamilyOwnerUid?.takeIf(String::isNotBlank) ?: currentUserId }
        .distinctUntilChanged()
        .onEach { ownerUid ->
            repository.setActiveFamilyOwnerUid(ownerUid.takeIf { it != currentUserId })
            _notificationsAccessDenied.value = false
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), currentUserId)

    val isCoGuardian: StateFlow<Boolean> = activeFamilyOwnerUid
        .map { it != currentUserId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val activeFamilyLabel: StateFlow<String?> = userProfile
        .map { it?.linkedFamilyLabel?.takeIf(String::isNotBlank) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val isSuspended: StateFlow<Boolean> = userProfile
        .map { !isAdmin && (it?.isSuspended() == true) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val billingSubscription: StateFlow<BillingSubscription?> = repository.observeBillingSubscription(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val billingOrders: StateFlow<List<BillingOrder>> = repository.observeBillingOrders(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _billingServerStatus = MutableStateFlow<BillingServerStatus?>(null)
    val billingServerStatus: StateFlow<BillingServerStatus?> = _billingServerStatus.asStateFlow()

    val isBillingServerLive: StateFlow<Boolean> = _billingServerStatus
        .map { it?.canAcceptLiveCheckout == true }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val isEligibleForBilling: StateFlow<Boolean> = combine(
        userProfile,
        prefs,
        isSuspended
    ) { profile, localPrefs, suspended ->
        !suspended &&
            profile != null &&
            profile.role == UserRole.PARENT.name &&
            UserRole.fromRaw(localPrefs.selectedRole) == UserRole.PARENT
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val isTrialRestricted: StateFlow<Boolean> = combine(
        userProfile,
        billingSubscription
    ) { profile, sub ->
        if (isAdmin) false
        else if (sub?.isActivePaid() == true) false
        else if (profile == null) false
        else profile.accountStatus == AccountStatus.TRIAL.name
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val _notificationsAccessDenied = MutableStateFlow(false)
    private val _deviceTrialReused = MutableStateFlow(false)
    val deviceTrialReused: StateFlow<Boolean> = _deviceTrialReused.asStateFlow()

    val isParentMode: StateFlow<Boolean> = prefs
        .map { isNotificationsAllowedForRole(UserRole.fromRaw(it.selectedRole)) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    private val canSubscribeNotifications: StateFlow<Boolean> = combine(
        userProfile,
        billingSubscription,
        isParentMode
    ) { profile, sub, parentMode ->
        if (!parentMode) false
        else if (isAdmin) true
        else if (profile == null) false
        else if (profile.isSuspended()) false
        else profile.canViewNotifications() || (sub?.isActivePaid() == true)
    }
        .onEach { allowed ->
            if (!allowed) _notificationsAccessDenied.value = false
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val canViewNotifications: StateFlow<Boolean> = combine(
        userProfile,
        billingSubscription,
        _notificationsAccessDenied,
        isParentMode
    ) { profile, sub, denied, parentMode ->
        if (!parentMode) false
        else if (isAdmin) true
        else if (denied) false
        else if (profile == null) true
        else if (profile.isSuspended()) false
        else profile.canViewNotifications() || (sub?.isActivePaid() == true)
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val allAccounts: StateFlow<List<UserProfile>> = if (isAdmin) {
        repository.observeAllUsers(currentUserId)
            .guardStream(emptyList(), "Contas")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    } else {
        MutableStateFlow<List<UserProfile>>(emptyList()).asStateFlow()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val children: StateFlow<List<ChildProfile>> = combine(activeFamilyOwnerUid, isSuspended) { familyUid, suspended ->
        familyUid to suspended
    }.flatMapLatest { (familyUid, suspended) ->
        if (suspended) flowOf(emptyList())
        else repository.observeChildren(familyUid).guardStream(emptyList(), "Filhos")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeChild: StateFlow<ChildProfile?> = combine(children, _selectedChildId) { list, chosen ->
        list.firstOrNull { it.id == chosen } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val linkedChildProfile: StateFlow<ChildProfile?> = prefs
        .map { p ->
            if (p.selectedRole == UserRole.CHILD.name &&
                !p.pairedParentUid.isNullOrBlank() &&
                !p.pairedChildId.isNullOrBlank()
            ) {
                p.pairedParentUid to p.pairedChildId
            } else {
                null
            }
        }
        .distinctUntilChanged()
        .flatMapLatest { pair ->
            if (pair == null) flowOf(null)
            else repository.observeLinkedChildProfile(pair.first, pair.second)
        }
        .onEach { child ->
            val remoteHash = child?.parentUnlockHash
            if (!remoteHash.isNullOrBlank() && remoteHash != prefs.value.cachedChildUnlockHash) {
                preferences.setCachedChildUnlockHash(remoteHash)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val notifications: StateFlow<List<SharedNotification>> = combine(
        activeFamilyOwnerUid,
        canSubscribeNotifications,
        isSuspended,
        notificationsLimit
    ) { familyUid, allowed, suspended, limit ->
        Pair(Triple(familyUid, allowed, suspended), limit)
    }.flatMapLatest { (state, limit) ->
        val (familyUid, allowed, suspended) = state
        if (!allowed || suspended) {
            flowOf(emptyList())
        } else {
            repository.observeNotifications(familyUid, limit = limit)
                .onEach {
                    if (_notificationsAccessDenied.value) {
                        _notificationsAccessDenied.value = false
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        _notificationsAccessDenied.value = true
                    }
                    emit(emptyList())
                }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val callLogs: StateFlow<List<CallLogRecord>> = combine(
        activeFamilyOwnerUid,
        isParentMode,
        isSuspended,
        callLogsLimit
    ) { familyUid, parentMode, suspended, limit ->
        Pair(Triple(familyUid, parentMode, suspended), limit)
    }.flatMapLatest { (state, limit) ->
        val (familyUid, parentMode, suspended) = state
        if (!parentMode || suspended) flowOf(emptyList())
        else repository.observeCallLogs(familyUid, limit = limit).guardStream(emptyList(), "Chamadas")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val safeZones: StateFlow<List<SafeZone>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeSafeZones(familyUid).guardStream(emptyList(), "Zonas Seguras")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val locationHistory: StateFlow<List<LocationPoint>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeLocationHistory(familyUid).guardStream(emptyList(), "Localização")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val appUsage: StateFlow<List<AppUsageRecord>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeAppUsage(familyUid).guardStream(emptyList(), "Aplicações")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val alerts: StateFlow<List<AlertEvent>> = combine(
        activeFamilyOwnerUid,
        isParentMode,
        isSuspended
    ) { familyUid, parentMode, suspended ->
        Triple(familyUid, parentMode, suspended)
    }.flatMapLatest { (familyUid, parentMode, suspended) ->
        if (!parentMode || suspended) flowOf(emptyList())
        else repository.observeAlerts(familyUid).guardStream(emptyList(), "Alertas")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val alertPreferences: StateFlow<List<AlertPreference>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeAlertPreferences(familyUid).guardStream(emptyList(), "Preferências de alertas")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val auditLogs: StateFlow<List<AuditLog>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeAuditLogs(familyUid).guardStream(emptyList(), "Auditoria")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val aiInsights: StateFlow<List<AiInsight>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeAiInsights(familyUid).guardStream(emptyList(), "Relatórios IA")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val guardians: StateFlow<List<GuardianMember>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeGuardians(familyUid).guardStream(emptyList(), "Encarregados")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val ownerPairingCodes: StateFlow<List<PairingCode>> = activeFamilyOwnerUid
        .flatMapLatest { familyUid ->
            repository.observeOwnerPairingCodes(familyUid).guardStream(emptyList(), "Códigos")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerGuardianInvites: StateFlow<List<GuardianInvite>> = repository.observeOwnerGuardianInvites(currentUserId)
        .guardStream(emptyList(), "Convites")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            SyncWorker.schedulePeriodic(appContext)
            val user = Firebase.auth.currentUser
            val currentRole = UserRole.fromRaw(prefs.value.selectedRole)
            repository.ensureUserProfile(
                role = currentRole,
                displayName = user?.displayName ?: "Encarregado",
                photoUrl = user?.photoUrl?.toString(),
                email = user?.email
            ).onSuccess { reused ->
                if (reused) {
                    _deviceTrialReused.value = true
                }
            }
            refreshBillingServerStatusInternal()
        }
        // Auto-approve any pairing code claimed by a child device for this parent account
        viewModelScope.launch {
            ownerPairingCodes.collect { codes ->
                codes.filter { it.used && !it.claimedByUid.isNullOrBlank() }.forEach { code ->
                    val targetChild = children.value.firstOrNull { it.id == code.childId }
                    val alreadyLinked = targetChild?.linkedDeviceUid == code.claimedByUid
                    val swapBlockedOnTrial = isTrialRestricted.value &&
                        !targetChild?.linkedDeviceUid.isNullOrBlank() &&
                        !alreadyLinked
                    if (!alreadyLinked && !swapBlockedOnTrial && code.claimedByUid != null) {
                        repository.approveLinkedDevice(
                            deviceUid = code.claimedByUid,
                            childId = code.childId,
                            childName = code.childName,
                            code = code.id
                        )
                    }
                }
            }
        }
        // Trigger an immediate catch-up sync whenever connectivity returns after being offline
        viewModelScope.launch {
            var wasOffline = false
            isOnline.collect { online ->
                if (online && wasOffline) {
                    SyncWorker.enqueueImmediate(appContext)
                }
                wasOffline = !online
            }
        }
    }

    fun loadMoreNotifications() {
        _notificationsLimit.value = (_notificationsLimit.value + 500L).coerceAtMost(5000L)
    }

    fun loadMoreCallLogs() {
        _callLogsLimit.value = (_callLogsLimit.value + 250L).coerceAtMost(3000L)
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showMessage(text: String, isError: Boolean = false) {
        _bannerMessage.value = BannerMessage(text = text, isError = isError)
    }

    fun selectChild(childId: String) {
        _selectedChildId.value = childId
        viewModelScope.launch {
            preferences.setLastActiveChildId(childId)
        }
    }

    fun setRole(role: UserRole) {
        viewModelScope.launch {
            preferences.setSelectedRole(role.name)
            val user = Firebase.auth.currentUser
            repository.ensureUserProfile(
                role = role,
                displayName = user?.displayName ?: role.labelPt,
                photoUrl = user?.photoUrl?.toString(),
                email = user?.email
            ).onSuccess { reused ->
                if (reused) {
                    _deviceTrialReused.value = true
                }
            }
        }
    }

    // ---- Admin Account Management ----

    fun adminActivateAccount(target: UserProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adminUpdateAccountStatus(target.id, AccountStatus.ACTIVE)
            _isBusy.value = false
            res.onSuccess {
                showMessage("Conta de ${target.displayName} activada com acesso total.")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun adminSuspendAccount(target: UserProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adminUpdateAccountStatus(target.id, AccountStatus.SUSPENDED)
            _isBusy.value = false
            res.onSuccess {
                showMessage("Conta de ${target.displayName} suspensa.")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun adminResetTrial(target: UserProfile, days: Int = 5) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adminResetTrial(target.id, days)
            _isBusy.value = false
            res.onSuccess {
                showMessage("Teste grátis de $days dias renovado para ${target.displayName}.")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    // ---- Individual Billing (Worker-Verified Live Payments — PAY Confirmation Required) ----

    private suspend fun refreshBillingServerStatusInternal(): BillingServerStatus? {
        return when (val statusRes = billingApiClient.getServerStatus()) {
            is BillingApiResult.Success -> {
                _billingServerStatus.value = statusRes.data
                statusRes.data
            }
            else -> _billingServerStatus.value
        }
    }

    fun checkBillingServerStatus() {
        viewModelScope.launch {
            refreshBillingServerStatusInternal()
        }
    }

    fun startBillingCheckout(
        provider: BillingPaymentMethod,
        phoneDigits: String,
        planId: String = BILLING_PLAN_ID
    ) {
        viewModelScope.launch {
            val profile = userProfile.value
            val localRole = UserRole.fromRaw(prefs.value.selectedRole)
            if (isSuspended.value || profile?.isSuspended() == true) {
                showMessage("Conta suspensa.", isError = true)
                return@launch
            }
            if (profile == null || profile.role != UserRole.PARENT.name || localRole != UserRole.PARENT) {
                showMessage("Apenas encarregados elegíveis.", isError = true)
                return@launch
            }
            _isBusy.value = true
            val serverStatus = if (_billingServerStatus.value?.canAcceptLiveCheckout == true) {
                _billingServerStatus.value
            } else {
                refreshBillingServerStatusInternal()
            }
            if (serverStatus?.canAcceptLiveCheckout != true) {
                _isBusy.value = false
                showMessage("Pagamentos indisponíveis.", isError = true)
                return@launch
            }
            val idempotencyKey = preferences.getOrCreateBillingIdempotencyKey(provider.name, phoneDigits, planId)
            val result = billingApiClient.createCheckout(provider, phoneDigits, idempotencyKey, planId)
            _isBusy.value = false
            when (result) {
                is BillingApiResult.Disabled -> showMessage(result.message)
                is BillingApiResult.Success -> {
                    val statusEnum = BillingOrderStatus.fromRaw(result.data.status)
                    val orderId = result.data.orderId
                    val shortRef = orderId.removePrefix("ord_").take(8).uppercase()
                    if (orderId.isBlank()) {
                        showMessage("Pedido enviado. Aguarde no telemóvel.")
                    } else if (statusEnum == BillingOrderStatus.PENDING) {
                        preferences.setPendingBillingOrderId(orderId)
                        showMessage(
                            "Pedido #$shortRef enviado. Confirme no ${provider.labelPt}."
                        )
                    } else if (statusEnum == BillingOrderStatus.PAID) {
                        preferences.clearPendingBillingAttempt()
                        showMessage("Pago (#$shortRef). +${result.data.durationDays} dias activos!")
                    } else {
                        preferences.clearPendingBillingAttempt()
                        showMessage("Pedido #$shortRef: ${statusEnum.labelPt}.", isError = true)
                    }
                }
                is BillingApiResult.AuthError -> showMessage(result.message, isError = true)
                is BillingApiResult.HttpError -> {
                    if (result.code == 503 && result.rawCode == "live_payments_disabled") {
                        _billingServerStatus.value = serverStatus.copy(livePaymentsEnabled = false)
                    }
                    if (result.code == 400) {
                        preferences.clearPendingBillingAttempt()
                    }
                    if (result.code == 409) {
                        billingApiClient.getSubscription()
                    }
                    showMessage(result.message, isError = true)
                }
                is BillingApiResult.NetworkError -> showMessage(result.message, isError = true)
            }
        }
    }

    fun refreshBillingStatusFromWorker() {
        viewModelScope.launch {
            _isBusy.value = true
            val serverStatus = refreshBillingServerStatusInternal()
            val pendingOrderId = prefs.value.pendingBillingOrderId
            if (!pendingOrderId.isNullOrBlank()) {
                when (val orderRes = billingApiClient.getOrder(pendingOrderId)) {
                    is BillingApiResult.Success -> {
                        val st = BillingOrderStatus.fromRaw(orderRes.data.status)
                        val shortRef = orderRes.data.orderId.removePrefix("ord_").take(8).uppercase()
                        if (st != BillingOrderStatus.PENDING) {
                            preferences.clearPendingBillingAttempt()
                        }
                        showMessage("Pedido #$shortRef: ${st.labelPt}.")
                    }
                    is BillingApiResult.Disabled -> showMessage(orderRes.message)
                    is BillingApiResult.AuthError -> showMessage(orderRes.message, isError = true)
                    is BillingApiResult.HttpError -> {
                        if (orderRes.code == 404) {
                            preferences.clearPendingBillingAttempt()
                        }
                        showMessage(orderRes.message, isError = true)
                    }
                    is BillingApiResult.NetworkError -> showMessage(orderRes.message, isError = true)
                }
            } else {
                when (val subRes = billingApiClient.getSubscription()) {
                    is BillingApiResult.Success -> {
                        val liveNote = if (serverStatus?.canAcceptLiveCheckout == true) {
                            "Pagamentos activos."
                        } else {
                            "A verificar servidor."
                        }
                        showMessage("Subscrição: ${subRes.data.status}. $liveNote")
                    }
                    is BillingApiResult.Disabled -> showMessage(subRes.message)
                    is BillingApiResult.AuthError -> showMessage(subRes.message, isError = true)
                    is BillingApiResult.HttpError -> showMessage(subRes.message, isError = true)
                    is BillingApiResult.NetworkError -> showMessage(subRes.message, isError = true)
                }
            }
            _isBusy.value = false
        }
    }

    fun clearPendingBillingAttempt() {
        viewModelScope.launch {
            preferences.clearPendingBillingAttempt()
            showMessage("Tentativa limpa.")
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferences.setDarkTheme(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setBiometricLock(enabled)
            repository.updateBiometricPreference(enabled)
            showMessage(
                if (enabled) "Bloqueio biométrico activado no painel parental."
                else "Bloqueio biométrico desactivado."
            )
        }
    }

    fun setAiConsent(allowed: Boolean) {
        viewModelScope.launch { preferences.setAllowAiAnalysis(allowed) }
    }

    fun addChild(
        name: String,
        age: Int?,
        deviceModel: String,
        dailyLimitMinutes: Int,
        studySchedule: String,
        bedtimeSchedule: String,
        childPassword: String = "",
        onBlockedByTrial: (() -> Unit)? = null,
        onBlockedByUnpaired: ((ChildProfile) -> Unit)? = null,
        onCreated: ((ChildProfile) -> Unit)? = null
    ) {
        if (isTrialAddBlocked(isTrialRestricted.value, children.value)) {
            showMessage(
                "O teste de 5 dias permite apenas 1 perfil de filho, sem troca. Renove o plano (200 MT) para adicionar mais perfis.",
                isError = true
            )
            onBlockedByTrial?.invoke()
            return
        }
        val pendingChild = findUnpairedChild(children.value)
        if (pendingChild != null) {
            showMessage(
                "Emparelhe primeiro o perfil de ${pendingChild.name} antes de adicionar outro filho.",
                isError = true
            )
            onBlockedByUnpaired?.invoke(pendingChild)
            return
        }
        if (name.isBlank()) {
            showMessage("Introduza o nome do filho.", isError = true)
            return
        }
        if (!ChildLockHelper.isValidPassword(childPassword)) {
            showMessage("Defina uma senha entre 4 e 24 caracteres para o painel do filho.", isError = true)
            return
        }
        val unlockHash = ChildLockHelper.hashPassword(childPassword)
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addChild(
                name = name,
                age = age,
                deviceModel = deviceModel,
                dailyLimitMinutes = dailyLimitMinutes,
                studySchedule = studySchedule,
                bedtimeSchedule = bedtimeSchedule,
                parentUnlockHash = unlockHash
            )
            _isBusy.value = false
            result.onSuccess { newId ->
                _selectedChildId.value = newId
                showMessage("Perfil de $name criado com senha. Emparelhe o dispositivo e active as notificações.")
                onCreated?.invoke(
                    ChildProfile(
                        id = newId,
                        userId = currentUserId,
                        name = name.trim(),
                        age = age,
                        deviceModel = deviceModel.trim().ifBlank { "Telemóvel Android" },
                        dailyLimitMinutes = dailyLimitMinutes,
                        studySchedule = studySchedule,
                        bedtimeSchedule = bedtimeSchedule,
                        parentUnlockHash = unlockHash
                    )
                )
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun updateChildRules(
        childId: String,
        name: String,
        dailyLimitMinutes: Int,
        studySchedule: String,
        bedtimeSchedule: String,
        sharingNotifications: Boolean,
        sharingLocation: Boolean,
        sharingAppUsage: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.updateChildRules(
                childId = childId,
                name = name,
                dailyLimitMinutes = dailyLimitMinutes,
                studySchedule = studySchedule,
                bedtimeSchedule = bedtimeSchedule,
                sharingNotifications = sharingNotifications,
                sharingLocation = sharingLocation,
                sharingAppUsage = sharingAppUsage
            )
            result.onSuccess {
                showMessage("Regras e permissões guardadas.")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun deleteChild(child: ChildProfile, onDeleted: (() -> Unit)? = null) {
        if (isTrialRestricted.value) {
            showMessage(
                "No teste gratuito de 5 dias não é possível eliminar ou trocar o perfil do filho.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteChild(
                childId = child.id,
                childName = child.name,
                linkedDeviceUid = child.linkedDeviceUid
            )
            _isBusy.value = false
            res.onSuccess {
                if (_selectedChildId.value == child.id) {
                    _selectedChildId.value = null
                }
                if (_activePairingCode.value?.childId == child.id) {
                    _activePairingCode.value = null
                }
                if (prefs.value.lastActiveChildId == child.id) {
                    preferences.setLastActiveChildId(null)
                }
                showMessage("Conta/perfil de ${child.name} eliminado com sucesso.")
                onDeleted?.invoke()
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun setChildUnlockPassword(
        child: ChildProfile,
        rawPassword: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateChildUnlockPassword(child.id, child.name, rawPassword)
            _isBusy.value = false
            result.onSuccess {
                showMessage("Senha de desbloqueio guardada para ${child.name}.")
                onSuccess()
            }.onFailure { err ->
                showMessage(err.message ?: friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun generatePairingCode(child: ChildProfile) {
        if (isTrialRestricted.value && !child.linkedDeviceUid.isNullOrBlank()) {
            showMessage(
                "No teste gratuito de 5 dias não é possível trocar o dispositivo emparelhado.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val familyName = userProfile.value?.displayName?.let { "Família $it" } ?: "Family Guard"
            val result = repository.generatePairingCode(child.id, child.name, familyName)
            _isBusy.value = false
            result.onSuccess { code ->
                _activePairingCode.value = code
                showMessage("Código ${code.id} gerado (válido por 15 min).")
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun clearActivePairingCode() {
        _activePairingCode.value = null
    }

    fun claimPairingCode(code: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.claimPairingCode(code)
            _isBusy.value = false
            result.onSuccess { pairing ->
                preferences.setPairedLink(pairing.ownerId, pairing.childId, pairing.childName)
                showMessage("Dispositivo vinculado a ${pairing.familyLabel} (${pairing.childName}).")
                onSuccess()
            }.onFailure { err ->
                showMessage(err.message ?: "Código inválido ou expirado.", isError = true)
            }
        }
    }

    fun revokeDevice(child: ChildProfile) {
        if (isTrialRestricted.value) {
            showMessage(
                "No teste gratuito de 5 dias não é possível desvincular ou trocar o dispositivo.",
                isError = true
            )
            return
        }
        val deviceUid = child.linkedDeviceUid ?: return
        viewModelScope.launch {
            repository.revokeLinkedDevice(child.id, deviceUid, child.name)
                .onSuccess { showMessage("Dispositivo desvinculado de ${child.name}.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun requestLocationRefresh(child: ChildProfile) {
        viewModelScope.launch {
            val point = LocationHelper.getCurrentLocation(appContext)
            if (point == null) {
                showMessage(
                    "Permissão de localização ou GPS indisponível. Active a localização no dispositivo.",
                    isError = true
                )
                return@launch
            }
            // Check geofence crossings
            var zoneEvent: String? = null
            var label = "Posição GPS actualizada"
            for (zone in safeZones.value.filter { it.childId == child.id }) {
                val dist = LocationHelper.distanceMeters(
                    point.latitude, point.longitude, zone.latitude, zone.longitude
                )
                if (dist <= zone.radiusMeters) {
                    zoneEvent = "Dentro de ${zone.name}"
                    label = zone.name
                    if (zone.alertOnEnter) {
                        repository.createAlert(
                            childId = child.id,
                            childName = child.name,
                            alertType = AlertType.GEOFENCE_ENTER,
                            severity = AlertSeverity.INFO,
                            title = "${child.name} entrou em ${zone.name}",
                            message = "Entrada detectada dentro do raio de ${zone.radiusMeters} m.",
                            latitude = point.latitude,
                            longitude = point.longitude
                        )
                    }
                    break
                }
            }
            repository.recordLocationPoint(
                childId = child.id,
                latitude = point.latitude,
                longitude = point.longitude,
                accuracyMeters = point.accuracyMeters.toDouble(),
                label = label,
                zoneEvent = zoneEvent
            ).onSuccess {
                showMessage("Localização actualizada com precisão de ${point.accuracyMeters.toInt()} m.")
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun addSafeZone(
        child: ChildProfile,
        name: String,
        zoneType: ZoneType,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        alertOnEnter: Boolean,
        alertOnExit: Boolean
    ) {
        viewModelScope.launch {
            repository.addSafeZone(
                childId = child.id,
                name = name,
                zoneType = zoneType,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                alertOnEnter = alertOnEnter,
                alertOnExit = alertOnExit
            ).onSuccess {
                showMessage("Zona segura \"$name\" criada.")
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun deleteSafeZone(zone: SafeZone) {
        viewModelScope.launch {
            repository.deleteSafeZone(zone.id, zone.name)
                .onSuccess { showMessage("Zona \"${zone.name}\" removida.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun shareNotificationManually(
        childId: String,
        appName: String,
        category: NotificationCategory,
        content: String,
        allowPreview: Boolean,
        direction: com.example.data.model.MessageDirection = com.example.data.model.MessageDirection.INCOMING
    ) {
        viewModelScope.launch {
            val targetOwner = prefs.value.pairedParentUid.takeIf { prefs.value.selectedRole == UserRole.CHILD.name }
            repository.recordSharedNotification(
                childId = childId,
                appName = appName,
                category = category,
                rawText = content,
                allowPreview = allowPreview,
                targetOwnerUid = targetOwner,
                direction = direction
            ).onSuccess {
                showMessage("Notificação filtrada e partilhada com segurança.")
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun syncCallLogsNow() {
        viewModelScope.launch {
            if (!CallLogHelper.hasCallLogPermission(appContext)) {
                showMessage("Active a permissão de registo de chamadas no telemóvel do filho.", isError = true)
                return@launch
            }
            val currentPrefs = prefs.value
            val isChildMode = currentPrefs.selectedRole == UserRole.CHILD.name
            val childId = if (isChildMode) {
                currentPrefs.pairedChildId ?: activeChild.value?.id
            } else {
                activeChild.value?.id
            } ?: run {
                showMessage("Vincule primeiro o dispositivo do filho.", isError = true)
                return@launch
            }
            val targetOwner = if (isChildMode) currentPrefs.pairedParentUid else currentUserId
            val ownerForDedup = targetOwner ?: currentUserId
            val lastTs = currentPrefs.lastSyncedCallTimestampMs
            val entries = withContext(Dispatchers.IO) {
                CallLogHelper.readRecentCallLogs(appContext, limit = 500)
                    .filter {
                        !NotificationDedupStore.contains(
                            appContext,
                            ownerForDedup,
                            childId,
                            CallLogHelper.buildCallDocId(it)
                        )
                    }
            }
            if (entries.isEmpty()) {
                showMessage("Sem novas chamadas para sincronizar.")
                return@launch
            }
            _isBusy.value = true
            val res = repository.recordCallLogs(childId, entries, targetOwner)
            _isBusy.value = false
            res.onSuccess { (count, maxTs) ->
                if (maxTs > lastTs) {
                    preferences.setLastSyncedCallTimestampMs(maxTs)
                }
                showMessage("$count chamada(s) sincronizada(s) com sucesso.")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun syncChildTelemetryNow() {
        viewModelScope.launch {
            SyncWorker.enqueueImmediate(appContext)
            if (UsageStatsHelper.hasUsageStatsPermission(appContext)) {
                showMessage("Sincronização de tempo de ecrã e localização iniciada.")
            } else {
                showMessage("Sincronização de dispositivo iniciada.")
            }
        }
    }

    fun setAutoLocationSync(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoLocationSyncEnabled(enabled)
            if (enabled) SyncWorker.enqueueImmediate(appContext)
            showMessage(
                if (enabled) "Localização periódica activada."
                else "Localização periódica desactivada."
            )
        }
    }

    fun markAlertNotified(createdAtMs: Long) {
        viewModelScope.launch {
            preferences.setLastNotifiedAlertMs(createdAtMs)
        }
    }

    fun markNotificationThreadsRead(updates: Map<String, Long>) {
        if (updates.isEmpty()) return
        viewModelScope.launch {
            preferences.markThreadsRead(updates)
        }
    }

    fun setNotificationAppMuted(appName: String, muted: Boolean) {
        viewModelScope.launch {
            preferences.setMutedNotificationApp(appName, muted)
        }
    }

    fun setMutedNotificationApps(mutedApps: Set<String>) {
        viewModelScope.launch {
            preferences.setMutedNotificationApps(mutedApps)
        }
    }

    fun upsertAppRule(
        appId: String?,
        childId: String,
        appName: String,
        category: AppCategory,
        minutesToday: Int,
        weeklyMinutes: Int,
        dailyLimitMinutes: Int,
        blockedDuringStudy: Boolean,
        blockedDuringRest: Boolean,
        newlyInstalled: Boolean = false
    ) {
        viewModelScope.launch {
            repository.upsertAppUsageRule(
                appId = appId,
                childId = childId,
                appName = appName,
                category = category,
                minutesToday = minutesToday,
                weeklyMinutes = weeklyMinutes,
                dailyLimitMinutes = dailyLimitMinutes,
                blockedDuringStudy = blockedDuringStudy,
                blockedDuringRest = blockedDuringRest,
                newlyInstalled = newlyInstalled
            ).onSuccess {
                showMessage("Regra para $appName actualizada.")
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun triggerSos() {
        viewModelScope.launch {
            _isBusy.value = true
            val gps = LocationHelper.getCurrentLocation(appContext)
            val isChildMode = prefs.value.selectedRole == UserRole.CHILD.name
            val childId = if (isChildMode) prefs.value.pairedChildId ?: activeChild.value?.id ?: "child_device"
            else activeChild.value?.id ?: "child_device"
            val childName = if (isChildMode) prefs.value.pairedChildName ?: userProfile.value?.displayName ?: "Filho"
            else activeChild.value?.name ?: "Filho"
            val targetOwner = if (isChildMode) prefs.value.pairedParentUid else currentUserId

            val result = repository.triggerSosAlert(
                childId = childId,
                childName = childName,
                latitude = gps?.latitude,
                longitude = gps?.longitude,
                targetOwnerUid = targetOwner
            )
            _isBusy.value = false
            result.onSuccess {
                showMessage("Pedido SOS enviado ao encarregado com localização e bateria!")
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }

    fun acknowledgeAlert(alertId: String) {
        viewModelScope.launch {
            repository.acknowledgeAlert(alertId)
                .onSuccess { showMessage("Alerta marcado como lido.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun updateAlertPreference(type: AlertType, enabled: Boolean, threshold: Int) {
        viewModelScope.launch {
            repository.updateAlertPreference(type, enabled, threshold)
                .onSuccess { showMessage("Alerta \"${type.labelPt}\" actualizado.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun addGuardian(name: String, email: String, roleLabel: String) {
        viewModelScope.launch {
            repository.addGuardian(name, email, roleLabel)
                .onSuccess { showMessage("Contacto registado. Gere um convite para dar acesso real.") }
                .onFailure { showMessage(it.message ?: friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun generateGuardianInvite(roleLabel: String, invitedEmail: String?) {
        viewModelScope.launch {
            _isBusy.value = true
            val familyName = userProfile.value?.displayName?.let { "Família $it" } ?: "Família Guard"
            val result = repository.generateGuardianInvite(roleLabel, familyName, invitedEmail)
            _isBusy.value = false
            result.onSuccess { invite ->
                _activeGuardianInvite.value = invite
                showMessage("Convite ${invite.id} gerado (válido por 24 horas).")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun clearActiveGuardianInvite() {
        _activeGuardianInvite.value = null
    }

    fun revokeGuardianInvite(code: String) {
        viewModelScope.launch {
            repository.revokeGuardianInvite(code)
                .onSuccess { showMessage("Convite revogado.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun joinFamilyWithCode(code: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.claimAndJoinFamily(code)
            _isBusy.value = false
            result.onSuccess { invite ->
                _selectedChildId.value = null
                showMessage("Aderiu a ${invite.familyLabel} como ${invite.roleLabel}!")
                onSuccess()
            }.onFailure { err ->
                showMessage(err.message ?: friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun leaveSharedFamily() {
        val ownerUid = activeFamilyOwnerUid.value
        if (ownerUid == currentUserId) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.leaveSharedFamily(ownerUid)
            _isBusy.value = false
            result.onSuccess {
                _selectedChildId.value = null
                showMessage("Saiu da família partilhada. A mostrar a sua conta.")
            }.onFailure { err ->
                showMessage(friendlyFirestoreMessage(err), isError = true)
            }
        }
    }

    fun removeGuardian(guardian: GuardianMember) {
        viewModelScope.launch {
            repository.removeGuardian(guardian.id, guardian.displayName)
                .onSuccess { showMessage("Encarregado removido e acesso revogado.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it), isError = true) }
        }
    }

    fun runAiAnalysis(child: ChildProfile, reportType: AiReportType, optionalNote: String) {
        if (!prefs.value.allowAiAnalysis) {
            showMessage(
                "Autorize primeiro a análise inteligente nas definições de privacidade.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            val childApps = appUsage.value.filter { it.childId == child.id }
            val childNotifs = notifications.value.filter { it.childId == child.id }
            val result = aiRepository.generateParentalReport(
                reportType = reportType,
                child = child,
                apps = childApps,
                notifications = childNotifs,
                optionalSharedNote = optionalNote
            )
            result.onSuccess { analysis ->
                repository.saveAiInsight(
                    childId = child.id,
                    reportType = reportType.name,
                    summary = analysis.summary,
                    riskLevel = analysis.riskLevel,
                    cyberbullyingNote = analysis.cyberbullyingNote,
                    recommendations = analysis.recommendations
                )
                _aiState.value = AiUiState.Success(
                    AiInsight(
                        userId = currentUserId,
                        childId = child.id,
                        reportType = reportType.name,
                        summary = analysis.summary,
                        riskLevel = analysis.riskLevel,
                        cyberbullyingNote = analysis.cyberbullyingNote,
                        recommendations = analysis.recommendations,
                        generatedAtMs = System.currentTimeMillis()
                    )
                )
            }.onFailure { err ->
                _aiState.value = AiUiState.Error(
                    err.localizedMessage ?: "Não foi possível gerar a análise neste momento."
                )
            }
        }
    }

    fun triggerManualSync() {
        SyncWorker.enqueueImmediate(appContext)
        activeChild.value?.let { child ->
            viewModelScope.launch {
                repository.syncChildDeviceStatus(child.id)
                showMessage("Sincronização executada.")
            }
        } ?: showMessage("Sincronização em segundo plano iniciada.")
    }

    fun deleteAllData(onComplete: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteAllFamilyData()
            _isBusy.value = false
            res.onSuccess { outcome ->
                preferences.clearPairedLink()
                when (outcome) {
                    FamilyGuardRepository.AccountDeletionOutcome.Completed -> {
                        showMessage("A sua conta e dados pessoais foram eliminados. O registo do teste de 5 dias deste dispositivo permanece protegido.")
                    }
                    FamilyGuardRepository.AccountDeletionOutcome.DataDeletedReauthRequired -> {
                        showMessage(
                            "Dados eliminados. Para concluir a remoção do login Google, inicie sessão novamente e toque em Eliminar conta e dados.",
                            isError = true
                        )
                    }
                }
                onComplete()
            }.onFailure {
                showMessage(friendlyFirestoreMessage(it), isError = true)
            }
        }
    }
}
