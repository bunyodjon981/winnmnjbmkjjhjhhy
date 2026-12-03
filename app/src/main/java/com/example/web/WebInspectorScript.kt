package com.example.web

import com.example.data.ImageStorageHelper
import com.example.data.RuleActionMode
import com.example.data.ScreenRuleEntity
import org.json.JSONArray
import org.json.JSONObject

data class WebTappedTarget(
    val host: String,
    val elementType: String,
    val originalText: String,
    val selectorOrId: String,
    val occurrenceIndex: Int
)

object WebInspectorScript {

    fun buildRulesJson(rules: List<ScreenRuleEntity>, imageHelper: ImageStorageHelper): String {
        val arr = JSONArray()
        for (rule in rules) {
            val obj = JSONObject().apply {
                put("id", rule.id)
                put("elementType", rule.elementType)
                put("originalText", rule.originalText)
                put("selectorOrId", rule.selectorOrId)
                put("occurrenceIndex", rule.occurrenceIndex)
                put("actionMode", rule.actionMode)
                put("newText", rule.newText)
                if (rule.actionMode == RuleActionMode.REPLACE_IMAGE && rule.customImagePath.isNotBlank()) {
                    put("imageDataUrl", imageHelper.fileToDataUrl(rule.customImagePath).orEmpty())
                } else {
                    put("imageDataUrl", "")
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    val INJECTED_JS: String = """
        (function() {
            if (window.__ekranInspectorReady) return;
            window.__ekranInspectorReady = true;

            window.__ekranActiveRules = [];
            var isApplying = false;

            function getCssPath(el) {
                if (!(el instanceof Element)) return '';
                if (el.id) {
                    var byId = document.querySelectorAll('#' + CSS.escape(el.id));
                    if (byId.length === 1) return '#' + CSS.escape(el.id);
                }
                var path = [];
                var curr = el;
                while (curr && curr.nodeType === Node.ELEMENT_NODE && curr.tagName.toLowerCase() !== 'html') {
                    var tag = curr.tagName.toLowerCase();
                    var sib = curr;
                    var nth = 1;
                    while ((sib = sib.previousElementSibling) != null) {
                        if (sib.tagName.toLowerCase() === tag) nth++;
                    }
                    path.unshift(tag + ':nth-of-type(' + nth + ')');
                    curr = curr.parentElement;
                }
                return path.join(' > ');
            }

            function hasDirectText(el) {
                for (var i = 0; i < el.childNodes.length; i++) {
                    var n = el.childNodes[i];
                    if (n.nodeType === Node.TEXT_NODE && n.nodeValue && n.nodeValue.trim().length > 0) {
                        return true;
                    }
                }
                return false;
            }

            function isImageElement(el) {
                if (!el || !(el instanceof Element)) return false;
                if (el.tagName === 'IMG') return true;
                var style = window.getComputedStyle(el);
                if (style && style.backgroundImage && style.backgroundImage !== 'none' && style.backgroundImage.indexOf('url(') !== -1) {
                    return el.children.length === 0;
                }
                return false;
            }

            function resolveContentElement(startEl) {
                var el = startEl;
                var steps = 0;
                while (el && el !== document.body && el !== document.documentElement && steps < 4) {
                    if (isImageElement(el)) {
                        return { el: el, type: 'IMAGE' };
                    }
                    var tag = el.tagName;
                    var textVal = (el.innerText || '').trim();
                    if (hasDirectText(el) && textVal.length > 0 && textVal.length < 1000) {
                        return { el: el, type: 'TEXT' };
                    }
                    if ((tag === 'A' || tag === 'BUTTON' || tag === 'SPAN' || tag === 'STRONG' || tag === 'B' || tag === 'P' || /^H[1-6]$/.test(tag)) &&
                        el.children.length <= 2 && textVal.length > 0 && textVal.length < 1000) {
                        return { el: el, type: 'TEXT' };
                    }
                    el = el.parentElement;
                    steps++;
                }
                return null;
            }

            function getOriginalText(el, type) {
                if (el.dataset.ekranOrigText) return el.dataset.ekranOrigText;
                if (type === 'IMAGE') {
                    if (el.tagName === 'IMG') {
                        return (el.getAttribute('alt') || el.getAttribute('src') || 'Rasm').slice(0, 180);
                    }
                    return (el.getAttribute('aria-label') || 'Fon rasmi').slice(0, 180);
                }
                return (el.innerText || el.textContent || '').trim();
            }

            function countOccurrence(targetEl, type, origText) {
                var idx = 0;
                if (type === 'IMAGE') {
                    var imgs = document.querySelectorAll('img');
                    for (var i = 0; i < imgs.length; i++) {
                        if (imgs[i] === targetEl) return idx;
                        var sig = imgs[i].dataset.ekranOrigText || imgs[i].getAttribute('alt') || imgs[i].getAttribute('src') || '';
                        if (sig.slice(0, 180) === origText) idx++;
                    }
                    return idx;
                }
                var all = document.querySelectorAll('p,h1,h2,h3,h4,h5,h6,span,a,button,strong,b,em,label,li,td,th,div');
                for (var j = 0; j < all.length; j++) {
                    var node = all[j];
                    if (node === targetEl) return idx;
                    var txt = node.dataset.ekranOrigText || (hasDirectText(node) ? (node.innerText || '').trim() : '');
                    if (txt === origText) idx++;
                }
                return idx;
            }

            function findElementForRule(rule) {
                if (rule.selectorOrId) {
                    try {
                        var direct = document.querySelector(rule.selectorOrId);
                        if (direct) {
                            var directOrig = getOriginalText(direct, rule.elementType);
                            if (directOrig === rule.originalText || direct.dataset.ekranRuleId == String(rule.id)) {
                                return direct;
                            }
                        }
                    } catch (e) {}
                }
                if (rule.elementType === 'IMAGE') {
                    var imgs = document.querySelectorAll('img');
                    var imgCount = 0;
                    for (var i = 0; i < imgs.length; i++) {
                        var img = imgs[i];
                        var sig = img.dataset.ekranOrigText || (img.getAttribute('alt') || img.getAttribute('src') || 'Rasm').slice(0, 180);
                        if (sig === rule.originalText) {
                            if (imgCount === rule.occurrenceIndex || rule.occurrenceIndex === 0) return img;
                            imgCount++;
                        }
                    }
                } else {
                    var nodes = document.querySelectorAll('p,h1,h2,h3,h4,h5,h6,span,a,button,strong,b,em,label,li,td,th,div');
                    var occ = 0;
                    for (var j = 0; j < nodes.length; j++) {
                        var n = nodes[j];
                        var t = n.dataset.ekranOrigText || (hasDirectText(n) ? (n.innerText || '').trim() : '');
                        if (t === rule.originalText) {
                            if (occ === rule.occurrenceIndex) return n;
                            occ++;
                        }
                    }
                    for (var k = 0; k < nodes.length; k++) {
                        var n2 = nodes[k];
                        var t2 = n2.dataset.ekranOrigText || (hasDirectText(n2) ? (n2.innerText || '').trim() : '');
                        if (t2 === rule.originalText) return n2;
                    }
                }
                return null;
            }

            function restoreRemovedRules(activeIds) {
                var collapsed = document.querySelectorAll('[data-ekran-collapsed-for]');
                for (var c = 0; c < collapsed.length; c++) {
                    var parentEl = collapsed[c];
                    var ownerId = parentEl.dataset.ekranCollapsedFor;
                    if (!activeIds[ownerId]) {
                        if (parentEl.dataset.ekranOrigParentDisplay !== undefined) {
                            parentEl.style.display = parentEl.dataset.ekranOrigParentDisplay;
                        } else {
                            parentEl.style.removeProperty('display');
                        }
                        delete parentEl.dataset.ekranCollapsedFor;
                    }
                }

                var patched = document.querySelectorAll('[data-ekran-rule-id]');
                for (var i = 0; i < patched.length; i++) {
                    var el = patched[i];
                    var rid = el.dataset.ekranRuleId;
                    if (!activeIds[rid]) {
                        if (el.dataset.ekranOrigDisplay !== undefined) {
                            el.style.display = el.dataset.ekranOrigDisplay;
                        } else {
                            el.style.removeProperty('display');
                        }
                        if (el.dataset.ekranOrigSrc !== undefined && el.tagName === 'IMG') {
                            el.src = el.dataset.ekranOrigSrc;
                            if (el.dataset.ekranOrigSrcset) el.setAttribute('srcset', el.dataset.ekranOrigSrcset);
                        } else if (el.dataset.ekranOrigBg !== undefined) {
                            el.style.backgroundImage = el.dataset.ekranOrigBg;
                        } else if (el.dataset.ekranOrigText !== undefined) {
                            el.textContent = el.dataset.ekranOrigText;
                        }
                        delete el.dataset.ekranRuleId;
                    }
                }
            }

            window.__ekranApplyRules = function(rules) {
                if (!Array.isArray(rules)) return;
                window.__ekranActiveRules = rules;
                isApplying = true;
                try {
                    var activeIds = {};
                    for (var r = 0; r < rules.length; r++) {
                        activeIds[String(rules[r].id)] = true;
                    }
                    restoreRemovedRules(activeIds);

                    for (var i = 0; i < rules.length; i++) {
                        var rule = rules[i];
                        var el = findElementForRule(rule);
                        if (!el) continue;

                        if (el.dataset.ekranOrigText === undefined) {
                            el.dataset.ekranOrigText = getOriginalText(el, rule.elementType);
                        }
                        if (el.dataset.ekranOrigDisplay === undefined) {
                            el.dataset.ekranOrigDisplay = el.style.display || '';
                        }
                        el.dataset.ekranRuleId = String(rule.id);

                        if (rule.actionMode === 'HIDE') {
                            el.style.setProperty('display', 'none', 'important');
                            var p = el.parentElement;
                            if (p && p !== document.body && p !== document.documentElement) {
                                var remainingText = (p.innerText || '').trim();
                                var hasVisibleMedia = false;
                                var media = p.querySelectorAll('img,svg,video,canvas,input,button');
                                for (var m = 0; m < media.length; m++) {
                                    if (window.getComputedStyle(media[m]).display !== 'none') {
                                        hasVisibleMedia = true;
                                        break;
                                    }
                                }
                                if (!remainingText && !hasVisibleMedia) {
                                    if (p.dataset.ekranOrigParentDisplay === undefined) {
                                        p.dataset.ekranOrigParentDisplay = p.style.display || '';
                                    }
                                    p.dataset.ekranCollapsedFor = String(rule.id);
                                    p.style.setProperty('display', 'none', 'important');
                                }
                            }
                        } else if (rule.actionMode === 'REPLACE_IMAGE' && rule.imageDataUrl) {
                            if (el.dataset.ekranOrigDisplay !== undefined) {
                                el.style.display = el.dataset.ekranOrigDisplay;
                            }
                            if (el.tagName === 'IMG') {
                                if (el.dataset.ekranOrigSrc === undefined) {
                                    el.dataset.ekranOrigSrc = el.getAttribute('src') || '';
                                    el.dataset.ekranOrigSrcset = el.getAttribute('srcset') || '';
                                }
                                el.removeAttribute('srcset');
                                el.src = rule.imageDataUrl;
                                el.style.objectFit = 'cover';
                            } else {
                                if (el.dataset.ekranOrigBg === undefined) {
                                    el.dataset.ekranOrigBg = el.style.backgroundImage || '';
                                }
                                el.style.setProperty('background-image', 'url(' + rule.imageDataUrl + ')', 'important');
                                el.style.backgroundSize = 'cover';
                                el.style.backgroundPosition = 'center';
                            }
                        } else if (rule.actionMode === 'REPLACE_TEXT') {
                            if (el.dataset.ekranOrigDisplay !== undefined) {
                                el.style.display = el.dataset.ekranOrigDisplay;
                            }
                            var replacedDirect = false;
                            for (var c = 0; c < el.childNodes.length; c++) {
                                var cn = el.childNodes[c];
                                if (cn.nodeType === Node.TEXT_NODE && cn.nodeValue && cn.nodeValue.trim().length > 0) {
                                    cn.nodeValue = rule.newText;
                                    replacedDirect = true;
                                    break;
                                }
                            }
                            if (!replacedDirect) {
                                el.textContent = rule.newText;
                            }
                        }
                    }
                } finally {
                    isApplying = false;
                }
            };

            window.__ekranInspectArmed = true;

            function triggerInspectionAt(clientX, clientY) {
                if (!window.__ekranInspectArmed) return false;
                var hit = document.elementFromPoint(clientX, clientY);
                if (!hit) return false;
                var resolved = resolveContentElement(hit);
                // Double-tapped empty space -> do nothing!
                if (!resolved) return false;

                var el = resolved.el;
                var type = resolved.type;
                var origText = getOriginalText(el, type);
                var selector = getCssPath(el);
                var occ = countOccurrence(el, type, origText);

                var prevOutline = el.style.outline;
                el.style.outline = '2px solid #00D2B8';
                setTimeout(function() { el.style.outline = prevOutline; }, 450);

                if (window.EkranBridge && window.EkranBridge.onElementDoubleTapped) {
                    window.EkranBridge.onElementDoubleTapped(JSON.stringify({
                        elementType: type,
                        originalText: origText,
                        selectorOrId: selector,
                        occurrenceIndex: occ
                    }));
                }
                return true;
            }

            var lastTapTime = 0;
            var lastTapX = 0;
            var lastTapY = 0;
            var handledViaTouch = false;

            document.addEventListener('touchend', function(e) {
                if (!e.changedTouches || e.changedTouches.length !== 1) return;
                var t = e.changedTouches[0];
                var now = Date.now();
                var dx = Math.abs(t.clientX - lastTapX);
                var dy = Math.abs(t.clientY - lastTapY);
                if (now - lastTapTime < 380 && dx < 32 && dy < 32) {
                    lastTapTime = 0;
                    handledViaTouch = true;
                    setTimeout(function() { handledViaTouch = false; }, 450);
                    if (triggerInspectionAt(t.clientX, t.clientY)) {
                        e.preventDefault();
                    }
                } else {
                    lastTapTime = now;
                    lastTapX = t.clientX;
                    lastTapY = t.clientY;
                }
            }, true);

            document.addEventListener('dblclick', function(e) {
                if (handledViaTouch) return;
                if (triggerInspectionAt(e.clientX, e.clientY)) {
                    e.preventDefault();
                }
            }, true);

            var observer = new MutationObserver(function() {
                if (isApplying || !window.__ekranActiveRules || window.__ekranActiveRules.length === 0) return;
                window.__ekranApplyRules(window.__ekranActiveRules);
            });
            observer.observe(document.documentElement, { childList: true, subtree: true });
        })();
    """.trimIndent()
}
