package com.katiearose.sobriety.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityHabitsBinding
import com.katiearose.sobriety.databinding.ItemHabitRowBinding
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.addHabit
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.bindHabit
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.offerHabitRating
import com.katiearose.sobriety.utils.write

/**
 * All healthy habits (Sobriety Neo): the active ones with today's mark, below them the archived
 * ones. Opened from the check-in section (new UI) or from the menu of the main screen (classic).
 */
class Habits : AppCompatActivity() {

    private lateinit var binding: ActivityHabitsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityHabitsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Rating a habit needs the entries; the list is empty if Android restarted only this screen.
        if (Trackers.ensureLoaded(this)) CacheHandler(this).write()
        binding.addHabitFab.setOnClickListener { addHabit() }
    }

    override fun onResume() {
        super.onResume()
        // Habits may have been changed on another screen, or a new day may have begun.
        showHabits()
    }

    private fun showHabits() {
        val (archived, active) = HabitStore.load(this).habits.partition { it.archived }
        binding.habitsEmpty.visibility = if (active.isEmpty()) View.VISIBLE else View.GONE
        binding.habitsArchivedTitle.visibility = if (archived.isEmpty()) View.GONE else View.VISIBLE
        fill(binding.habitsActive, active)
        fill(binding.habitsArchived, archived)
    }

    private fun fill(list: LinearLayout, habits: List<Habit>) {
        list.removeAllViews()
        for (habit in habits) {
            ItemHabitRowBinding.inflate(layoutInflater, list, true).bindHabit(habit, currentHabitDay()) { justDone ->
                showHabits()
                if (justDone) binding.root.offerHabitRating(habit.id) { showHabits() }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.habits, R.string.info_habits) || super.onOptionsItemSelected(item)
}
