package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

class AppRepository(private val appDao: AppDao) {

    // --- Blocked Websites ---
    val allBlockedWebsites: Flow<List<BlockedWebsite>> = appDao.getAllBlockedWebsites()

    fun getBlockedWebsitesSync(): List<BlockedWebsite> = appDao.getBlockedWebsitesSync()

    suspend fun addBlockedWebsite(domain: String) {
        val sanitized = sanitizeDomain(domain)
        if (sanitized.isNotEmpty()) {
            appDao.insertBlockedWebsite(BlockedWebsite(domain = sanitized))
        }
    }

    suspend fun removeBlockedWebsite(domain: String) {
        appDao.deleteBlockedWebsite(domain)
    }

    private fun sanitizeDomain(domain: String): String {
        return domain.trim().lowercase()
            .replace("https://", "")
            .replace("http://", "")
            .replace("www.", "")
            .split("/")[0]
    }


    // --- App Limits ---
    val allAppLimits: Flow<List<AppLimit>> = appDao.getAllAppLimits()

    fun getAppLimitsSync(): List<AppLimit> = appDao.getAppLimitsSync()

    suspend fun getAppLimit(packageName: String): AppLimit? = appDao.getAppLimit(packageName)

    suspend fun addOrUpdateAppLimit(packageName: String, appName: String, limitMinutes: Int) {
        val existing = appDao.getAppLimit(packageName)
        val limit = AppLimit(
            packageName = packageName,
            appName = appName,
            limitMinutes = limitMinutes,
            usedTodayMs = existing?.usedTodayMs ?: 0L,
            lastUpdatedDate = existing?.lastUpdatedDate ?: "",
            isBlockedNow = existing?.isBlockedNow ?: false
        )
        appDao.insertAppLimit(limit)
    }

    suspend fun updateAppUsage(packageName: String, usedMs: Long, dateString: String, isBlockedNow: Boolean) {
        appDao.updateAppUsage(packageName, usedMs, dateString, isBlockedNow)
    }

    suspend fun removeAppLimit(packageName: String) {
        appDao.deleteAppLimit(packageName)
    }


    // --- Password & Security Configuration ---
    val isVpnEnabledFlow: Flow<Boolean> = appDao.getConfigFlow("vpn_enabled")
        .map { it?.value?.toBoolean() ?: false }

    val isLimiterEnabledFlow: Flow<Boolean> = appDao.getConfigFlow("limiter_enabled")
        .map { it?.value?.toBoolean() ?: false }

    val isPornBlockEnabledFlow: Flow<Boolean> = appDao.getConfigFlow("porn_block_enabled")
        .map { it?.value?.toBoolean() ?: false }

    val isNudityBlurEnabledFlow: Flow<Boolean> = appDao.getConfigFlow("nudity_blur_enabled")
        .map { it?.value?.toBoolean() ?: false }

    val isShortsBlockEnabledFlow: Flow<Boolean> = appDao.getConfigFlow("shorts_block_enabled")
        .map { it?.value?.toBoolean() ?: false }

    val shortsLimitMinutesFlow: Flow<Int> = appDao.getConfigFlow("shorts_limit_minutes")
        .map { it?.value?.toIntOrNull() ?: 15 } // default to 15 mins of daily scrolling of shorts content

    val shortsUsedTodayMsFlow: Flow<Long> = appDao.getConfigFlow("shorts_used_today_ms")
        .map { it?.value?.toLongOrNull() ?: 0L }

    suspend fun getShortsLimitMinutes(): Int {
        return appDao.getConfigValue("shorts_limit_minutes")?.toIntOrNull() ?: 15
    }

    suspend fun setShortsLimitMinutes(minutes: Int) {
        appDao.insertConfig(SecurityConfig("shorts_limit_minutes", minutes.toString()))
    }

    suspend fun getShortsUsedTodayMs(): Long {
        return appDao.getConfigValue("shorts_used_today_ms")?.toLongOrNull() ?: 0L
    }

    suspend fun setShortsUsedTodayMs(ms: Long) {
        appDao.insertConfig(SecurityConfig("shorts_used_today_ms", ms.toString()))
    }

    suspend fun getShortsLastUpdatedDate(): String {
        return appDao.getConfigValue("shorts_last_updated_date") ?: ""
    }

    suspend fun setShortsLastUpdatedDate(dateStr: String) {
        appDao.insertConfig(SecurityConfig("shorts_last_updated_date", dateStr))
    }

    suspend fun isPasswordSet(): Boolean {
        return appDao.getConfigValue("password_hash") != null
    }

    suspend fun checkPassword(password: String): Boolean {
        val savedHash = appDao.getConfigValue("password_hash") ?: return false
        return hashPassword(password) == savedHash
    }

    suspend fun setPassword(password: String) {
        val hash = hashPassword(password)
        appDao.insertConfig(SecurityConfig("password_hash", hash))
    }

    suspend fun setVpnEnabled(enabled: Boolean) {
        appDao.insertConfig(SecurityConfig("vpn_enabled", enabled.toString()))
    }

    suspend fun setLimiterEnabled(enabled: Boolean) {
        appDao.insertConfig(SecurityConfig("limiter_enabled", enabled.toString()))
    }

    suspend fun setPornBlockEnabled(enabled: Boolean) {
        appDao.insertConfig(SecurityConfig("porn_block_enabled", enabled.toString()))
    }

    suspend fun setNudityBlurEnabled(enabled: Boolean) {
        appDao.insertConfig(SecurityConfig("nudity_blur_enabled", enabled.toString()))
    }

    suspend fun setShortsBlockEnabled(enabled: Boolean) {
        appDao.insertConfig(SecurityConfig("shorts_block_enabled", enabled.toString()))
    }

    suspend fun isPornBlockEnabledSync(): Boolean {
        return appDao.getConfigValue("porn_block_enabled")?.toBoolean() ?: false
    }

    suspend fun isNudityBlurEnabledSync(): Boolean {
        return appDao.getConfigValue("nudity_blur_enabled")?.toBoolean() ?: false
    }

    suspend fun isShortsBlockEnabledSync(): Boolean {
        return appDao.getConfigValue("shorts_block_enabled")?.toBoolean() ?: false
    }

    suspend fun setShortsUnlockTime(epochMs: Long) {
        appDao.insertConfig(SecurityConfig("shorts_unlocked_until", epochMs.toString()))
    }

    suspend fun getShortsUnlockTime(): Long {
        return appDao.getConfigValue("shorts_unlocked_until")?.toLongOrNull() ?: 0L
    }

    private fun hashPassword(password: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(password.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
