package com.adrian.assistant.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notifications")
data class NotificationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val sender: String,
    val message: String,
    val receivedAt: Long,
    val notificationKey: String
)
