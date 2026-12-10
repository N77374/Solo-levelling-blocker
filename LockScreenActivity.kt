package com.system.soloblocker

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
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

        val rootView = findViewById<View>(android.R.id.content)
        val textViews = mutableListOf<TextView>()
        collectTextViews(rootView, textViews)

        if (textViews.isNotEmpty()) {
            textViews[0].text = "ACCESS DENIED"
        }
        if (textViews.size >= 2) {
            textViews[1].text =
                "PLAYER ${QuestRepository.PLAYER_NAME.uppercase()}: $remaining DAILY QUEST(S) REMAINING\nTARGET: $blockedPkg"
        }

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

    private fun collectTextViews(view: View, out: MutableList<TextView>) {
        if (view is TextView && view !is Button) {
            out.add(view)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }
}
