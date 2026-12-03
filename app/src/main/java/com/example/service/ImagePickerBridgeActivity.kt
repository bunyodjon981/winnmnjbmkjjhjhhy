package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.EkranTahlilApp
import com.example.data.RuleActionMode
import kotlinx.coroutines.launch

class ImagePickerBridgeActivity : ComponentActivity() {

    private var existingRuleId: Long = 0L
    private var targetType: String = ""
    private var scopeKey: String = ""
    private var scopeDisplayName: String = ""
    private var elementType: String = ""
    private var originalText: String = ""
    private var selectorOrId: String = ""
    private var occurrenceIndex: Int = 0
    private var refWidth: Int = 0
    private var refHeight: Int = 0
    private var refCenterX: Float = 0.5f
    private var refCenterY: Float = 0.5f

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) {
            finish()
            return@registerForActivityResult
        }
        val app = application as EkranTahlilApp
        lifecycleScope.launch {
            app.ruleRepository.saveRule(
                existingId = existingRuleId.takeIf { it > 0L },
                targetType = targetType,
                scopeKey = scopeKey,
                scopeDisplayName = scopeDisplayName,
                elementType = elementType,
                originalText = originalText,
                selectorOrId = selectorOrId,
                occurrenceIndex = occurrenceIndex,
                actionMode = RuleActionMode.REPLACE_IMAGE,
                pickedImageUri = uri,
                refWidth = refWidth,
                refHeight = refHeight,
                refCenterX = refCenterX,
                refCenterY = refCenterY
            )
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        existingRuleId = intent.getLongExtra(EXTRA_EXISTING_RULE_ID, 0L)
        targetType = intent.getStringExtra(EXTRA_TARGET_TYPE).orEmpty()
        scopeKey = intent.getStringExtra(EXTRA_SCOPE_KEY).orEmpty()
        scopeDisplayName = intent.getStringExtra(EXTRA_SCOPE_NAME).orEmpty()
        elementType = intent.getStringExtra(EXTRA_ELEMENT_TYPE).orEmpty()
        originalText = intent.getStringExtra(EXTRA_ORIGINAL_TEXT).orEmpty()
        selectorOrId = intent.getStringExtra(EXTRA_SELECTOR_OR_ID).orEmpty()
        occurrenceIndex = intent.getIntExtra(EXTRA_OCCURRENCE, 0)
        refWidth = intent.getIntExtra(EXTRA_REF_WIDTH, 0)
        refHeight = intent.getIntExtra(EXTRA_REF_HEIGHT, 0)
        refCenterX = intent.getFloatExtra(EXTRA_REF_CENTER_X, 0.5f)
        refCenterY = intent.getFloatExtra(EXTRA_REF_CENTER_Y, 0.5f)

        if (savedInstanceState == null) {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    companion object {
        private const val EXTRA_EXISTING_RULE_ID = "existing_rule_id"
        private const val EXTRA_TARGET_TYPE = "target_type"
        private const val EXTRA_SCOPE_KEY = "scope_key"
        private const val EXTRA_SCOPE_NAME = "scope_name"
        private const val EXTRA_ELEMENT_TYPE = "element_type"
        private const val EXTRA_ORIGINAL_TEXT = "original_text"
        private const val EXTRA_SELECTOR_OR_ID = "selector_or_id"
        private const val EXTRA_OCCURRENCE = "occurrence"
        private const val EXTRA_REF_WIDTH = "ref_width"
        private const val EXTRA_REF_HEIGHT = "ref_height"
        private const val EXTRA_REF_CENTER_X = "ref_center_x"
        private const val EXTRA_REF_CENTER_Y = "ref_center_y"

        fun launch(
            context: Context,
            existingRuleId: Long?,
            targetType: String,
            scopeKey: String,
            scopeDisplayName: String,
            elementType: String,
            originalText: String,
            selectorOrId: String,
            occurrenceIndex: Int,
            refWidth: Int,
            refHeight: Int,
            refCenterX: Float,
            refCenterY: Float
        ) {
            val intent = Intent(context, ImagePickerBridgeActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_EXISTING_RULE_ID, existingRuleId ?: 0L)
                putExtra(EXTRA_TARGET_TYPE, targetType)
                putExtra(EXTRA_SCOPE_KEY, scopeKey)
                putExtra(EXTRA_SCOPE_NAME, scopeDisplayName)
                putExtra(EXTRA_ELEMENT_TYPE, elementType)
                putExtra(EXTRA_ORIGINAL_TEXT, originalText)
                putExtra(EXTRA_SELECTOR_OR_ID, selectorOrId)
                putExtra(EXTRA_OCCURRENCE, occurrenceIndex)
                putExtra(EXTRA_REF_WIDTH, refWidth)
                putExtra(EXTRA_REF_HEIGHT, refHeight)
                putExtra(EXTRA_REF_CENTER_X, refCenterX)
                putExtra(EXTRA_REF_CENTER_Y, refCenterY)
            }
            context.startActivity(intent)
        }
    }
}
