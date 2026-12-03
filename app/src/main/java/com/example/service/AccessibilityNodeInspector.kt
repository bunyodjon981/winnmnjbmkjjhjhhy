package com.example.service

import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.RuleElementType
import com.example.data.ScreenRuleEntity
import kotlin.math.abs

data class DetectedNodeTarget(
    val elementType: String,
    val originalText: String,
    val selectorOrId: String,
    val occurrenceIndex: Int,
    val bounds: Rect,
    val packageName: String,
    val appDisplayName: String,
    val refCenterX: Float,
    val refCenterY: Float,
    val fontSizePx: Float,
    val textAlign: Int,
    val bgColorArgb: Long = 0L,
    val textColorArgb: Long = 0L,
    val bgPatchPath: String = ""
)

data class MatchedPatch(
    val rule: ScreenRuleEntity,
    val bounds: Rect,
    val fontSizePx: Float,
    val textAlign: Int
)

object AccessibilityNodeInspector {

    private data class CandidateNode(
        val elementType: String,
        val originalText: String,
        val selectorOrId: String,
        val bounds: Rect,
        val area: Long,
        val fontSizePx: Float,
        val textAlign: Int
    )

    private data class TightTextResult(
        val bounds: Rect,
        val fontSizePx: Float,
        val textAlign: Int
    )

    fun findTargetAt(
        root: AccessibilityNodeInfo?,
        x: Int,
        y: Int,
        screenWidth: Int,
        screenHeight: Int,
        packageName: String,
        appDisplayName: String
    ): DetectedNodeTarget? {
        if (root == null) return null
        val candidates = mutableListOf<CandidateNode>()
        val screenArea = screenWidth.toLong() * screenHeight.toLong()
        collectCandidatesForTap(root, x, y, screenArea, candidates)

        val best = candidates.minByOrNull { it.area } ?: return null
        val occurrence = countPrecedingOccurrences(
            root = root,
            elementType = best.elementType,
            selectorOrId = best.selectorOrId,
            originalText = best.originalText,
            targetBounds = best.bounds
        )

        val normX = if (screenWidth > 0) best.bounds.centerX().toFloat() / screenWidth else 0.5f
        val normY = if (screenHeight > 0) best.bounds.centerY().toFloat() / screenHeight else 0.5f

        return DetectedNodeTarget(
            elementType = best.elementType,
            originalText = best.originalText,
            selectorOrId = best.selectorOrId,
            occurrenceIndex = occurrence,
            bounds = best.bounds,
            packageName = packageName,
            appDisplayName = appDisplayName,
            refCenterX = normX,
            refCenterY = normY,
            fontSizePx = best.fontSizePx,
            textAlign = best.textAlign
        )
    }

    fun buildTargetFromClickedNode(
        root: AccessibilityNodeInfo?,
        source: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int,
        packageName: String,
        appDisplayName: String
    ): DetectedNodeTarget? {
        if (source == null) return null
        val bounds = Rect()
        source.getBoundsInScreen(bounds)
        if (bounds.width() < 8 || bounds.height() < 8) return null
        val screenArea = screenWidth.toLong() * screenHeight.toLong()
        val area = bounds.width().toLong() * bounds.height().toLong()
        if (screenArea > 0 && area > (screenArea * 0.78)) return null

        val candidate = classifyNode(source, bounds, preferTextBounds = true) ?: return null
        val occurrence = if (root != null) {
            countPrecedingOccurrences(
                root = root,
                elementType = candidate.elementType,
                selectorOrId = candidate.selectorOrId,
                originalText = candidate.originalText,
                targetBounds = candidate.bounds
            )
        } else 0

        val normX = if (screenWidth > 0) candidate.bounds.centerX().toFloat() / screenWidth else 0.5f
        val normY = if (screenHeight > 0) candidate.bounds.centerY().toFloat() / screenHeight else 0.5f

        return DetectedNodeTarget(
            elementType = candidate.elementType,
            originalText = candidate.originalText,
            selectorOrId = candidate.selectorOrId,
            occurrenceIndex = occurrence,
            bounds = candidate.bounds,
            packageName = packageName,
            appDisplayName = appDisplayName,
            refCenterX = normX,
            refCenterY = normY,
            fontSizePx = candidate.fontSizePx,
            textAlign = candidate.textAlign
        )
    }

    private fun collectCandidatesForTap(
        node: AccessibilityNodeInfo,
        x: Int,
        y: Int,
        screenArea: Long,
        out: MutableList<CandidateNode>
    ) {
        if (!node.isVisibleToUser) return
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(x, y)) return

        val width = bounds.width()
        val height = bounds.height()
        if (width >= 8 && height >= 8) {
            val area = width.toLong() * height.toLong()
            val isTooHugeContainer = screenArea > 0 && area > (screenArea * 0.75) && node.childCount > 0
            if (!isTooHugeContainer) {
                classifyNodeAtTap(node, bounds, x, y)?.let { out.add(it) }
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                collectCandidatesForTap(child, x, y, screenArea, out)
            } finally {
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
    }

    private fun classifyNodeAtTap(
        node: AccessibilityNodeInfo,
        nodeBounds: Rect,
        tapX: Int,
        tapY: Int
    ): CandidateNode? {
        val text = node.text?.toString()?.trim().orEmpty()
        val cls = node.className?.toString().orEmpty()
        val viewId = node.viewIdResourceName?.trim().orEmpty()
        val selector = viewId.ifEmpty { cls.substringAfterLast('.') }

        if (text.isNotEmpty()) {
            val tight = extractTightTextBounds(node, nodeBounds, text)
            val hitRect = Rect(tight.bounds).apply { inset(-12, -12) }
            if (hitRect.contains(tapX, tapY)) {
                return CandidateNode(
                    elementType = RuleElementType.TEXT,
                    originalText = text,
                    selectorOrId = selector,
                    bounds = tight.bounds,
                    area = tight.bounds.width().toLong() * tight.bounds.height().toLong(),
                    fontSizePx = tight.fontSizePx,
                    textAlign = tight.textAlign
                )
            }

            // Handle compound icon + text views (e.g. Android Launcher BubbleTextView)
            val spaceAboveText = tight.bounds.top - nodeBounds.top
            if (spaceAboveText >= 48 && tapY < tight.bounds.top) {
                val iconSize = minOf((nodeBounds.width() * 0.74f).toInt(), spaceAboveText - 6)
                if (iconSize >= 36) {
                    val left = nodeBounds.centerX() - iconSize / 2
                    val top = nodeBounds.top + ((spaceAboveText - iconSize) / 2).coerceAtLeast(2)
                    val iconRect = Rect(left, top, left + iconSize, top + iconSize)
                    if (iconRect.contains(tapX, tapY)) {
                        return CandidateNode(
                            elementType = RuleElementType.IMAGE,
                            originalText = text,
                            selectorOrId = "${selector}#icon",
                            bounds = iconRect,
                            area = iconRect.width().toLong() * iconRect.height().toLong(),
                            fontSizePx = 0f,
                            textAlign = 1
                        )
                    }
                }
            }
            return null
        }

        return classifyNode(node, nodeBounds, preferTextBounds = true)?.takeIf {
            val slop = Rect(it.bounds).apply { inset(-6, -6) }
            slop.contains(tapX, tapY)
        }
    }

    private fun classifyNode(
        node: AccessibilityNodeInfo,
        nodeBounds: Rect,
        preferTextBounds: Boolean
    ): CandidateNode? {
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val cls = node.className?.toString().orEmpty()
        val viewId = node.viewIdResourceName?.trim().orEmpty()
        val selector = viewId.ifEmpty { cls.substringAfterLast('.') }

        val isImageClass = cls.contains("Image", ignoreCase = true) ||
            cls.contains("Photo", ignoreCase = true) ||
            cls.contains("Avatar", ignoreCase = true)

        if (isImageClass) {
            val sig = desc.ifEmpty {
                viewId.substringAfterLast('/').ifEmpty { "Rasm (${nodeBounds.width()}x${nodeBounds.height()})" }
            }
            return CandidateNode(
                elementType = RuleElementType.IMAGE,
                originalText = sig,
                selectorOrId = selector,
                bounds = Rect(nodeBounds),
                area = nodeBounds.width().toLong() * nodeBounds.height().toLong(),
                fontSizePx = 0f,
                textAlign = 1
            )
        }

        if (text.isNotEmpty()) {
            val tight = if (preferTextBounds) {
                extractTightTextBounds(node, nodeBounds, text)
            } else {
                TightTextResult(Rect(nodeBounds), 0f, 0)
            }
            return CandidateNode(
                elementType = RuleElementType.TEXT,
                originalText = text,
                selectorOrId = selector,
                bounds = tight.bounds,
                area = tight.bounds.width().toLong() * tight.bounds.height().toLong(),
                fontSizePx = tight.fontSizePx,
                textAlign = tight.textAlign
            )
        }

        if (desc.isNotEmpty() && node.childCount == 0) {
            val looksLikeImageDesc = cls.contains("View", ignoreCase = true) && !cls.contains("Text", ignoreCase = true)
            return CandidateNode(
                elementType = if (looksLikeImageDesc) RuleElementType.IMAGE else RuleElementType.TEXT,
                originalText = desc,
                selectorOrId = selector,
                bounds = Rect(nodeBounds),
                area = nodeBounds.width().toLong() * nodeBounds.height().toLong(),
                fontSizePx = (nodeBounds.height() * 0.6f).coerceIn(24f, 64f),
                textAlign = 0
            )
        }

        return null
    }

    private fun extractTightTextBounds(
        node: AccessibilityNodeInfo,
        nodeBounds: Rect,
        text: String
    ): TightTextResult {
        var extraTextSizePx = 0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            extraTextSizePx = node.extraRenderingInfo?.textSizeInPx ?: 0f
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && text.isNotEmpty()) {
            val len = text.length.coerceAtMost(200)
            val args = Bundle().apply {
                putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0)
                putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, len)
            }
            val ok = runCatching {
                node.refreshWithExtraData(
                    AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,
                    args
                )
            }.getOrDefault(false)

            if (ok) {
                val charRects: Array<RectF>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    node.extras.getParcelableArray(
                        AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,
                        RectF::class.java
                    )
                } else {
                    @Suppress("DEPRECATION")
                    node.extras.getParcelableArray(
                        AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
                    )?.mapNotNull { it as? RectF }?.toTypedArray()
                }

                if (!charRects.isNullOrEmpty()) {
                    var minL = Float.MAX_VALUE
                    var minT = Float.MAX_VALUE
                    var maxR = -Float.MAX_VALUE
                    var maxB = -Float.MAX_VALUE
                    var firstLineHeight = 0f

                    for (rf in charRects) {
                        if (rf.isEmpty) continue
                        if (firstLineHeight == 0f) firstLineHeight = rf.height()
                        if (rf.left < minL) minL = rf.left
                        if (rf.top < minT) minT = rf.top
                        if (rf.right > maxR) maxR = rf.right
                        if (rf.bottom > maxB) maxB = rf.bottom
                    }

                    if (minL < maxR && minT < maxB) {
                        val tightRect = Rect(
                            (minL.toInt() - 4).coerceAtLeast(nodeBounds.left),
                            (minT.toInt() - 2).coerceAtLeast(nodeBounds.top),
                            (maxR.toInt() + 4).coerceAtMost(nodeBounds.right),
                            (maxB.toInt() + 2).coerceAtMost(nodeBounds.bottom)
                        )
                        val fontSize = if (extraTextSizePx > 0f) extraTextSizePx else (firstLineHeight * 0.78f)
                        val align = detectTextAlign(tightRect, nodeBounds)
                        return TightTextResult(tightRect, fontSize, align)
                    }
                }
            }
        }

        // Fallback for compound icon + label views (like Launcher BubbleTextView)
        val isTallIconLabel = nodeBounds.height() >= (nodeBounds.width() * 0.72f) &&
            text.length <= 32 &&
            !text.contains('\n')
        if (isTallIconLabel && nodeBounds.height() > 100) {
            val stripH = (nodeBounds.height() * 0.27f).toInt().coerceIn(32, 84)
            val fallbackRect = Rect(
                nodeBounds.left + 4,
                (nodeBounds.bottom - stripH).coerceAtLeast(nodeBounds.top),
                nodeBounds.right - 4,
                nodeBounds.bottom
            )
            val fontSize = if (extraTextSizePx > 0f) extraTextSizePx else (stripH * 0.56f)
            return TightTextResult(fallbackRect, fontSize, 1)
        }

        val fallbackFont = if (extraTextSizePx > 0f) {
            extraTextSizePx
        } else {
            (nodeBounds.height() * 0.58f).coerceIn(24f, 64f)
        }
        return TightTextResult(Rect(nodeBounds), fallbackFont, 0)
    }

    private fun detectTextAlign(textRect: Rect, containerBounds: Rect): Int {
        if (containerBounds.width() <= 0) return 0
        val centerDiff = abs(textRect.centerX() - containerBounds.centerX())
        if (centerDiff <= containerBounds.width() * 0.14f && textRect.width() < containerBounds.width() * 0.85f) {
            return 1 // CENTER
        }
        val leftGap = textRect.left - containerBounds.left
        val rightGap = containerBounds.right - textRect.right
        if (leftGap > rightGap && leftGap > containerBounds.width() * 0.18f) {
            return 2 // END
        }
        return 0 // START
    }

    private fun countPrecedingOccurrences(
        root: AccessibilityNodeInfo,
        elementType: String,
        selectorOrId: String,
        originalText: String,
        targetBounds: Rect
    ): Int {
        var count = 0
        var found = false

        fun walk(node: AccessibilityNodeInfo) {
            if (found || !node.isVisibleToUser) return
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val candidate = classifyNode(node, bounds, preferTextBounds = false)
            if (candidate != null &&
                candidate.elementType == elementType &&
                (candidate.originalText == originalText || candidate.selectorOrId == selectorOrId)
            ) {
                if (bounds.contains(targetBounds.centerX(), targetBounds.centerY())) {
                    found = true
                    return
                }
                if (candidate.originalText == originalText) {
                    count++
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                try {
                    walk(child)
                } finally {
                    @Suppress("DEPRECATION")
                    child.recycle()
                }
                if (found) break
            }
        }

        walk(root)
        return count
    }

    private data class ScreenCandidate(
        val elementType: String,
        val originalText: String,
        val selectorOrId: String,
        val bounds: Rect,
        val occurrenceIndex: Int,
        val fontSizePx: Float,
        val textAlign: Int
    )

    fun matchRulesToScreen(
        root: AccessibilityNodeInfo?,
        rules: List<ScreenRuleEntity>,
        screenWidth: Int,
        screenHeight: Int
    ): List<MatchedPatch> {
        if (root == null || rules.isEmpty()) return emptyList()

        val candidates = mutableListOf<ScreenCandidate>()
        val seenCounts = mutableMapOf<String, Int>()

        fun walk(node: AccessibilityNodeInfo) {
            if (!node.isVisibleToUser) return
            val nodeBounds = Rect()
            node.getBoundsInScreen(nodeBounds)
            if (nodeBounds.width() >= 6 && nodeBounds.height() >= 6) {
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val cls = node.className?.toString().orEmpty()
                val viewId = node.viewIdResourceName?.trim().orEmpty()
                val selector = viewId.ifEmpty { cls.substringAfterLast('.') }

                // Check for compound icon+text rule targeting the icon part
                if (text.isNotEmpty() && rules.any { it.elementType == RuleElementType.IMAGE && it.selectorOrId == "${selector}#icon" }) {
                    val tight = extractTightTextBounds(node, nodeBounds, text)
                    val spaceAboveText = tight.bounds.top - nodeBounds.top
                    if (spaceAboveText >= 48) {
                        val iconSize = minOf((nodeBounds.width() * 0.74f).toInt(), spaceAboveText - 6)
                        if (iconSize >= 36) {
                            val left = nodeBounds.centerX() - iconSize / 2
                            val top = nodeBounds.top + ((spaceAboveText - iconSize) / 2).coerceAtLeast(2)
                            val iconRect = Rect(left, top, left + iconSize, top + iconSize)
                            val key = "IMG|${selector}#icon|$text"
                            val occ = seenCounts.getOrDefault(key, 0)
                            seenCounts[key] = occ + 1
                            candidates.add(
                                ScreenCandidate(
                                    elementType = RuleElementType.IMAGE,
                                    originalText = text,
                                    selectorOrId = "${selector}#icon",
                                    bounds = iconRect,
                                    occurrenceIndex = occ,
                                    fontSizePx = 0f,
                                    textAlign = 1
                                )
                            )
                        }
                    }
                }

                val isImageClass = cls.contains("Image", ignoreCase = true) ||
                    cls.contains("Photo", ignoreCase = true) ||
                    cls.contains("Avatar", ignoreCase = true)

                if (isImageClass) {
                    val sig = desc.ifEmpty {
                        viewId.substringAfterLast('/').ifEmpty { "Rasm (${nodeBounds.width()}x${nodeBounds.height()})" }
                    }
                    val key = "IMG|$selector|$sig"
                    val occ = seenCounts.getOrDefault(key, 0)
                    seenCounts[key] = occ + 1
                    candidates.add(
                        ScreenCandidate(
                            elementType = RuleElementType.IMAGE,
                            originalText = sig,
                            selectorOrId = selector,
                            bounds = Rect(nodeBounds),
                            occurrenceIndex = occ,
                            fontSizePx = 0f,
                            textAlign = 1
                        )
                    )
                } else if (text.isNotEmpty() && rules.any { it.elementType == RuleElementType.TEXT && it.originalText == text }) {
                    val tight = extractTightTextBounds(node, nodeBounds, text)
                    val key = "TXT|$text"
                    val occ = seenCounts.getOrDefault(key, 0)
                    seenCounts[key] = occ + 1
                    candidates.add(
                        ScreenCandidate(
                            elementType = RuleElementType.TEXT,
                            originalText = text,
                            selectorOrId = selector,
                            bounds = tight.bounds,
                            occurrenceIndex = occ,
                            fontSizePx = tight.fontSizePx,
                            textAlign = tight.textAlign
                        )
                    )
                } else if (desc.isNotEmpty() && node.childCount == 0 && rules.any { it.originalText == desc }) {
                    val looksImg = cls.contains("View", ignoreCase = true) && !cls.contains("Text", ignoreCase = true)
                    val type = if (looksImg) RuleElementType.IMAGE else RuleElementType.TEXT
                    val key = "$type|$desc"
                    val occ = seenCounts.getOrDefault(key, 0)
                    seenCounts[key] = occ + 1
                    candidates.add(
                        ScreenCandidate(
                            elementType = type,
                            originalText = desc,
                            selectorOrId = selector,
                            bounds = Rect(nodeBounds),
                            occurrenceIndex = occ,
                            fontSizePx = (nodeBounds.height() * 0.6f).coerceIn(24f, 64f),
                            textAlign = 0
                        )
                    )
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                try {
                    walk(child)
                } finally {
                    @Suppress("DEPRECATION")
                    child.recycle()
                }
            }
        }

        walk(root)
        if (candidates.isEmpty()) return emptyList()

        val usedCandidateIndices = mutableSetOf<Int>()
        val results = mutableListOf<MatchedPatch>()

        for (rule in rules) {
            var bestIndex = -1
            var bestScore = Float.MAX_VALUE

            candidates.forEachIndexed { idx, cand ->
                if (idx in usedCandidateIndices) return@forEachIndexed
                if (cand.elementType != rule.elementType) return@forEachIndexed

                val matchesSignature = if (rule.elementType == RuleElementType.TEXT) {
                    cand.originalText == rule.originalText
                } else {
                    cand.selectorOrId == rule.selectorOrId &&
                        (cand.originalText == rule.originalText ||
                            rule.originalText.isBlank() ||
                            cand.occurrenceIndex == rule.occurrenceIndex)
                }
                if (!matchesSignature) return@forEachIndexed

                // Score by position, size, and occurrence match so only the exact target element matches!
                val normX = if (screenWidth > 0) cand.bounds.centerX().toFloat() / screenWidth else 0.5f
                val normY = if (screenHeight > 0) cand.bounds.centerY().toFloat() / screenHeight else 0.5f
                val posDist = abs(normX - rule.refCenterX) + abs(normY - rule.refCenterY)

                val sizePenalty = if (rule.refWidth > 0 && rule.refHeight > 0) {
                    val wDiff = abs(cand.bounds.width() - rule.refWidth).toFloat() / rule.refWidth.coerceAtLeast(1)
                    val hDiff = abs(cand.bounds.height() - rule.refHeight).toFloat() / rule.refHeight.coerceAtLeast(1)
                    // Reject wildly different sizes when rule has strong size signature
                    if (wDiff > 1.8f && hDiff > 1.8f) return@forEachIndexed
                    (wDiff + hDiff) * 0.4f
                } else 0f

                val selectorBonus = if (cand.selectorOrId == rule.selectorOrId) -0.25f else 0.25f
                val occPenalty = if (cand.occurrenceIndex == rule.occurrenceIndex) -0.15f else 0.15f

                val score = posDist + sizePenalty + selectorBonus + occPenalty
                if (score < bestScore) {
                    bestScore = score
                    bestIndex = idx
                }
            }

            if (bestIndex >= 0) {
                usedCandidateIndices.add(bestIndex)
                val chosen = candidates[bestIndex]
                val finalFont = if (rule.fontSizePx > 0f) rule.fontSizePx else chosen.fontSizePx
                val finalAlign = if (rule.refWidth > 0) rule.textAlign else chosen.textAlign
                results.add(MatchedPatch(rule, chosen.bounds, finalFont, finalAlign))
            }
        }

        return results
    }
}
