package com.katiearose.sobriety.fragments

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.databinding.ActivityCravingsBinding
import com.katiearose.sobriety.databinding.ListItemCravingBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Craving
import com.katiearose.sobriety.shared.cravingSummary
import com.katiearose.sobriety.shared.deleteCraving
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.animationSpeedFactor
import com.katiearose.sobriety.utils.animationsEnabled
import com.katiearose.sobriety.utils.applyElasticOverscroll
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.bindEntrySelector
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.cancelStaggeredEnter
import com.katiearose.sobriety.utils.formatMoment
import com.katiearose.sobriety.utils.highlightBriefly
import com.katiearose.sobriety.utils.resetAnimationsOnChildDetach
import com.katiearose.sobriety.utils.resetElasticOverscroll
import com.katiearose.sobriety.utils.runStaggeredEnter
import com.katiearose.sobriety.utils.selectedEntry
import com.katiearose.sobriety.utils.setGentleFloat
import com.katiearose.sobriety.utils.showConfirmDialog
import com.katiearose.sobriety.utils.showLogCravingSheet
import com.katiearose.sobriety.utils.write
import java.text.NumberFormat

/**
 * Craving log (Sobriety Neo): a summary card (counts, average strength, most common triggers) and
 * the logged cravings, newest first. "+" logs a new one, tapping one deletes it (after a
 * confirmation).
 *
 * Shown by the [com.katiearose.sobriety.activities.Cravings] screen for one entry (argument
 * [ARG_POSITION]) and as a section of the new main screen, where an entry selector at the top
 * chooses the entry (remembered, see EntrySelection.kt).
 */
class CravingsFragment : Fragment(), SectionPage {

    companion object {
        /** Int argument: position in [Main.addictions]; missing or -1 = with entry selector. */
        const val ARG_POSITION = "position"
        private const val PREF_SELECTED = "cravings_selected_entry"

        /** A just logged craving glides down from this far above its place (speed "medium"). */
        private const val SLIDE_IN_DP = 28f
        private const val SLIDE_IN_MS = 320L

        fun newInstance(position: Int = -1) = CravingsFragment().apply {
            arguments = Bundle().apply { putInt(ARG_POSITION, position) }
        }
    }

    private lateinit var binding: ActivityCravingsBinding
    /** The entry shown, or null if there are no entries at all. */
    private var addiction: Addiction? = null
    private val adapter = CravingAdapter()
    private val withSelector get() = (arguments?.getInt(ARG_POSITION, -1) ?: -1) < 0

    /** Staggers the list rows only on the first resume after the view was created. */
    private var animateFirstShow = false
    private var pendingEnter: OneShotPreDrawListener? = null
    private var pendingHighlight: OneShotPreDrawListener? = null
    private var highlightAnimator: Animator? = null
    /** Slides a just logged craving into the top of the list. */
    private var slideInAnimator: Animator? = null
    private var detachListener: RecyclerView.OnChildAttachStateChangeListener? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = ActivityCravingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (Trackers.ensureLoaded(requireContext())) CacheHandler(requireContext()).write()
        binding.cravingList.layoutManager = LinearLayoutManager(requireContext())
        binding.cravingList.adapter = adapter
        binding.cravingList.applyElasticOverscroll()
        detachListener = binding.cravingList.resetAnimationsOnChildDetach()
        // Only stagger on fresh creation, not when recreating after a rotation or resize.
        animateFirstShow = savedInstanceState == null
        binding.addCravingFab.applyPressFeedback(PRESS_SCALE_BUTTON)
        binding.addCravingFab.setOnClickListener {
            addiction?.let {
                (requireActivity() as AppCompatActivity).showLogCravingSheet(it) { update(highlightTop = true) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Filled when started, so the section is ready while the user swipes towards it.
        loadContent()
    }

    override fun onResume() {
        super.onResume()
        // The rows slide in only the first time the section is really shown.
        if (animateFirstShow) {
            animateFirstShow = false
            update(animateList = true)
        }
        binding.cravingEmpty.setGentleFloat(true)
    }

    override fun refreshContent() {
        if (view != null) loadContent()
    }

    /** Data or entries may have changed elsewhere; also picks the entry. */
    private fun loadContent() {
        addiction = if (withSelector) requireContext().selectedEntry(PREF_SELECTED)
            else Main.addictions.getOrNull(arguments?.getInt(ARG_POSITION, -1) ?: -1)
        bindSelector()
        update()
    }

    override fun onPause() {
        cancelRunningAnimations()
        binding.cravingEmpty.setGentleFloat(false)
        super.onPause()
    }

    override fun onDestroyView() {
        cancelRunningAnimations()
        // The list must not keep the old views alive (adapter observers).
        binding.cravingList.adapter = null
        detachListener?.let { binding.cravingList.removeOnChildAttachStateChangeListener(it) }
        detachListener = null
        super.onDestroyView()
    }

    private fun cancelRunningAnimations() {
        highlightAnimator?.cancel()
        highlightAnimator = null
        slideInAnimator?.cancel()
        slideInAnimator = null
        pendingHighlight?.removeListener()
        pendingHighlight = null
        binding.cravingList.cancelStaggeredEnter(pendingEnter)
        pendingEnter = null
        binding.cravingList.resetElasticOverscroll()
        binding.addCravingFab.cancelPressFeedback()
        for (i in 0 until binding.cravingList.childCount) {
            binding.cravingList.getChildAt(i)?.cancelPressFeedback()
        }
    }

    /** Shows the entry selector (section only) for the current entry; choosing another updates the list. */
    private fun bindSelector() {
        binding.entrySelector.visibility = if (withSelector && addiction != null) View.VISIBLE else View.GONE
        binding.addCravingFab.visibility = if (addiction == null) View.GONE else View.VISIBLE
        if (!withSelector) return
        binding.entrySelector.bindEntrySelector(PREF_SELECTED, addiction) { chosen ->
            addiction = chosen
            bindSelector()
            update()
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun update(animateList: Boolean = false, highlightTop: Boolean = false) {
        cancelRunningAnimations()
        val entry = addiction
        val previousCount = adapter.items.size
        adapter.items = entry?.cravings?.asReversed()?.toList().orEmpty()
        val oneAdded = highlightTop && previousCount > 0 && adapter.items.size == previousCount + 1
        if (oneAdded && requireContext().animationsEnabled()) {
            // A craving was just logged: the rows below move down smoothly to make room (the
            // list's item animator), the summary card at position 0 is updated.
            adapter.notifyItemChanged(0)
            adapter.notifyItemInserted(1)
        } else {
            adapter.notifyDataSetChanged()
        }
        binding.cravingEmpty.setText(if (entry == null) R.string.help_no_entries else R.string.craving_empty)
        binding.cravingEmpty.visibility = if (adapter.items.isEmpty()) View.VISIBLE else View.GONE
        binding.cravingEmpty.setGentleFloat(isResumed)
        if (animateList && adapter.items.isNotEmpty()) {
            pendingEnter = binding.cravingList.runStaggeredEnter()
        } else if (highlightTop && adapter.items.isNotEmpty()) {
            // Position 0 is the summary card; position 1 is the newest (top) craving row.
            binding.cravingList.scrollToPosition(0)
            pendingHighlight = binding.cravingList.doOnPreDraw {
                pendingHighlight = null
                val card = binding.cravingList.findViewHolderForAdapterPosition(1)?.itemView as? MaterialCardView
                card?.let { slideInAnimator = slideIn(it) }
                highlightAnimator = card?.highlightBriefly()
            }
        }
    }

    /**
     * The new craving glides down into its place from a little above (the item animator fades it
     * in at the same time). Uses its own animator for the position, so it does not disturb the
     * fade. Returns null when animations are off.
     */
    private fun slideIn(card: View): Animator? {
        if (!requireContext().animationsEnabled()) return null
        val offset = -SLIDE_IN_DP * resources.displayMetrics.density
        return ObjectAnimator.ofFloat(card, View.TRANSLATION_Y, offset, 0f).apply {
            duration = (SLIDE_IN_MS * requireContext().animationSpeedFactor()).toLong()
            interpolator = DecelerateInterpolator(1.5f)
            addListener(object : AnimatorListenerAdapter() {
                // Also on cancel: the card never stays shifted.
                override fun onAnimationEnd(animation: Animator) {
                    card.translationY = 0f
                }
            })
            start()
        }
    }

    private fun confirmDelete(craving: Craving) {
        requireContext().showConfirmDialog(getString(R.string.delete), getString(R.string.craving_delete_confirm)) {
            addiction?.deleteCraving(craving)
            CacheHandler(requireContext()).write()
            update()
        }
    }

    /** Text lines of the summary card at the top of the list. */
    private fun summaryLines(): Triple<String, String, String?> {
        val s = addiction?.cravingSummary(System.currentTimeMillis()) ?: return Triple("", "", null)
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

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val holder = Holder(ListItemCravingBinding.inflate(LayoutInflater.from(parent.context), parent, false))
            // Only clickable craving rows get press feedback; viewType 0 is the non-clickable summary card.
            if (viewType == 1) holder.b.root.applyPressFeedback(PRESS_SCALE_CARD)
            return holder
        }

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
            b.cravingLine1.text = requireContext().formatMoment(craving.timeMillis)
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
}
