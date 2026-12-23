package com.katiearose.sobriety.utils

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ListItemArrangeCardBinding

/*
 * Order and visibility of the cards on Help now (Sobriety Neo). The user can drag the cards into
 * the order that helps them most and hide the ones they do not use ("Arrange cards" at the end of
 * the screen). Stored as two local settings; the screen sorts its cards when it is shown.
 */

/**
 * The cards of Help now, in their default order: encouraging facts first, then the user's own
 * reasons, then "This will pass", the calming tools and the actions. [key] is stored in the
 * settings and must never change; [viewId] is the card in activity_help_now.xml.
 */
enum class HelpCard(val key: String, @StringRes val title: Int, @IdRes val viewId: Int) {
    FACTS("facts", R.string.help_facts_title, R.id.fact_card),
    REASONS("reasons", R.string.help_reasons_title, R.id.reasons_card),
    INTRO("intro", R.string.help_now_intro_title, R.id.intro_card),
    WAIT("wait", R.string.help_wait_title, R.id.wait_card),
    BREATHE("breathe", R.string.help_breathe_title, R.id.breathe_card),
    IDEAS("ideas", R.string.help_ideas_title, R.id.ideas_card),
    HABITS("habits", R.string.help_habits_title, R.id.habits_card),
    CRAVING("craving", R.string.help_craving_title, R.id.craving_card);

    companion object {
        fun fromKey(key: String): HelpCard? = entries.firstOrNull { it.key == key }
    }
}

/** Setting: the card keys in the user's order, separated by commas. */
private const val PREF_HELP_CARD_ORDER = "help_card_order"

/** Setting: the keys of the cards the user has hidden. */
private const val PREF_HELP_CARDS_HIDDEN = "help_cards_hidden"

/**
 * The cards in the user's order. Cards that are not in the stored order (added by a later
 * version of the app) are put at their default place, so they are not lost at the end.
 */
fun Context.helpCardOrder(): List<HelpCard> {
    val stored = getSharedPref().getString(PREF_HELP_CARD_ORDER, null)
        ?.split(',')?.mapNotNull { HelpCard.fromKey(it) }?.distinct().orEmpty()
    val order = stored.toMutableList()
    for (card in HelpCard.entries) {
        if (card in order) continue
        // Insert after the card that comes before it by default (or at the start).
        val before = HelpCard.entries.take(card.ordinal).lastOrNull { it in order }
        order.add(if (before == null) 0 else order.indexOf(before) + 1, card)
    }
    return order
}

/** The cards the user has hidden. */
fun Context.hiddenHelpCards(): Set<HelpCard> =
    getSharedPref().getStringSet(PREF_HELP_CARDS_HIDDEN, null).orEmpty().mapNotNull { HelpCard.fromKey(it) }.toSet()

private fun Context.saveHelpCards(order: List<HelpCard>, hidden: Set<HelpCard>) {
    getSharedPref().edit {
        putString(PREF_HELP_CARD_ORDER, order.joinToString(",") { it.key })
        putStringSet(PREF_HELP_CARDS_HIDDEN, hidden.map { it.key }.toSet())
    }
}

/** How much of the screen's height the list in the dialog below may take. */
private const val ARRANGE_LIST_SHARE = 0.42f

/**
 * Dialog to reorder (drag the handle) and show / hide the cards of Help now. [onSaved] runs after
 * "Save" or "Reset", so the screen can sort its cards again.
 */
@SuppressLint("ClickableViewAccessibility", "NotifyDataSetChanged")
fun Context.showArrangeHelpCardsDialog(onSaved: () -> Unit) {
    val order = helpCardOrder().toMutableList()
    val hidden = hiddenHelpCards().toMutableSet()
    // Limited height: with a longer list Android would cut the three buttons below it instead.
    val maxHeight = (resources.displayMetrics.heightPixels * ARRANGE_LIST_SHARE).toInt()
    val list = object : RecyclerView(this) {
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val limit = if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) maxHeight
                else minOf(maxHeight, MeasureSpec.getSize(heightSpec))
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST))
        }
    }.apply {
        layoutManager = LinearLayoutManager(this@showArrangeHelpCardsDialog)
        setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, 0)
    }
    lateinit var touchHelper: ItemTouchHelper

    class Holder(val b: ListItemArrangeCardBinding) : RecyclerView.ViewHolder(b.root)

    val adapter = object : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = order.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ListItemArrangeCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        fun move(from: Int, to: Int) {
            if (to !in order.indices) return
            order.add(to, order.removeAt(from))
            notifyItemMoved(from, to)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val card = order[position]
            holder.b.arrangeTitle.setText(card.title)
            holder.b.arrangeVisible.setOnCheckedChangeListener(null)
            holder.b.arrangeVisible.isChecked = card !in hidden
            holder.b.arrangeVisible.contentDescription = getString(R.string.help_arrange_show, getString(card.title))
            holder.b.arrangeVisible.setOnCheckedChangeListener { _, checked ->
                if (checked) hidden.remove(card) else hidden.add(card)
            }
            // Dragging starts at the handle, so the list can still be scrolled.
            holder.b.arrangeHandle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) touchHelper.startDrag(holder)
                false
            }
            // Screen readers can not drag: they get "Move up" / "Move down" actions instead.
            val row = holder.b.root
            ViewCompat.removeAccessibilityAction(row, R.id.accessibility_action_move_up)
            ViewCompat.removeAccessibilityAction(row, R.id.accessibility_action_move_down)
            ViewCompat.replaceAccessibilityAction(
                row, AccessibilityNodeInfoCompat.AccessibilityActionCompat(R.id.accessibility_action_move_up, getString(R.string.move_up)),
                getString(R.string.move_up)
            ) { _, _ -> holder.adapterPosition.let { if (it > 0) move(it, it - 1) }; true }
            ViewCompat.replaceAccessibilityAction(
                row, AccessibilityNodeInfoCompat.AccessibilityActionCompat(R.id.accessibility_action_move_down, getString(R.string.move_down)),
                getString(R.string.move_down)
            ) { _, _ -> holder.adapterPosition.let { if (it in 0 until order.size - 1) move(it, it + 1) }; true }
        }
    }
    touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun isLongPressDragEnabled() = true
        override fun onMove(rv: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder): Boolean {
            adapter.move(from.adapterPosition, to.adapterPosition)
            return true
        }
        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
    })
    list.adapter = adapter
    touchHelper.attachToRecyclerView(list)

    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.help_arrange_cards)
        .setMessage(R.string.help_arrange_hint)
        .setView(list)
        .setPositiveButton(R.string.save) { _, _ ->
            saveHelpCards(order, hidden)
            onSaved()
        }
        .setNeutralButton(R.string.reset_to_standard) { _, _ ->
            saveHelpCards(HelpCard.entries, emptySet())
            onSaved()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}
