package com.system.soloblocker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Quest(
    val id: String,
    val title: String,
    val rank: String,
    val xp: Int,
    var completed: Boolean
)

object QuestRepository {
    private const val PREFS_NAME = "solo_system_prefs"
    private const val KEY_QUESTS = "quests_json"
    private const val KEY_BLOCKED_APPS = "blocked_packages"
    private const val KEY_TOTAL_XP = "total_xp"

    private val DEFAULT_DISTRACTIONS = setOf(
        "com.instagram.android",
        "com.google.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.snapchat.android"
    )

    fun getQuests(context: Context): MutableList<Quest> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_QUESTS, null) ?: return mutableListOf()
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
                    completed = obj.getBoolean("completed")
                )
            )
        }
        return list
    }

    fun saveQuests(context: Context, quests: List<Quest>) {
        val arr = JSONArray()
        for (q in quests) {
            val obj = JSONObject()
            obj.put("id", q.id)
            obj.put("title", q.title)
            obj.put("rank", q.rank)
            obj.put("xp", q.xp)
            obj.put("completed", q.completed)
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUESTS, arr.toString())
            .apply()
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

    fun setBlockedPackages(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_BLOCKED_APPS, packages)
            .apply()
    }
}
