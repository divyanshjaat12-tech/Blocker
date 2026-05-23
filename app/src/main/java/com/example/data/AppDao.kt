package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    // --- Blocked Websites Queries ---
    @Query("SELECT * FROM blocked_websites ORDER BY createdAt DESC")
    fun getAllBlockedWebsites(): Flow<List<BlockedWebsite>>

    @Query("SELECT * FROM blocked_websites WHERE isBlocked = 1")
    fun getBlockedWebsitesSync(): List<BlockedWebsite>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockedWebsite(website: BlockedWebsite)

    @Query("DELETE FROM blocked_websites WHERE domain = :domain")
    suspend fun deleteBlockedWebsite(domain: String)


    // --- App Limits Queries ---
    @Query("SELECT * FROM app_limits ORDER BY appName ASC")
    fun getAllAppLimits(): Flow<List<AppLimit>>

    @Query("SELECT * FROM app_limits")
    fun getAppLimitsSync(): List<AppLimit>

    @Query("SELECT * FROM app_limits WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppLimit(packageName: String): AppLimit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppLimit(appLimit: AppLimit)

    @Query("UPDATE app_limits SET usedTodayMs = :usedTodayMs, lastUpdatedDate = :date, isBlockedNow = :isBlockedNow WHERE packageName = :packageName")
    suspend fun updateAppUsage(packageName: String, usedTodayMs: Long, date: String, isBlockedNow: Boolean)

    @Query("DELETE FROM app_limits WHERE packageName = :packageName")
    suspend fun deleteAppLimit(packageName: String)


    // --- Security Configs Queries ---
    @Query("SELECT value FROM security_config WHERE `key` = :key LIMIT 1")
    suspend fun getConfigValue(key: String): String?

    @Query("SELECT * FROM security_config WHERE `key` = :key LIMIT 1")
    fun getConfigFlow(key: String): Flow<SecurityConfig?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConfig(config: SecurityConfig)

    @Query("DELETE FROM security_config WHERE `key` = :key")
    suspend fun deleteConfig(key: String)
}
