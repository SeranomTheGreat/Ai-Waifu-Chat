package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSender: Boolean, // true = sent by user, false = received (bot)
    val type: String, // "TEXT", "VOICE", "IMAGE"
    val extraPath: String? = null, // Path to local asset/file
    val voiceDuration: Int? = null // Voice message duration in seconds
)
