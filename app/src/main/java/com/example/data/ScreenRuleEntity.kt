package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object RuleTargetType {
    const val APP = "APP"
    const val WEB = "WEB"
}

object RuleElementType {
    const val TEXT = "TEXT"
    const val IMAGE = "IMAGE"
}

object RuleActionMode {
    const val REPLACE_TEXT = "REPLACE_TEXT"
    const val HIDE = "HIDE"
    const val REPLACE_IMAGE = "REPLACE_IMAGE"
}

@Entity(tableName = "screen_rules")
data class ScreenRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val targetType: String,
    val scopeKey: String,
    val scopeDisplayName: String,
    val elementType: String,
    val originalText: String,
    val selectorOrId: String,
    val occurrenceIndex: Int = 0,
    val actionMode: String,
    val newText: String = "",
    val customImagePath: String = "",
    val bgPatchPath: String = "",
    val refWidth: Int = 0,
    val refHeight: Int = 0,
    val refCenterX: Float = 0.5f,
    val refCenterY: Float = 0.5f,
    val fontSizePx: Float = 0f,
    val textAlign: Int = 0, // 0=start, 1=center, 2=end
    val bgColorArgb: Long = 0L,
    val textColorArgb: Long = 0L,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
