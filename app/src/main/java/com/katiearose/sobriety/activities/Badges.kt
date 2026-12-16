package com.katiearose.sobriety.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityBadgesBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.badges
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.badgeColumns
import com.katiearose.sobriety.utils.fillBadgeGrid
import com.katiearose.sobriety.utils.visibleBadges
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.loadAddictionFromIntent
import kotlinx.datetime.TimeZone

/**
 * Badges of one entry (Sobriety Neo): a grid of all badges, earned ones with their date, the
 * others with their progress (see utils/BadgeViews.kt). The badges are calculated from the
 * entry's data each time (see `badges()` in the shared module); nothing extra is stored. Opened
 * from the summary screen; the new main screen shows them in its "Progress" section too.
 */
class Badges : AppCompatActivity() {

    private lateinit var binding: ActivityBadgesBinding
    private lateinit var addiction: Addiction

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityBadgesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        title = getString(R.string.badges)
        supportActionBar?.subtitle = addiction.name
    }

    override fun onResume() {
        super.onResume()
        if (!::addiction.isInitialized) return
        // Recalculated every time: the data may have changed on another screen.
        val states = visibleBadges(addiction.badges(System.currentTimeMillis(), TimeZone.currentSystemDefault()))
        binding.badgesCount.text = getString(R.string.badges_count, states.count { it.earned }, states.size)
        fillBadgeGrid(binding.badgeGrid, states, badgeColumns())
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.badges, R.string.info_badges) || super.onOptionsItemSelected(item)
}
