package com.system.soloblocker

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class LockScreenActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lock_screen)

        val blockedPkg = intent.getStringExtra("BLOCKED_PACKAGE") ?: "DISTRACTION"
        val appLabel = try {
            val appInfo = packageManager.getApplicationInfo(blockedPkg, 0)
            packageManager.getApplicationLabel(appInfo).toString().uppercase()
        } catch (e: Exception) {
            blockedPkg.uppercase()
        }

        val tvMessage = findViewById<TextView>(R.id.tvBlockedAppMessage)
        val tvRemaining = findViewById<TextView>(R.id.tvRemainingQuestsCount)
        val btnReturn = findViewById<Button>(R.id.btnReturnToQuests)

        val remaining = QuestRepository.getIncompleteCount(this)
        tvMessage.text = "[$appLabel] IS SEALED BY THE SYSTEM.\nComplete all active quests to lift the barrier."
        tvRemaining.text = "INCOMPLETE QUESTS: $remaining"

        btnReturn.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(intent)
            finish()
        }

        // Prevent bypassing the lock screen via the system Back button
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep player locked on System Warning screen
            }
        })
    }
}
