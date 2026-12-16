package com.katiearose.sobriety.activities

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityCravingsBinding
import com.katiearose.sobriety.databinding.ListItemCravingBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Craving
import com.katiearose.sobriety.shared.cravingSummary
import com.katiearose.sobriety.shared.deleteCraving
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.dismissOrphanedMomentPickers
import com.katiearose.sobriety.utils.formatMoment
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.loadAddictionFromIntent
import com.katiearose.sobriety.utils.showConfirmDialog
import com.katiearose.sobriety.utils.showLogCravingSheet
import com.katiearose.sobriety.utils.write
import java.text.NumberFormat

/**
 * Craving log of one entry (Sobriety Neo): a summary card (counts, average strength, most common
 * triggers) and the logged cravings, newest first. "+" logs a new one, tapping one deletes it
 * (after a confirmation). Opened from the summary screen and from the "Help now" screen.
 */
class Cravings : AppCompatActivity() {

    private lateinit var binding: ActivityCravingsBinding
    private lateinit var addiction: Addiction
    private val adapter = CravingAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityCravingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Date / time pickers of the craving sheet that survived a rotation lost their callback.
        dismissOrphanedMomentPickers()
        addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        title = getString(R.string.cravings)
        supportActionBar?.subtitle = addiction.name

        binding.cravingList.layoutManager = LinearLayoutManager(this)
        binding.cravingList.adapter = adapter
        binding.addCravingFab.setOnClickListener { showLogCravingSheet(addiction) { update() } }
        update()
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun update() {
        adapter.items = addiction.cravings.asReversed().toList()
        adapter.notifyDataSetChanged()
        binding.cravingEmpty.visibility = if (addiction.cravings.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun confirmDelete(craving: Craving) {
        showConfirmDialog(getString(R.string.delete), getString(R.string.craving_delete_confirm)) {
            addiction.deleteCraving(craving)
            CacheHandler(this).write()
            update()
        }
    }

    /** Text lines of the summary card at the top of the list. */
    private fun summaryLines(): Triple<String, String, String?> {
        val s = addiction.cravingSummary(System.currentTimeMillis())
        val counts = getString(R.string.craving_summary_counts, s.total, s.lastSevenDays)
        val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        val average = s.averageIntensity?.let {
            getString(R.string.craving_summary_average, format.format(it), Craving.MAX_INTENSITY)
        }.orEmpty()
        val triggers = s.topTriggers.takeIf { it.isNotEmpty() }?.let { list ->
            getString(R.string.craving_summary_triggers,
                list.joinToString(", ") { (name, count) -> getString(R.string.craving_trigger_count, name, count) })
        }
        return Triple(counts, average, triggers)
    }

    /** Position 0 is the summary card (if there are cravings), then one row per craving. */
    private inner class CravingAdapter : RecyclerView.Adapter<CravingAdapter.Holder>() {
        var items: List<Craving> = emptyList()

        private fun hasHeader() = items.isNotEmpty()

        override fun getItemCount() = if (hasHeader()) items.size + 1 else 0
        override fun getItemViewType(position: Int) = if (position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ListItemCravingBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val b = holder.b
            if (position == 0) {
                // Summary card: no bar, no click.
                val (counts, average, triggers) = summaryLines()
                b.cravingLine1.text = counts
                b.cravingStrength.text = ""
                b.cravingBar.visibility = View.GONE
                b.cravingLine2.text = average
                b.cravingLine2.visibility = if (average.isEmpty()) View.GONE else View.VISIBLE
                b.cravingLine3.text = triggers
                b.cravingLine3.visibility = if (triggers == null) View.GONE else View.VISIBLE
                b.root.setOnClickListener(null)
                b.root.isClickable = false
                return
            }
            val craving = items[position - 1]
            b.cravingLine1.text = formatMoment(craving.timeMillis)
            b.cravingStrength.text = getString(R.string.craving_intensity_short, craving.intensity, Craving.MAX_INTENSITY)
            b.cravingBar.visibility = View.VISIBLE
            b.cravingBar.max = Craving.MAX_INTENSITY
            b.cravingBar.progress = craving.intensity
            b.cravingLine2.text = craving.trigger
            b.cravingLine2.visibility = if (craving.trigger.isEmpty()) View.GONE else View.VISIBLE
            b.cravingLine3.text = craving.note
            b.cravingLine3.visibility = if (craving.note.isEmpty()) View.GONE else View.VISIBLE
            b.root.setOnClickListener { confirmDelete(craving) }
            // Screen readers say "double tap to delete" instead of only "double tap to activate".
            ViewCompat.replaceAccessibilityAction(b.root, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                getString(R.string.delete), null)
        }

        inner class Holder(val b: ListItemCravingBinding) : RecyclerView.ViewHolder(b.root)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.cravings, R.string.info_cravings) || super.onOptionsItemSelected(item)
}
