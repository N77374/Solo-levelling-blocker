    const val MAX_MONTHLY_TASK_DELETES = 2

    private const val KEY_TASK_DELETE_MONTH = "task_delete_month"
    private const val KEY_TASK_DELETE_COUNT = "task_delete_count"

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
    
