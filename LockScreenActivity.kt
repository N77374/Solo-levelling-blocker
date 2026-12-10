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

        val blockedPkg = intent.getStringExtra("BLOCKED_PACKAGE") ?: "RESTRICTED APP"
        val remaining = QuestRepository.getIncompleteCount(this)

        findViewById<TextView>(R.id.tvLockTitle).text = "ACCESS DENIED"
        findViewById<TextView>(R.id.tvLockSubtitle).text =
            "PLAYER ${QuestRepository.PLAYER_NAME.uppercase()}: $remaining DAILY QUEST(S) REMAINING\nTARGET: $blockedPkg"

        findViewById<Button>(R.id.btnReturnToQuests).setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(intent)
            finish()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(homeIntent)
                finish()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (!QuestRepository.hasIncompleteQuests(this)) {
            finish()
        }
    }
}
