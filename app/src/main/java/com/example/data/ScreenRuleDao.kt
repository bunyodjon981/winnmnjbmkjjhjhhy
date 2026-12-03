package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScreenRuleDao {
    @Query("SELECT * FROM screen_rules ORDER BY updatedAt DESC")
    fun observeAllRules(): Flow<List<ScreenRuleEntity>>

    @Query("SELECT * FROM screen_rules WHERE isEnabled = 1 ORDER BY updatedAt DESC")
    fun observeEnabledRules(): Flow<List<ScreenRuleEntity>>

    @Query("SELECT * FROM screen_rules WHERE targetType = :targetType AND scopeKey = :scopeKey ORDER BY updatedAt DESC")
    fun observeRulesByScope(targetType: String, scopeKey: String): Flow<List<ScreenRuleEntity>>

    @Query("SELECT * FROM screen_rules WHERE targetType = :targetType AND scopeKey = :scopeKey AND isEnabled = 1")
    suspend fun getEnabledRulesForScope(targetType: String, scopeKey: String): List<ScreenRuleEntity>

    @Query(
        """
        SELECT * FROM screen_rules 
        WHERE targetType = :targetType 
          AND scopeKey = :scopeKey 
          AND elementType = :elementType
          AND (selectorOrId = :selectorOrId OR (:originalText != '' AND originalText = :originalText))
        ORDER BY updatedAt DESC
        LIMIT 1
        """
    )
    suspend fun findMatchingRule(
        targetType: String,
        scopeKey: String,
        elementType: String,
        selectorOrId: String,
        originalText: String
    ): ScreenRuleEntity?

    @Query("SELECT * FROM screen_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScreenRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: ScreenRuleEntity): Long

    @Query("UPDATE screen_rules SET isEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM screen_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM screen_rules")
    suspend fun deleteAll()
}
