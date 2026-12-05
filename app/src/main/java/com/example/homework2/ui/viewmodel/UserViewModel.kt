package com.example.homework2.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.homework2.data.ApiClient
import com.example.homework2.data.NotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class KycStatus {
    NOT_STARTED, PENDING, IN_REVIEW, ACTION_REQUIRED, REJECTED, COMPLETED
}

class UserViewModel(application: Application) : AndroidViewModel(application) {

    private val apiClient = ApiClient(application.applicationContext)

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _kycStatus = MutableStateFlow(KycStatus.NOT_STARTED)
    val kycStatus: StateFlow<KycStatus> = _kycStatus.asStateFlow()

    private val _decisionNotes = MutableStateFlow("")
    val decisionNotes: StateFlow<String> = _decisionNotes.asStateFlow()

    private val _kycError = MutableStateFlow<String?>(null)
    val kycError: StateFlow<String?> = _kycError.asStateFlow()

    private val _username = MutableStateFlow("player")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    var frontIdUri: Uri? = null
    var frontIdName: String = ""
    var backIdUri: Uri? = null
    var backIdName: String = ""
    var proofAddressUri: Uri? = null
    var proofAddressName: String = ""

    fun setLoading(loading: Boolean) {
        _isLoading.value = loading
    }

    suspend fun loginWithCredentials(email: String, password: String): Pair<Boolean, String> {
        _isLoading.value = true
        return try {
            val result = apiClient.login(email, password)
            if (result.success) {
                _isLoggedIn.value = true
                _username.value = result.username.ifBlank { result.email.substringBefore("@") }
                _kycStatus.value = mapBackendStatus(result.kycStatus, "")
                refreshKycStatusInternal()
                refreshNotificationsInternal()
                Pair(true, "")
            } else {
                Pair(false, result.errorMessage)
            }
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun registerAndLogin(
        username: String,
        fullName: String,
        email: String,
        password: String,
        dob: String
    ): Pair<Boolean, String> {
        _isLoading.value = true
        return try {
            val reg = apiClient.register(username, fullName, email, password, dob)
            if (!reg.success) {
                return Pair(false, reg.errorMessage)
            }
            val loginRes = apiClient.login(email, password)
            if (loginRes.success) {
                _isLoggedIn.value = true
                _username.value = loginRes.username.ifBlank { username }
                _kycStatus.value = mapBackendStatus(loginRes.kycStatus, "")
                refreshNotificationsInternal()
                Pair(true, "")
            } else {
                Pair(false, loginRes.errorMessage)
            }
        } finally {
            _isLoading.value = false
        }
    }

    fun refreshKycStatus() {
        viewModelScope.launch {
            _isLoading.value = true
            _kycError.value = null
            try {
                refreshKycStatusInternal(reportError = true)
                refreshNotificationsInternal()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun clearKycError() {
        _kycError.value = null
    }

    fun refreshNotifications() {
        viewModelScope.launch {
            refreshNotificationsInternal()
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            if (apiClient.markAllNotificationsRead()) {
                _notifications.value = _notifications.value.map { it.copy(isRead = true) }
                _unreadCount.value = 0
            }
        }
    }

    suspend fun submitAndUploadKyc(): Pair<Boolean, String> {
        _isLoading.value = true
        return try {
            val submitRes = apiClient.submitKyc()
            if (!submitRes.success || submitRes.caseId <= 0L) {
                return Pair(false, submitRes.errorMessage)
            }
            val caseId = submitRes.caseId

            frontIdUri?.let { uri ->
                val (ok, err) = apiClient.uploadDocumentFromUri(caseId, "NATIONAL_ID_FRONT", uri)
                if (!ok) return Pair(false, err)
            }
            backIdUri?.let { uri ->
                val (ok, err) = apiClient.uploadDocumentFromUri(caseId, "NATIONAL_ID_BACK", uri)
                if (!ok) return Pair(false, err)
            }
            proofAddressUri?.let { uri ->
                val (ok, err) = apiClient.uploadDocumentFromUri(caseId, "PROOF_OF_ADDRESS", uri)
                if (!ok) return Pair(false, err)
            }

            _kycStatus.value = KycStatus.PENDING
            _decisionNotes.value = ""
            refreshNotificationsInternal()
            Pair(true, "")
        } finally {
            _isLoading.value = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            apiClient.logout()
        }
        _isLoggedIn.value = false
        _kycStatus.value = KycStatus.NOT_STARTED
        _decisionNotes.value = ""
        _username.value = "player"
        _notifications.value = emptyList()
        _unreadCount.value = 0
        frontIdUri = null
        frontIdName = ""
        backIdUri = null
        backIdName = ""
        proofAddressUri = null
        proofAddressName = ""
    }

    private suspend fun refreshKycStatusInternal(reportError: Boolean = false) {
        val statusRes = apiClient.getKycStatus()
        if (statusRes.success) {
            _kycStatus.value = mapBackendStatus(statusRes.kycStatus, statusRes.latestCaseStatus)
            _decisionNotes.value = statusRes.decisionNotes
            _kycError.value = null
        } else if (reportError) {
            _kycError.value = statusRes.errorMessage.ifBlank { "No se pudo actualizar el estado" }
        }
    }

    private suspend fun refreshNotificationsInternal() {
        val list = apiClient.getNotifications()
        _notifications.value = list
        _unreadCount.value = list.count { !it.isRead }
    }

    private fun mapBackendStatus(userKycStatus: String, latestCaseStatus: String): KycStatus {
        val source = if (latestCaseStatus.isNotBlank()) latestCaseStatus else userKycStatus
        return when (source.trim().uppercase()) {
            "APPROVED", "COMPLETED" -> KycStatus.COMPLETED
            "REJECTED" -> KycStatus.REJECTED
            "ACTION_REQUIRED", "INFO_REQUESTED" -> KycStatus.ACTION_REQUIRED
            "IN_REVIEW", "REVIEWING" -> KycStatus.IN_REVIEW
            "PENDING" -> KycStatus.PENDING
            else -> KycStatus.NOT_STARTED
        }
    }
}
