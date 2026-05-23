package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppLimit
import com.example.data.AppRepository
import com.example.data.BlockedWebsite
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: AppRepository
    
    val blockedWebsites: StateFlow<List<BlockedWebsite>>
    val appLimits: StateFlow<List<AppLimit>>
    val isVpnEnabled: StateFlow<Boolean>
    val isLimiterEnabled: StateFlow<Boolean>
    val isPornBlockEnabled: StateFlow<Boolean>
    val isNudityBlurEnabled: StateFlow<Boolean>
    val isShortsBlockEnabled: StateFlow<Boolean>
    val shortsLimitMinutes: StateFlow<Int>
    val shortsUsedTodayMs: StateFlow<Long>

    private val _isPasswordSet = MutableStateFlow(false)
    val isPasswordSet: StateFlow<Boolean> = _isPasswordSet.asStateFlow()

    init {
        val db = AppDatabase.getDatabase(application)
        repository = AppRepository(db.appDao())

        blockedWebsites = repository.allBlockedWebsites
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        appLimits = repository.allAppLimits
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        isVpnEnabled = repository.isVpnEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        isLimiterEnabled = repository.isLimiterEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        isPornBlockEnabled = repository.isPornBlockEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        isNudityBlurEnabled = repository.isNudityBlurEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        isShortsBlockEnabled = repository.isShortsBlockEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        shortsLimitMinutes = repository.shortsLimitMinutesFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 15)

        shortsUsedTodayMs = repository.shortsUsedTodayMsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

        checkPasswordExists()
    }

    fun checkPasswordExists() {
        viewModelScope.launch {
            _isPasswordSet.value = repository.isPasswordSet()
        }
    }

    fun addBlockedWebsite(domain: String) {
        viewModelScope.launch {
            repository.addBlockedWebsite(domain)
        }
    }

    fun removeBlockedWebsite(domain: String) {
        viewModelScope.launch {
            repository.removeBlockedWebsite(domain)
        }
    }

    fun addAppLimit(packageName: String, appName: String, limitMinutes: Int) {
        viewModelScope.launch {
            repository.addOrUpdateAppLimit(packageName, appName, limitMinutes)
        }
    }

    fun removeAppLimit(packageName: String) {
        viewModelScope.launch {
            repository.removeAppLimit(packageName)
        }
    }

    fun setVpnEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setVpnEnabled(enabled)
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setLimiterEnabled(enabled)
        }
    }

    fun setPornBlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPornBlockEnabled(enabled)
        }
    }

    fun setNudityBlurEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNudityBlurEnabled(enabled)
        }
    }

    fun setShortsBlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShortsBlockEnabled(enabled)
        }
    }

    fun setShortsLimitMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setShortsLimitMinutes(minutes)
        }
    }

    fun savePassword(password: String) {
        viewModelScope.launch {
            repository.setPassword(password)
            _isPasswordSet.value = true
        }
    }

    suspend fun verifyPassword(password: String): Boolean {
        return repository.checkPassword(password)
    }
}
