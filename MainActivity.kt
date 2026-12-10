package com.system.soloblocker

import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var quests: MutableList<Quest>
    private lateinit var adapter: QuestAdapter

    private lateinit var tvSystemTag: TextView
    private lateinit var tvLevel: TextView
    private lateinit var tvRankTitle: TextView
    private lateinit var tvDailyLogSummary: TextView
    private lateinit var tvXpCount: TextView
    private lateinit var tvShieldStatus: TextView
    private lateinit var tvNextLevelHint: TextView
    private lateinit var progressXp: ProgressBar

    private val rankOptions = listOf(
        "E-RANK" to 20,
        "D-RANK" to 35,
        "C-RANK" to 50,
        "B-RANK" to 75,
        "A-RANK" to 100,
        "S-RANK" to 150
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvSystemTag = findViewById(R.id.tvSystemTag)
        tvLevel = findViewById(R.id.tvLevel)
        tvRankTitle = findViewById(R.id.tvRankTitle)
        tvDailyLogSummary = findViewById(R.id.tvDailyLogSummary)
        tvXpCount = findViewById(R.id.tvXpCount)
        tvShieldStatus = findViewById(R.id.tvShieldStatus)
        tvNextLevelHint = findViewById(R.id.tvNextLevelHint)
        progressXp = findViewById(R.id.progressXp)

        tvSystemTag.text = "[SYSTEM // PLAYER: ${QuestRepository.PLAYER_NAME.uppercase()}]"

        val etQuestInput = findViewById<EditText>(R.id.etQuestInput)
        val spinnerRank = findViewById<Spinner>(R.id.spinnerRank)
        val btnAddQuest = findViewById<Button>(R.id.btnAddQuest)
        val btnPermissions = findViewById<Button>(R.id.btnPermissions)
        val btnSelectApps = findViewById<Button>(R.id.btnSelectApps)
        val rvQuests = findViewById<RecyclerView>(R.id.rvQuests)

        val spinnerAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            rankOptions.map { it.first }
        )
        spinnerRank.adapter = spinnerAdapter

        quests = QuestRepository.getQuests(this)
        adapter = QuestAdapter(
            quests = quests,
            onToggle = { quest, isChecked ->
                quest.completed = isChecked
                QuestRepository.saveQuests(this, quests)
                QuestRepository.addXp(this, if (isChecked) quest.xp else -quest.xp)
                refreshPlayerHud()
            },
            onDelete = { quest ->
                quests.remove(quest)
                QuestRepository.saveQuests(this, quests)
                adapter.notifyDataSetChanged()
                refreshPlayerHud()
            }
        )

        rvQuests.layoutManager = LinearLayoutManager(this)
        rvQuests.adapter = adapter

        btnAddQuest.setOnClickListener {
            val title = etQuestInput.text.toString().trim()
            if (title.isEmpty()) return@setOnClickListener
            val (rankName, xpVal) = rankOptions[spinnerRank.selectedItemPosition]
            quests.add(
                0,
                Quest(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    rank = rankName,
                    xp = xpVal,
                    completed = false,
                    dateKey = QuestRepository.todayKey()
                )
            )
            QuestRepository.saveQuests(this, quests)
            adapter.notifyDataSetChanged()
            etQuestInput.text.clear()
            refreshPlayerHud()
        }

        btnPermissions.setOnClickListener {
            requestRequiredPermissions()
        }

        btnSelectApps.setOnClickListener {
            showAppPickerDialog()
        }

        refreshPlayerHud()
        startBlockerServiceIfReady()
    }

    override fun onResume() {
        super.onResume()
        val freshQuests = QuestRepository.getQuests(this)
        quests.clear()
        quests.addAll(freshQuests)
        if (::adapter.isInitialized) {
            adapter.notifyDataSetChanged()
        }
        refreshPlayerHud()
        startBlockerServiceIfReady()
    }

    private fun refreshPlayerHud() {
        val totalXp = QuestRepository.getTotalXp(this)
        val xpPerLevel = 100
        val level = (totalXp / xpPerLevel) + 1
        val currentLevelXp = totalXp % xpPerLevel
        val xpRemainingForNextLevel = xpPerLevel - currentLevelXp

        tvLevel.text = "LVL $level"
        tvXpCount.text = "$currentLevelXp / $xpPerLevel XP"
        progressXp.max = xpPerLevel
        progressXp.progress = currentLevelXp

        // Rank upgrades every 10 levels: LVL 1-9 (E), 10-19 (D), 20-29 (C), 30-39 (B), 40-49 (A), 50-59 (S), 60+ (Shadow Monarch)
        val rankInfo = when {
            level >= 60 -> "SHADOW MONARCH" to null
            level >= 50 -> "S-RANK HUNTER" to 60
            level >= 40 -> "A-RANK HUNTER" to 50
            level >= 30 -> "B-RANK HUNTER" to 40
            level >= 20 -> "C-RANK HUNTER" to 30
            level >= 10 -> "D-RANK HUNTER" to 20
            else -> "E-RANK HUNTER" to 10
        }

        tvRankTitle.text = rankInfo.first
        val rankMilestoneText = rankInfo.second?.let { nextRankLvl ->
            "NEXT RANK AT LVL $nextRankLvl"
        } ?: "MAX RANK REACHED"
        tvNextLevelHint.text = "$xpRemainingForNextLevel XP TO LVL ${level + 1} • $rankMilestoneText"

        val (doneToday, xpToday) = QuestRepository.getTodayProgress(this)
        tvDailyLogSummary.text = "TODAY: $doneToday/${quests.size} DONE | +$xpToday XP"

        val hasPending = quests.any { !it.completed }
        if (hasPending) {
            tvShieldStatus.text = "BARRIER: ACTIVE (${quests.count { !it.completed }} LEFT)"
            tvShieldStatus.setTextColor(ContextCompat.getColor(this, R.color.crimson_alert))
        } else {
            tvShieldStatus.text = "BARRIER: DISENGAGED"
            tvShieldStatus.setTextColor(ContextCompat.getColor(this, R.color.emerald_clear))
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expectedComponent = ComponentName(this, QuestAccessibilityService::class.java)
        val enabledServicesSetting = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServicesSetting)
        while (colonSplitter.hasNext()) {
            val componentNameString = colonSplitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentNameString)
            if (enabledComponent != null && enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun requestRequiredPermissions() {
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(
                this,
                "Turn ON 'SYSTEM // Quest Blocker' under Accessibility",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        if (!hasUsageStatsPermission()) {
            Toast.makeText(this, "Enable Usage Access for SYSTEM Quest Blocker", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Enable 'Display over other apps' permission", Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        Toast.makeText(this, "All System Permissions Active!", Toast.LENGTH_SHORT).show()
        startBlockerServiceIfReady()
    }

    private fun startBlockerServiceIfReady() {
        if (hasUsageStatsPermission() && Settings.canDrawOverlays(this)) {
            val serviceIntent = Intent(this, AppBlockerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        }
    }

    private fun showAppPickerDialog() {
        val pm = packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }

        val appNames = installedApps.map { pm.getApplicationLabel(it).toString() }.toTypedArray()
        val appPackages = installedApps.map { it.packageName }
        val currentlyBlocked = QuestRepository.getBlockedPackages(this).toMutableSet()
        val checkedItems = BooleanArray(appPackages.size) { idx ->
            currentlyBlocked.contains(appPackages[idx])
        }

        AlertDialog.Builder(this)
            .setTitle("SELECT RESTRICTED APPS")
            .setMultiChoiceItems(appNames, checkedItems) { _, which, isChecked ->
                if (isChecked) {
                    currentlyBlocked.add(appPackages[which])
                } else {
                    currentlyBlocked.remove(appPackages[which])
                }
            }
            .setPositiveButton("SAVE SEAL") { _, _ ->
                QuestRepository.setBlockedPackages(this, currentlyBlocked)
                Toast.makeText(this, "${currentlyBlocked.size} apps sealed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }
}
