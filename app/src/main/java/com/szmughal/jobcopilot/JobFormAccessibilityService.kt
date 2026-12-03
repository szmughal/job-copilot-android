package com.szmughal.jobcopilot

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Human-in-the-loop Accessibility helper scoped strictly to LinkedIn and Indeed.
 * Reads visible job context and fills standard EditText fields ONLY when the user taps
 * "Scan Job & Pre-Fill Fields" in the floating SZ overlay. Never auto-clicks Submit
 * and never interacts with CAPTCHAs or anti-bot challenges.
 */
class JobFormAccessibilityService : AccessibilityService() {

    data class ScreenSnapshot(
        val sourceApp: String,
        val headline: String,
        val fullText: String,
        val editableCount: Int
    )

    data class FillReport(
        val snapshot: ScreenSnapshot,
        val filledFields: List<String>,
        val skippedFields: List<String>
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg == LINKEDIN_PKG || pkg == INDEED_PKG) {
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

    fun scanAndPreFillVisibleForm(): FillReport {
        val root = rootInActiveWindow
            ?: return FillReport(
                snapshot = ScreenSnapshot(detectSourceLabel(lastKnownPackage), "No active LinkedIn/Indeed window", "", 0),
                filledFields = emptyList(),
                skippedFields = emptyList()
            )

        val pkg = root.packageName?.toString() ?: lastKnownPackage
        val sourceLabel = detectSourceLabel(pkg)

        val textChunks = mutableListOf<String>()
        val editNodes = mutableListOf<Pair<AccessibilityNodeInfo, String>>()
        collectNodes(root, textChunks, editNodes, "")

        val fullText = textChunks.distinct().joinToString(" · ").take(3000)
        val headline = textChunks.firstOrNull { it.length in 6..90 } ?: "$sourceLabel Job Screen"

        val filled = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        for ((node, label) in editNodes) {
            val currentText = node.text?.toString()?.trim().orEmpty()
            val hint = node.hintText?.toString()?.trim().orEmpty()
            val effectiveLabel = listOf(label, hint, node.contentDescription?.toString().orEmpty())
                .firstOrNull { it.isNotBlank() }
                .orEmpty()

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

        return FillReport(
            snapshot = ScreenSnapshot(sourceLabel, headline, fullText, editNodes.size),
            filledFields = filled,
            skippedFields = skipped
        )
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        texts: MutableList<String>,
        edits: MutableList<Pair<AccessibilityNodeInfo, String>>,
        lastLabel: String
    ): String {
        if (node == null) return lastLabel
        var runningLabel = lastLabel

        val nodeText = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = node.hintText?.toString()?.trim().orEmpty()

        val className = node.className?.toString().orEmpty()
        val isEditable = node.isEditable || className.contains("EditText", ignoreCase = true)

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
            runningLabel = collectNodes(node.getChild(i), texts, edits, runningLabel)
        }
        return runningLabel
    }

    private fun detectSourceLabel(pkg: String): String = when (pkg) {
        LINKEDIN_PKG -> "LinkedIn"
        INDEED_PKG -> "Indeed"
        else -> "Screen"
    }

    companion object {
        const val LINKEDIN_PKG = "com.linkedin.android"
        const val INDEED_PKG = "com.indeed.android.jobsearch"

        @Volatile
        var instance: JobFormAccessibilityService? = null

        @Volatile
        var lastKnownPackage: String = ""
    }
}
