package com.system.soloblocker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Quest(
    val id: String,
    val title: String,
    var rank: String,
    var xp: Int,
    var completed: Boolean,
    val dateKey: String = QuestRepository.todayKey()
)

object QuestRepository {
    const val PLAYER_NAME = "Nevil"
    const val MAX_MONTHLY_SEAL_EDITS = 2
    const val MAX_MONTHLY_TASK_DELETES = 2

    private const val PREFS_NAME = "solo_system_prefs"
    private const val KEY_QUESTS = "quests_json"
    private const val KEY_DAILY_HISTORY = "daily_history_json"
    private const val KEY_BLOCKED_APPS = "blocked_packages"
    private const val KEY_TOTAL_XP = "total_xp"
    private const val KEY_SEAL_EDIT_MONTH = "seal_edit_month"
    private const val KEY_SEAL_EDIT_COUNT = "seal_edit_count"
    private const val KEY_TASK_DELETE_MONTH = "task_delete_month"
    private const val KEY_TASK_DELETE_COUNT = "task_delete_count"

    val RANK_TIERS = listOf(
        "E-RANK" to 20,
        "D-RANK" to 35,
        "C-RANK" to 50,
        "B-RANK" to 75,
        "A-RANK" to 100,
        "S-RANK" to 150
    )

    fun xpForRank(rank: String): Int {
        return RANK_TIERS.firstOrNull { it.first == rank }?.second ?: 20
    }

    private val DEFAULT_DISTRACTIONS = setOf(
        "com.instagram.android",
        "com.google.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.snapchat.android"
    )

    fun todayKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun currentMonthKey(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    fun nextMonthResetDate(): String {
        val cal = Calendar.getInstance().apply {
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM 1, yyyy", Locale.US).format(cal.time)
    }

    fun getRemainingSealEdits(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentMonth = currentMonthKey()
        val savedMonth = prefs.getString(KEY_SEAL_EDIT_MONTH, null)
        if (savedMonth != currentMonth) {
            prefs.edit()
                .putString(KEY_SEAL_EDIT_MONTH, currentMonth)
                .putInt(KEY_SEAL_EDIT_COUNT, 0)
                .apply()
            return MAX_MONTHLY_SEAL_EDITS
        }
        val used = prefs.getInt(KEY_SEAL_EDIT_COUNT, 0)
        return (MAX_MONTHLY_SEAL_EDITS - used).coerceAtLeast(0)
    }

    fun tryUpdateBlockedPackages(context: Context, newPackages: Set<String>): Boolean {
        val currentPackages = getBlockedPackages(context)
        if (newPackages == currentPackages) {
            return true
        }

        val remaining = getRemainingSealEdits(context)
        if (remaining <= 0) {
            return false
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentMonth = currentMonthKey()
        val used = prefs.getInt(KEY_SEAL_EDIT_COUNT, 0)

        prefs.edit()
            .putString(KEY_SEAL_EDIT_MONTH, currentMonth)
            .putInt(KEY_SEAL_EDIT_COUNT, used + 1)
            .putStringSet(KEY_BLOCKED_APPS, newPackages)
            .apply()

        return true
    }

    fun getRemainingTaskDeletes(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentMonth = currentMonthKey()
        val savedMonth = prefs.getString(KEY_TASK_DELETE_MONTH, null)
        if (savedMonth != currentMonth) {
            prefs.edit()
                .putString(KEY_TASK_DELETE_MONTH, currentMonth)
                .putInt(KEY_TASK_DELETE_COUNT, 0)
                .apply()
            return MAX_MONTHLY_TASK_DELETES
        }
        val used = prefs.getInt(KEY_TASK_DELETE_COUNT, 0)
        return (MAX_MONTHLY_TASK_DELETES - used).coerceAtLeast(0)
    }

    fun tryConsumeTaskDelete(context: Context): Boolean {
        if (getRemainingTaskDeletes(context) <= 0) {
            return false
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentMonth = currentMonthKey()
        val used = prefs.getInt(KEY_TASK_DELETE_COUNT, 0)

        prefs.edit()
            .putString(KEY_TASK_DELETE_MONTH, currentMonth)
            .putInt(KEY_TASK_DELETE_COUNT, used + 1)
            .apply()

        return true
    }

    private fun parseQuestsArray(raw: String?): MutableList<Quest> {
        if (raw.isNullOrBlank()) return mutableListOf()
        val arr = JSONArray(raw)
        val list = mutableListOf<Quest>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                Quest(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    rank = obj.getString("rank"),
                    xp = obj.getInt("xp"),
                    completed = obj.getBoolean("completed"),
                    dateKey = obj.optString("dateKey", todayKey())
                )
            )
        }
        return list
    }

    private fun toJsonString(quests: List<Quest>): String {
        val arr = JSONArray()
        for (q in quests) {
            val obj = JSONObject()
            obj.put("id", q.id)
            obj.put("title", q.title)
            obj.put("rank", q.rank)
            obj.put("xp", q.xp)
            obj.put("completed", q.completed)
            obj.put("dateKey", q.dateKey)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun archivePreviousDays(context: Context, allQuests: List<Quest>): MutableList<Quest> {
        val today = todayKey()
        val pastQuests = allQuests.filter { it.dateKey != today }
        val carriedDailyQuests = pastQuests.map { it.copy(completed = false, dateKey = today) }

        val todayQuests = allQuests.filter { it.dateKey == today }.toMutableList()
        val existingIds = todayQuests.map { it.id }.toSet()
        for (daily in carriedDailyQuests) {
            if (daily.id !in existingIds) {
                todayQuests.add(daily)
            }
        }

        if (pastQuests.isNotEmpty()) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val historyRoot = try {
                JSONObject(prefs.getString(KEY_DAILY_HISTORY, "{}") ?: "{}")
            } catch (_: Exception) {
                JSONObject()
            }

            val byDate = pastQuests.groupBy { it.dateKey }
            for ((date, dayList) in byDate) {
                val existingForDate = parseQuestsArray(historyRoot.optString(date, null))
                val archiveIds = existingForDate.map { it.id }.toSet()
                for (item in dayList) {
                    if (item.id !in archiveIds) {
                        existingForDate.add(item)
                    }
                }
                historyRoot.put(date, JSONArray(toJsonString(existingForDate)))
            }

            prefs.edit()
                .putString(KEY_DAILY_HISTORY, historyRoot.toString())
                .putString(KEY_QUESTS, toJsonString(todayQuests))
                .apply()
        }

        return todayQuests
    }

    fun getQuests(context: Context): MutableList<Quest> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_QUESTS, null) ?: return mutableListOf()
        val parsed = parseQuestsArray(raw)
        return archivePreviousDays(context, parsed)
    }

    fun saveQuests(context: Context, quests: List<Quest>) {
        val today = todayKey()
        val normalized = quests.map { it.copy(dateKey = today) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUESTS, toJsonString(normalized))
            .apply()
    }

    fun getTodayProgress(context: Context): Pair<Int, Int> {
        val todayQuests = getQuests(context)
        val completedCount = todayQuests.count { it.completed }
        val earnedXpToday = todayQuests.filter { it.completed }.sumOf { it.xp }
        return completedCount to earnedXpToday
    }

    fun hasIncompleteQuests(context: Context): Boolean {
        val quests = getQuests(context)
        return quests.any { !it.completed }
    }

    fun getIncompleteCount(context: Context): Int {
        return getQuests(context).count { !it.completed }
    }

    fun getTotalXp(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TOTAL_XP, 0)
    }

    fun addXp(context: Context, delta: Int) {
        val current = getTotalXp(context)
        val updated = (current + delta).coerceAtLeast(0)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_TOTAL_XP, updated)
            .apply()
    }

    fun getBlockedPackages(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_BLOCKED_APPS, DEFAULT_DISTRACTIONS) ?: DEFAULT_DISTRACTIONS
    }
}
