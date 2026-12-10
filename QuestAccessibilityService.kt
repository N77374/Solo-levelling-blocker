package com.system.soloblocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

class QuestAccessibilityService : AccessibilityService() {

    private var lastBlockedPackage: String? = null
    private var lastBlockTimeMs: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        if (ev.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkgName = ev.packageName?.toString() ?: return
        if (pkgName == packageName) return

        if (!QuestRepository.hasIncompleteQuests(this)) return

        val blockedPackages = QuestRepository.getBlockedPackages(this)
        if (!blockedPackages.contains(pkgName)) return

        val now = SystemClock.elapsedRealtime()
        if (pkgName == lastBlockedPackage && (now - lastBlockTimeMs) < 1200L) {
            return
        }

        lastBlockedPackage = pkgName
        lastBlockTimeMs = now

        val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra("BLOCKED_PACKAGE", pkgName)
        }

        try {
            startActivity(lockIntent)
        } catch (_: Exception) {
            // Fallback to Home if starting an activity directly is restricted by OEM/OS state
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() {
        // No-op
    }
}
