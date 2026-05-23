package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_websites")
data class BlockedWebsite(
    @PrimaryKey val domain: String, // e.g. "facebook.com", "instagram.com"
    val isBlocked: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_limits")
data class AppLimit(
    @PrimaryKey val packageName: String,
    val appName: String,
    val limitMinutes: Int, // Daily limit in minutes. 0 means completely blocked!
    val usedTodayMs: Long = 0L,
    val lastUpdatedDate: String = "", // Format: "yyyy-MM-dd" to easily reset at midnight
    val isBlockedNow: Boolean = false
)

@Entity(tableName = "security_config")
data class SecurityConfig(
    @PrimaryKey val key: String, // e.g., "password_hash", "vpn_enabled", "limiter_enabled"
    val value: String
)
