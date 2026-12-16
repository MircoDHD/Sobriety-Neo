package com.katiearose.sobriety.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.katiearose.sobriety.R
import com.katiearose.sobriety.fragments.CravingsFragment
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.checkValidIntentData
import com.katiearose.sobriety.utils.dismissOrphanedMomentPickers
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.loadAddictionFromIntent

/**
 * Craving log of one entry (Sobriety Neo): hosts [CravingsFragment], which has all the content.
 * Opened from the summary screen and from the "Help now" screen.
 */
class Cravings : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        val addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        setContentView(FrameLayout(this).apply { id = R.id.fragment_container })
        // Date / time pickers of the craving sheet that survived a rotation lost their callback.
        dismissOrphanedMomentPickers()
        title = getString(R.string.cravings)
        supportActionBar?.subtitle = addiction.name
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, CravingsFragment.newInstance(checkValidIntentData()))
                .commit()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.cravings, R.string.info_cravings) || super.onOptionsItemSelected(item)
}
