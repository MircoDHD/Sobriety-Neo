package com.katiearose.sobriety.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.katiearose.sobriety.R
import com.katiearose.sobriety.fragments.StatisticsFragment
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.handleInfoMenuItem

/**
 * Statistics screen (Sobriety Neo, both UI variants): hosts [StatisticsFragment], which has all
 * the content. The new main screen shows the same content (with badges) as its "Progress" section.
 */
class Statistics : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = R.id.fragment_container })
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, StatisticsFragment.newInstance(showBadges = false))
                .commit()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.statistics, R.string.info_statistics) || super.onOptionsItemSelected(item)
}
