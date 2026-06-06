package com.example.data

import kotlinx.coroutines.flow.Flow

class MatchRepository(private val matchDao: MatchDao) {
    val allMatches: Flow<List<MatchRecord>> = matchDao.getAllMatches()

    suspend fun insertMatch(match: MatchRecord) {
        matchDao.insertMatch(match)
    }

    suspend fun clearHistory() {
        matchDao.clearHistory()
    }
}
