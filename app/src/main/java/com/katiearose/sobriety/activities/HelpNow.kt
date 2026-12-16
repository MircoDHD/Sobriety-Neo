package com.katiearose.sobriety.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.katiearose.sobriety.R
import com.katiearose.sobriety.fragments.HelpNowFragment
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.dismissOrphanedMomentPickers
import com.katiearose.sobriety.utils.handleInfoMenuItem

/**
 * "Help now" screen (Sobriety Neo): hosts [HelpNowFragment], which has all the content.
 *
 * Opened for one entry (extra [Main.EXTRA_ADDICTION_POSITION], from the summary screen or the
 * relapse sheet) or for all entries (no extra, from the main screen of the classic UI; the new UI
 * shows the same content as a section of its main screen).
 */
class HelpNow : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        val container = FrameLayout(this).apply { id = R.id.fragment_container }
        setContentView(container)
        // Date / time pickers of the craving sheet that survived a rotation lost their callback.
        dismissOrphanedMomentPickers()
        title = getString(R.string.help_now)
        // After a rotation the fragment manager brings the fragment back by itself.
        if (savedInstanceState == null) {
            val position = intent.getIntExtra(Main.EXTRA_ADDICTION_POSITION, -1)
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, HelpNowFragment.newInstance(position))
                .commit()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.help_now, R.string.info_help_now) || super.onOptionsItemSelected(item)
}
