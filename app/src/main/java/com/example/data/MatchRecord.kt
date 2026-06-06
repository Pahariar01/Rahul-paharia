package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "match_records")
data class MatchRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val gameMode: String,
    val player1Score: Int,
    val player2Score: Int,
    val winner: String,
    val timestamp: Long = System.currentTimeMillis(),
    val durationSeconds: Int = 0
)
