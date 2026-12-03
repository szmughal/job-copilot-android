package com.szmughal.jobcopilot

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Human-in-the-loop Accessibility helper for LinkedIn, Indeed, and browser apply pages.
 * Uses AccessibilityService.windows to read the underlying application window directly
 * without hiding the floating overlay. Never auto-clicks final Submit or bypasses CAPTCHAs.
 */
class JobFormAccessibilityService : AccessibilityService() {

    data class ScreenSnapshot(
        val sourceApp: String,
        val headline: String,
        val fullText: String,
        val editableCount: Int,
        val hasApplyButton: Boolean
    )

    data class FillReport(
        val snapshot: ScreenSnapshot,
        val filledFields: List<String>,
        val skippedFields: List<String>
    )

    override fun onCreate() {
        super.onCreate()
        instance = this
        Log.i(TAG, "JobFormAccessibilityService onCreate")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "JobFormAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (instance == null) instance = this
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != OWN_PKG && !pkg.startsWith("com.android.systemui")) {
            lastKnownPackage = pkg
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) instance = null
    }

    private fun findTargetAppRoot(): Pair<AccessibilityNodeInfo?, String> {
        // 1. Prefer an interactive TYPE_APPLICATION window that is NOT our own overlay
        val allWindows = try {
            windows ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        // Priority 1: LinkedIn or Indeed window
        for (win in allWindows) {
            val root = win.root ?: continue
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg == LINKEDIN_PKG || pkg == INDEED_PKG) {
                return root to pkg
            }
        }

        // Priority 2: Any other foreground application window (e.g. Chrome / Samsung Internet apply page)
        for (win in allWindows) {
            if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = win.root ?: continue
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && pkg != OWN_PKG && !pkg.startsWith("com.android.systemui")) {
                return root to pkg
            }
        }

        // Fallback: rootInActiveWindow if it isn't our own app
        val active = rootInActiveWindow
        val activePkg = active?.packageName?.toString().orEmpty()
        if (active != null && activePkg != OWN_PKG) {
            return active to activePkg
        }

        return null to lastKnownPackage
    }

    fun scanAndPreFillVisibleForm(): FillReport {
        val (root, pkg) = findTargetAppRoot()
        val sourceLabel = detectSourceLabel(pkg)

        if (root == null) {
            return FillReport(
                snapshot = ScreenSnapshot(
                    sourceApp = sourceLabel,
                    headline = "Open a LinkedIn or Indeed job first",
                    fullText = "",
                    editableCount = 0,
                    hasApplyButton = false
                ),
                filledFields = emptyList(),
                skippedFields = emptyList()
            )
        }

        val textChunks = mutableListOf<String>()
        val editNodes = mutableListOf<Pair<AccessibilityNodeInfo, String>>()
        val applyDetected = booleanArrayOf(false)
        collectNodes(root, textChunks, editNodes, "", applyDetected)

        val uniqueTexts = textChunks.distinct()
        val fullText = uniqueTexts.joinToString(" · ").take(3500)
        val headline = uniqueTexts.firstOrNull { chunk ->
            chunk.length in 6..85 &&
                !chunk.equals("Search", ignoreCase = true) &&
                !chunk.equals("LinkedIn", ignoreCase = true) &&
                !chunk.equals("Indeed", ignoreCase = true) &&
                !chunk.startsWith("Navigate up", ignoreCase = true)
        } ?: "$sourceLabel Job Screen"

        val filled = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        for ((node, label) in editNodes) {
            val currentText = node.text?.toString()?.trim().orEmpty()
            val hint = node.hintText?.toString()?.trim().orEmpty()
            val effectiveLabel = listOf(label, hint, node.contentDescription?.toString().orEmpty())
                .firstOrNull { it.isNotBlank() }
                .orEmpty()

            // Skip LinkedIn/Indeed search boxes
            if (effectiveLabel.contains("search", ignoreCase = true)) {
                continue
            }

            // Do not overwrite already-filled non-hint values
            val isAlreadyFilled = currentText.isNotBlank() && currentText != hint
            if (isAlreadyFilled) {
                continue
            }

            val answer = ProfileData.answerForField(effectiveLabel)
            if (answer != null) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, answer)
                }
                val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                if (ok) {
                    filled.add(effectiveLabel.take(36))
                } else {
                    skipped.add(effectiveLabel.take(36))
                }
            } else if (effectiveLabel.isNotBlank()) {
                skipped.add(effectiveLabel.take(36))
            }
        }

        Log.i(TAG, "Scanned $sourceLabel ($pkg): texts=${uniqueTexts.size}, edits=${editNodes.size}, filled=${filled.size}")

        return FillReport(
            snapshot = ScreenSnapshot(
                sourceApp = sourceLabel,
                headline = headline,
                fullText = fullText,
                editableCount = editNodes.size,
                hasApplyButton = applyDetected[0]
            ),
            filledFields = filled,
            skippedFields = skipped
        )
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        texts: MutableList<String>,
        edits: MutableList<Pair<AccessibilityNodeInfo, String>>,
        lastLabel: String,
        applyDetected: BooleanArray
    ): String {
        if (node == null) return lastLabel
        var runningLabel = lastLabel

        val nodeText = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = node.hintText?.toString()?.trim().orEmpty()
        val className = node.className?.toString().orEmpty()
        val isEditable = node.isEditable || className.contains("EditText", ignoreCase = true)

        val combined = "$nodeText $desc".lowercase()
        if (combined.contains("easy apply") || combined.contains("apply now")) {
            applyDetected[0] = true
        }

        if (isEditable) {
            val fieldLabel = when {
                hint.isNotBlank() -> hint
                desc.isNotBlank() -> desc
                runningLabel.isNotBlank() -> runningLabel
                else -> nodeText
            }
            edits.add(node to fieldLabel)
        } else {
            val clean = if (nodeText.isNotBlank()) nodeText else desc
            if (clean.length >= 2) {
                texts.add(clean)
                if (clean.length <= 120) {
                    runningLabel = clean
                }
            }
        }

        for (i in 0 until node.childCount) {
            runningLabel = collectNodes(node.getChild(i), texts, edits, runningLabel, applyDetected)
        }
        return runningLabel
    }

    private fun detectSourceLabel(pkg: String): String = when {
        pkg == LINKEDIN_PKG -> "LinkedIn"
        pkg == INDEED_PKG -> "Indeed"
        pkg.contains("chrome") || pkg.contains("browser") || pkg.contains("sbrowser") -> "Browser Apply"
        pkg.isBlank() -> "No Job App"
        else -> pkg.substringAfterLast('.')
    }

    companion object {
        private const val TAG = "SaadJobCopilot"
        const val OWN_PKG = "com.szmughal.jobcopilot"
        const val LINKEDIN_PKG = "com.linkedin.android"
        const val INDEED_PKG = "com.indeed.android.jobsearch"

        @Volatile
        var instance: JobFormAccessibilityService? = null

        @Volatile
        var lastKnownPackage: String = ""
    }
}
