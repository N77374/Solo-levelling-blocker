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
    private lateinit var tvQuestHeader: TextView
    private lateinit var tvNextLevelHint: TextView
    private lateinit var progressXp: ProgressBar
    private lateinit var btnSelectApps: Button

    private val rankOptions = QuestRepository.RANK_TIERS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvSystemTag = findViewById(R.id.tvSystemTag)
        tvLevel = findViewById(R.id.tvLevel)
        tvRankTitle = findViewById(R.id.tvRankTitle)
        tvDailyLogSummary = findViewById(R.id.tvDailyLogSummary)
        tvXpCount = findViewById(R.id.tvXpCount)
        tvShieldStatus = findViewById(R.id.tvShieldStatus)
        tvQuestHeader = findViewById(R.id.tvQuestHeader)
        tvNextLevelHint = findViewById(R.id.tvNextLevelHint)
        progressXp = findViewById(R.id.progressXp)
        btnSelectApps = findViewById(R.id.btnSelectApps)

        tvSystemTag.text = "[SYSTEM // PLAYER: ${QuestRepository.PLAYER_NAME.uppercase()}]"

        val etQuestInput = findViewById<EditText>(R.id.etQuestInput)
        val spinnerRank = findViewById<Spinner>(R.id.spinnerRank)
        val btnAddQuest = findViewById<Button>(R.id.btnAddQuest)
        val btnPermissions = findViewById<Button>(R.id.btnPermissions)
        val rvQuests = findViewById<RecyclerView>(R.id.rvQuests)

        spinnerRank.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            rankOptions.map { it.first }
        )

        quests = QuestRepository.getQuests(this)
        adapter = QuestAdapter(
            quests = quests,
            onToggle = { quest, isChecked ->
                quest.completed = isChecked
                QuestRepository.saveQuests(this, quests)
                QuestRepository.addXp(this, if (isChecked) quest.xp else -quest.xp)
                refreshPlayerHud()
            },
            onChangeRank = { quest ->
                showChangeRankDialog(quest)
            },
            onDelete = { quest ->
                val maxDeletes = QuestRepository.MAX_MONTHLY_TASK_DELETES
                val deletesLeft = QuestRepository.getRemainingTaskDeletes(this)
                if (deletesLeft <= 0) {
                    AlertDialog.Builder(this)
                        .setTitle("DELETE LOCKED (0/$maxDeletes LEFT)")
                        .setMessage(
                            "Player ${QuestRepository.PLAYER_NAME}: You have already used all $maxDeletes monthly task deletions.\n\n" +
                                "Task deletions reset on ${QuestRepository.nextMonthResetDate()}."
                        )
                        .setPositiveButton("UNDERSTOOD", null)
                        .show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("DELETE QUEST? ($deletesLeft/$maxDeletes LEFT)")
                        .setMessage(
                            "Delete \"${quest.title}\"? This uses 1 of your $maxDeletes allowed task deletions for this month."
                        )
                        .setPositiveButton("DELETE") { _, _ ->
                            val ctx = this@MainActivity
                            if (QuestRepository.tryConsumeTaskDelete(ctx)) {
                                if (quest.completed) {
                                    QuestRepository.addXp(ctx, -quest.xp)
                                }
                                quests.remove(quest)
                                QuestRepository.saveQuests(ctx, quests)
                                adapter.notifyDataSetChanged()
                                refreshPlayerHud()
                                val nowLeft = QuestRepository.getRemainingTaskDeletes(ctx)
                                Toast.makeText(
                                    ctx,
                                    "Quest deleted ($nowLeft/$maxDeletes monthly deletes left)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .setNegativeButton("CANCEL", null)
                        .show()
                }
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

    private fun showChangeRankDialog(quest: Quest) {
        val labels = rankOptions.map { "${it.first} (+${it.second} XP)" }.toTypedArray()
        val currentIndex = rankOptions.indexOfFirst { it.first == quest.rank }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("CHANGE QUEST RANK")
            .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                val (newRank, newXp) = rankOptions[which]
                val oldXp = quest.xp
                quest.rank = newRank
                quest.xp = newXp

                if (quest.completed) {
                    QuestRepository.addXp(this, newXp - oldXp)
                }

                QuestRepository.saveQuests(this, quests)
                adapter.notifyDataSetChanged()
                refreshPlayerHud()
                Toast.makeText(this, "Rank set to $newRank (+$newXp XP)", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("CANCEL", null)
            .show()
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

        val remaining = quests.count { !it.completed }
        tvQuestHeader.text = "ACTIVE QUESTS ($remaining LEFT TO UNLOCK APPS)"

        if (remaining > 0) {
            tvShieldStatus.text = "BARRIER: ACTIVE ($remaining LEFT)"
            tvShieldStatus.setTextColor(ContextCompat.getColor(this, R.color.crimson_alert))
        } else {
            tvShieldStatus.text = "BARRIER: DISENGAGED"
            tvShieldStatus.setTextColor(ContextCompat.getColor(this, R.color.emerald_clear))
        }

        val editsLeft = QuestRepository.getRemainingSealEdits(this)
        btnSelectApps.text = "RESTRICTED ($editsLeft/${QuestRepository.MAX_MONTHLY_SEAL_EDITS})"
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
        val editsLeft = QuestRepository.getRemainingSealEdits(this)
        val currentlyBlocked = QuestRepository.getBlockedPackages(this).toMutableSet()

        if (editsLeft <= 0) {
            AlertDialog.Builder(this)
                .setTitle("SEAL LOCKED (0/2 EDITS LEFT)")
                .setMessage(
                    "Player ${QuestRepository.PLAYER_NAME}: You have already used both monthly seal modifications.\n\n" +
                        "${currentlyBlocked.size} apps remain sealed until ${QuestRepository.nextMonthResetDate()}."
                )
                .setPositiveButton("UNDERSTOOD", null)
                .show()
            return
        }

        val pm = packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }

        val appNames = installedApps.map { pm.getApplicationLabel(it).toString() }.toTypedArray()
        val appPackages = installedApps.map { it.packageName }
        val checkedItems = BooleanArray(appPackages.size) { idx ->
            currentlyBlocked.contains(appPackages[idx])
        }

        AlertDialog.Builder(this)
            .setTitle("RESTRICTED APPS ($editsLeft/2 EDITS LEFT)")
            .setMultiChoiceItems(appNames, checkedItems) { _, which, isChecked ->
                if (isChecked) {
                    currentlyBlocked.add(appPackages[which])
                } else {
                    currentlyBlocked.remove(appPackages[which])
                }
            }
            .setPositiveButton("SAVE SEAL") { _, _ ->
                val saved = QuestRepository.tryUpdateBlockedPackages(this, currentlyBlocked)
                if (saved) {
                    val nowLeft = QuestRepository.getRemainingSealEdits(this)
                    refreshPlayerHud()
                    Toast.makeText(
                        this,
                        "${currentlyBlocked.size} apps sealed ($nowLeft/2 edits left this month)",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(this, "Seal locked until next month!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }
}
