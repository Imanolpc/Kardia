package imanolpc.kardia.core.study

import android.content.Context
import java.time.LocalDate

/**
 * Gestiona la racha diaria de estudio y el contador de repasos del día en SharedPreferences.
 */
class StudyStreakManager(context: Context) {

    data class StudyStats(
        val currentStreak: Int = 0,
        val bestStreak: Int = 0,
        val todayReviewedCount: Int = 0
    )

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getStats(): StudyStats {
        val today = LocalDate.now().toEpochDay()
        val lastDay = prefs.getLong(KEY_LAST_DAY, -1L)
        val savedStreak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        val bestStreak = prefs.getInt(KEY_BEST_STREAK, 0)
        val todayCount = if (lastDay == today) prefs.getInt(KEY_TODAY_COUNT, 0) else 0

        val activeStreak = when {
            lastDay == today || lastDay == today - 1L -> savedStreak
            else -> 0
        }

        return StudyStats(
            currentStreak = activeStreak,
            bestStreak = bestStreak,
            todayReviewedCount = todayCount
        )
    }

    fun recordReview(): StudyStats {
        val today = LocalDate.now().toEpochDay()
        val lastDay = prefs.getLong(KEY_LAST_DAY, -1L)
        val savedStreak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        val savedBest = prefs.getInt(KEY_BEST_STREAK, 0)

        val newStreak = when {
            lastDay == today -> savedStreak.coerceAtLeast(1)
            lastDay == today - 1L -> savedStreak + 1
            else -> 1
        }
        val newTodayCount = if (lastDay == today) {
            prefs.getInt(KEY_TODAY_COUNT, 0) + 1
        } else {
            1
        }
        val newBest = maxOf(savedBest, newStreak)

        prefs.edit()
            .putLong(KEY_LAST_DAY, today)
            .putInt(KEY_CURRENT_STREAK, newStreak)
            .putInt(KEY_BEST_STREAK, newBest)
            .putInt(KEY_TODAY_COUNT, newTodayCount)
            .apply()

        return StudyStats(
            currentStreak = newStreak,
            bestStreak = newBest,
            todayReviewedCount = newTodayCount
        )
    }

    companion object {
        private const val PREFS_NAME = "kardia_study_stats"
        private const val KEY_LAST_DAY = "last_study_epoch_day"
        private const val KEY_CURRENT_STREAK = "current_streak"
        private const val KEY_BEST_STREAK = "best_streak"
        private const val KEY_TODAY_COUNT = "today_reviewed_count"
    }
}
