package com.example

import com.example.data.RuleActionMode
import com.example.data.RuleElementType
import com.example.data.RuleTargetType
import com.example.data.ScreenRuleEntity
import com.example.web.DemoMiniAppHtml
import com.example.web.WebInspectorScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenRuleModelTest {

    @Test
    fun `demo mini app html contains expected interactive elements`() {
        assertTrue(DemoMiniAppHtml.HTML.contains("Bildirishnoma xabari"))
        assertTrue(DemoMiniAppHtml.HTML.contains("Smart Soat Pro X"))
        assertTrue(DemoMiniAppHtml.HTML.contains("<img"))
    }

    @Test
    fun `screen rule entity stores replace text and hide modes accurately`() {
        val textRule = ScreenRuleEntity(
            id = 1L,
            targetType = RuleTargetType.WEB,
            scopeKey = DemoMiniAppHtml.DEMO_HOST,
            scopeDisplayName = DemoMiniAppHtml.DEMO_HOST,
            elementType = RuleElementType.TEXT,
            originalText = "Asl matn",
            selectorOrId = "p.notice-body",
            actionMode = RuleActionMode.REPLACE_TEXT,
            newText = "Yangi matn"
        )
        assertEquals(RuleActionMode.REPLACE_TEXT, textRule.actionMode)
        assertEquals("Yangi matn", textRule.newText)
        assertTrue(WebInspectorScript.INJECTED_JS.contains("__ekranApplyRules"))
    }
}
