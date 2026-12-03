package com.example.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow

class RuleRepository(
    private val dao: ScreenRuleDao,
    val imageHelper: ImageStorageHelper
) {
    val allRules: Flow<List<ScreenRuleEntity>> = dao.observeAllRules()
    val enabledRules: Flow<List<ScreenRuleEntity>> = dao.observeEnabledRules()

    fun observeRulesForScope(targetType: String, scopeKey: String): Flow<List<ScreenRuleEntity>> =
        dao.observeRulesByScope(targetType, scopeKey)

    suspend fun getEnabledRulesForScope(targetType: String, scopeKey: String): List<ScreenRuleEntity> =
        dao.getEnabledRulesForScope(targetType, scopeKey)

    suspend fun findMatchingRule(
        targetType: String,
        scopeKey: String,
        elementType: String,
        selectorOrId: String,
        originalText: String
    ): ScreenRuleEntity? = dao.findMatchingRule(targetType, scopeKey, elementType, selectorOrId, originalText)

    suspend fun saveRule(
        existingId: Long? = null,
        targetType: String,
        scopeKey: String,
        scopeDisplayName: String,
        elementType: String,
        originalText: String,
        selectorOrId: String,
        occurrenceIndex: Int,
        actionMode: String,
        newText: String = "",
        pickedImageUri: Uri? = null,
        existingImagePath: String = "",
        bgPatchPath: String = "",
        refWidth: Int = 0,
        refHeight: Int = 0,
        refCenterX: Float = 0.5f,
        refCenterY: Float = 0.5f,
        fontSizePx: Float = 0f,
        textAlign: Int = 0,
        bgColorArgb: Long = 0L,
        textColorArgb: Long = 0L
    ): Long {
        val resolvedImagePath = when {
            actionMode != RuleActionMode.REPLACE_IMAGE -> ""
            pickedImageUri != null -> imageHelper.copyAndOptimizeImage(pickedImageUri).orEmpty()
            else -> existingImagePath
        }

        val existing = if (existingId != null && existingId > 0L) {
            dao.getById(existingId)
        } else {
            dao.findMatchingRule(targetType, scopeKey, elementType, selectorOrId, originalText)
        }

        if (existing != null && existing.customImagePath.isNotBlank() && existing.customImagePath != resolvedImagePath) {
            imageHelper.deleteImageFile(existing.customImagePath)
        }
        val resolvedBgPatchPath = bgPatchPath.ifBlank { existing?.bgPatchPath.orEmpty() }
        if (existing != null && existing.bgPatchPath.isNotBlank() && existing.bgPatchPath != resolvedBgPatchPath) {
            imageHelper.deleteImageFile(existing.bgPatchPath)
        }

        val now = System.currentTimeMillis()
        val entity = ScreenRuleEntity(
            id = existing?.id ?: 0L,
            targetType = targetType,
            scopeKey = scopeKey,
            scopeDisplayName = scopeDisplayName,
            elementType = elementType,
            originalText = originalText,
            selectorOrId = selectorOrId,
            occurrenceIndex = occurrenceIndex,
            actionMode = actionMode,
            newText = if (actionMode == RuleActionMode.REPLACE_TEXT) newText else "",
            customImagePath = resolvedImagePath,
            bgPatchPath = resolvedBgPatchPath,
            refWidth = if (refWidth > 0) refWidth else (existing?.refWidth ?: 0),
            refHeight = if (refHeight > 0) refHeight else (existing?.refHeight ?: 0),
            refCenterX = if (refWidth > 0) refCenterX else (existing?.refCenterX ?: 0.5f),
            refCenterY = if (refHeight > 0) refCenterY else (existing?.refCenterY ?: 0.5f),
            fontSizePx = if (fontSizePx > 0f) fontSizePx else (existing?.fontSizePx ?: 0f),
            textAlign = if (refWidth > 0) textAlign else (existing?.textAlign ?: 0),
            bgColorArgb = if (bgColorArgb != 0L) bgColorArgb else (existing?.bgColorArgb ?: 0L),
            textColorArgb = if (textColorArgb != 0L) textColorArgb else (existing?.textColorArgb ?: 0L),
            isEnabled = true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        return dao.upsert(entity)
    }

    suspend fun toggleRuleEnabled(id: Long, enabled: Boolean) {
        dao.setEnabled(id, enabled)
    }

    suspend fun deleteRule(rule: ScreenRuleEntity) {
        if (rule.customImagePath.isNotBlank()) {
            imageHelper.deleteImageFile(rule.customImagePath)
        }
        if (rule.bgPatchPath.isNotBlank()) {
            imageHelper.deleteImageFile(rule.bgPatchPath)
        }
        dao.deleteById(rule.id)
    }

    suspend fun deleteRuleById(id: Long) {
        val existing = dao.getById(id)
        if (existing != null) {
            deleteRule(existing)
        }
    }

    suspend fun clearAllRules() {
        dao.deleteAll()
    }
}
