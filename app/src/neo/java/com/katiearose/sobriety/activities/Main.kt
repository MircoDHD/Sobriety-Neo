package com.katiearose.sobriety.activities

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.SystemClock
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.katiearose.sobriety.R
import com.katiearose.sobriety.TrackerCardAdapter
import com.katiearose.sobriety.databinding.ActivityMainBinding
import com.katiearose.sobriety.fragments.CheckInFragment
import com.katiearose.sobriety.fragments.CountersFragment
import com.katiearose.sobriety.fragments.CravingsFragment
import com.katiearose.sobriety.fragments.HelpNowFragment
import com.katiearose.sobriety.fragments.SectionPage
import com.katiearose.sobriety.fragments.StatisticsFragment
import com.katiearose.sobriety.notifications.CheckInReminder
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.CardButtons
import com.katiearose.sobriety.shared.DisplaySettings
import com.katiearose.sobriety.utils.DefaultMilestones
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.TabStore
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.animationsEnabled
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.cancelItemAnimations
import com.katiearose.sobriety.utils.dismissOrphanedMomentPickers
import com.katiearose.sobriety.utils.hapticTick
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.popItemIcon
import com.katiearose.sobriety.utils.sectionPageTransformer
import com.katiearose.sobriety.utils.shouldShowTutorialOnStart
import com.katiearose.sobriety.utils.showConfirmDialog
import com.katiearose.sobriety.utils.showDisplayOptionsDialog
import com.katiearose.sobriety.utils.showInfo
import com.katiearose.sobriety.utils.showNoteAfterRelapseIfEnabled
import com.katiearose.sobriety.utils.showRelapseSheet
import com.katiearose.sobriety.utils.write
import com.katiearose.sobriety.views.SlidingNavIndicator

/**
 * Main screen of the NEW user interface (flavor "neo"). The classic main screen is in
 * src/classic/.../activities/Main.kt; both share everything in src/main.
 *
 * Layout: sections that are switched by swiping left / right or with the symbols at the bottom
 * (see [Section]): the tracker cards ([CountersFragment]), the daily check-in, "Help now", the
 * craving log and the progress (statistics and badges). Sections of features the user turned off
 * (Settings → Features) are left out; the counters are always there.
 *
 * This activity owns the actions of the tracker cards ([TrackerCardAdapter.Actions]) and the top
 * bar. The counters section runs the one-second timer, only while it is visible. Nothing runs in
 * the background.
 */
class Main : AppCompatActivity(), TrackerCardAdapter.Actions {

    companion object {
        const val EXTRA_NAMES = "com.katiearose.sobriety.EXTRA_NAMES"
        // Position of the tracker in [addictions]; detail screens use it to find the tracker.
        const val EXTRA_ADDICTION_POSITION = "com.katiearose.sobriety.EXTRA_ADDICTION_POSITION"
        /** Saved [Section.name] so rotation restores the exact section even if feature toggles changed. */
        private const val STATE_CURRENT_SECTION = "state_current_section"

        /** All trackers. The list lives in [Trackers] and is shared with every screen. */
        val addictions: ArrayList<Addiction> get() = Trackers.addictions
    }

    /**
     * The sections of the main screen, in their order.
     *
     * @property title name in the bottom bar and the top bar
     * @property icon symbol in the bottom bar
     * @property info explanation behind the (i) in the top bar while the section is shown
     * @property feature the feature group that must be on for the section to be shown (null = always)
     */
    enum class Section(
        @StringRes val title: Int,
        @DrawableRes val icon: Int,
        @StringRes val info: Int,
        val feature: Feature?
    ) {
        COUNTERS(R.string.section_counters, R.drawable.hourglass_bottom, R.string.info_main_neo, null),
        CHECK_IN(R.string.section_check_in, R.drawable.mood_24px, R.string.info_section_check_in, Feature.CHECK_IN),
        HELP(R.string.section_help, R.drawable.favorite_24px, R.string.info_help_now, Feature.HELP_NOW),
        CRAVINGS(R.string.section_cravings, R.drawable.waves_24px, R.string.info_cravings, Feature.CRAVINGS),
        PROGRESS(R.string.section_progress, R.drawable.bar_chart_24px, R.string.info_section_progress, Feature.STATISTICS);

        /** A new fragment for this section. */
        fun createFragment(): Fragment = when (this) {
            COUNTERS -> CountersFragment()
            CHECK_IN -> CheckInFragment()
            HELP -> HelpNowFragment.newInstance()
            CRAVINGS -> CravingsFragment.newInstance()
            PROGRESS -> StatisticsFragment.newInstance(showBadges = true)
        }
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var cacheHandler: CacheHandler
    private val sectionsAdapter by lazy { SectionsAdapter() }

    /** The sections shown at the moment (features may be turned off). */
    private var sections: List<Section> = listOf(Section.COUNTERS)

    /** True while [buildBottomNav] sets the initial selection, so the icon does not pop on launch. */
    private var buildingBottomNav = false

    /** The highlight that glides between the items of the bottom bar (see [SlidingNavIndicator]). */
    private lateinit var navIndicator: SlidingNavIndicator

    /**
     * True while a finger drags the pages (and while they settle after it): the highlight then
     * follows the pager position exactly. A tap on the bottom bar instead lets the highlight
     * glide on its own, because the pager's own scroll jumps over far-away pages.
     */
    private var navFollowsPager = false

    // Diagnostics (see DiagnosticsLog)
    private var createdAt = 0L
    private var startLogged = false

    /** Result of the "create" screen: adds the new tracker (with the default milestones). */
    private val addNewAddiction =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) {
                val data = it.data?.extras ?: return@registerForActivityResult
                val name = data.getString("name") ?: return@registerForActivityResult
                val addiction = Addiction.newInstance(
                    name,
                    data.getLong("instant"),
                    Addiction.Priority.values()[data.getInt("priority")]
                )
                DefaultMilestones.applyIfEnabled(this, addiction)
                addictions.add(addiction)
                Trackers.sortByPriority()
                cacheHandler.write()
                refreshAll()
            }
        }

    /** Result of the settings screen: after an import the data has to be saved. */
    private val goToSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK && it.data?.getBooleanExtra("import", false) == true) {
            Trackers.migrate(this, addictions)
            Trackers.sortByPriority()
            cacheHandler.write()
        }
        refreshAll()
    }

    // Theme settings are applied by recreating the screen.
    private val themeSettingListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "material_you" || key == "amoled_black") recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        PreferenceManager.setDefaultValues(this, R.xml.root_preferences, false)
        val preferences = PreferenceManager.getDefaultSharedPreferences(this)
        preferences.registerOnSharedPreferenceChangeListener(themeSettingListener)
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Pickers of the relapse sheet that survived a rotation have lost their callback.
        dismissOrphanedMomentPickers()
        // First start: show the tutorials once (they can be skipped right away and are
        // available again in the settings). Not again after a rotation.
        if (savedInstanceState == null && shouldShowTutorialOnStart()) {
            startActivity(Intent(this, Tutorial::class.java).putExtra(Tutorial.EXTRA_FIRST_START, true))
        }
        cacheHandler = CacheHandler(this)

        createdAt = SystemClock.elapsedRealtime()
        if (Trackers.ensureLoaded(this)) cacheHandler.write()
        activateDueAndSave()

        sections = enabledSections()
        binding.pager.adapter = sectionsAdapter
        // Restore the active section by enum name before building the bottom bar so the right
        // page, highlight and title appear immediately after a rotation without flashing "Counters".
        savedInstanceState?.getString(STATE_CURRENT_SECTION)
            ?.let { savedName -> sections.indexOfFirst { it.name == savedName } }
            ?.takeIf { it >= 0 }
            ?.let { binding.pager.setCurrentItem(it, false) }
        // Keep the neighbouring sections ready, so swiping to them never shows an empty page.
        binding.pager.offscreenPageLimit = 1
        binding.pager.setPageTransformer(sectionPageTransformer())
        // The pager may apply the transformer once before its first layout, with a wrong position,
        // which left the first section faint. Apply it again once the pages are laid out.
        binding.pager.post { binding.pager.requestTransform() }
        navIndicator = SlidingNavIndicator(binding.bottomNav)
        navIndicator.jumpTo(binding.pager.currentItem.toFloat())
        binding.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val section = sections.getOrNull(position) ?: return
                if (binding.bottomNav.selectedItemId != section.ordinal) binding.bottomNav.selectedItemId = section.ordinal
                showSectionTitle(section)
            }

            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                // The highlight follows the finger between two items.
                if (navFollowsPager) navIndicator.jumpTo(position + positionOffset)
            }

            override fun onPageScrollStateChanged(state: Int) {
                when (state) {
                    ViewPager2.SCROLL_STATE_DRAGGING -> {
                        // The finger takes over, also in the middle of a glide.
                        navFollowsPager = true
                        navIndicator.cancel()
                    }
                    ViewPager2.SCROLL_STATE_IDLE -> {
                        navFollowsPager = false
                        // Make sure it rests exactly on the shown section (not after a tap's glide,
                        // which ends there by itself).
                        if (!navIndicator.isAnimating) navIndicator.jumpTo(binding.pager.currentItem.toFloat())
                    }
                    // Settling after a drag: keep following; after a tap the glide runs on its own.
                    ViewPager2.SCROLL_STATE_SETTLING -> Unit
                }
            }
        })
        binding.bottomNav.setOnItemSelectedListener { item ->
            val index = sections.indexOfFirst { it.ordinal == item.itemId }
            if (index >= 0) {
                if (binding.pager.currentItem != index) binding.pager.setCurrentItem(index, animationsEnabled())
                if (!buildingBottomNav && binding.bottomNav.isLaidOut) {
                    binding.bottomNav.hapticTick()
                    binding.bottomNav.popItemIcon(index)
                    // A swipe already moves the highlight with the finger; a tap lets it glide.
                    if (!navFollowsPager) navIndicator.animateTo(index)
                } else {
                    navIndicator.jumpTo(index.toFloat())
                }
            }
            index >= 0
        }
        buildBottomNav()

        // Opened from the daily check-in reminder: show the check-in section. Not again after a
        // rotation or a restart from the recent apps (Android repeats the old intent then).
        if (savedInstanceState == null && intent.getBooleanExtra(CheckInReminder.EXTRA_CHECK_IN, false) &&
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            showSection(Section.CHECK_IN)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::binding.isInitialized) {
            sections.getOrNull(binding.pager.currentItem)?.let {
                outState.putString(STATE_CURRENT_SECTION, it.name)
            }
        }
    }

    /**
     * ViewPager2 restores its own page by position after onCreate. If sections were turned on or
     * off while this screen was gone (Settings → Features, then Android ended the app in the
     * background), that position belongs to another section; the saved section name wins.
     */
    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        if (!::binding.isInitialized) return
        savedInstanceState.getString(STATE_CURRENT_SECTION)
            ?.let { savedName -> sections.indexOfFirst { it.name == savedName } }
            ?.takeIf { it >= 0 && it != binding.pager.currentItem }
            ?.let { binding.pager.setCurrentItem(it, false) }
    }

    override fun onDestroy() {
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(themeSettingListener)
        super.onDestroy()
    }

    // ---------------------------------------------------------------------------------------
    // Sections
    // ---------------------------------------------------------------------------------------

    /**
     * The sections whose feature is on, in their order. "Progress" stays while statistics OR
     * badges are on, "Check-in" while the check-in OR healthy habits are on (they show whichever
     * of the two is on).
     */
    private fun enabledSections(): List<Section> = Section.values().filter {
        when {
            it == Section.PROGRESS -> isFeatureOn(Feature.STATISTICS) || isFeatureOn(Feature.BADGES)
            it == Section.CHECK_IN -> isFeatureOn(Feature.CHECK_IN) || isFeatureOn(Feature.HABITS)
            it.feature == null -> true
            else -> isFeatureOn(it.feature)
        }
    }

    /** Fills the bottom bar with the shown sections; hidden when only the counters are left. */
    private fun buildBottomNav() {
        binding.bottomNav.cancelItemAnimations()
        buildingBottomNav = true
        try {
            val menu = binding.bottomNav.menu
            menu.clear()
            sections.forEach { menu.add(Menu.NONE, it.ordinal, Menu.NONE, it.title).setIcon(it.icon) }
            binding.bottomNav.visibility = if (sections.size > 1) android.view.View.VISIBLE else android.view.View.GONE
            sections.getOrNull(binding.pager.currentItem)?.let {
                binding.bottomNav.selectedItemId = it.ordinal
                showSectionTitle(it)
            }
        } finally {
            buildingBottomNav = false
        }
    }

    /** Switches to [section] if it is shown. */
    private fun showSection(section: Section) {
        val index = sections.indexOf(section)
        if (index >= 0) binding.pager.setCurrentItem(index, false)
    }

    private fun showSectionTitle(section: Section) {
        title = if (section == Section.COUNTERS) getString(R.string.app_name) else getString(section.title)
        invalidateOptionsMenu()
    }

    /**
     * Rebuilds the sections when feature switches changed (keeps the current section if it is
     * still there) and redraws the counters.
     */
    private fun updateSections() {
        val newSections = enabledSections()
        if (newSections == sections) return
        val current = sections.getOrNull(binding.pager.currentItem)
        sections = newSections
        sectionsAdapter.notifyDataSetChanged()
        val index = sections.indexOf(current).coerceAtLeast(0)
        binding.pager.setCurrentItem(index, false)
        buildBottomNav()
    }

    /**
     * The pages of the pager. Each section keeps its id ([Section.ordinal]) when others are
     * added or removed, so the pager keeps the right fragment for it.
     */
    private inner class SectionsAdapter : FragmentStateAdapter(this) {
        override fun getItemCount() = sections.size
        override fun createFragment(position: Int) = sections[position].createFragment()
        override fun getItemId(position: Int) = sections[position].ordinal.toLong()
        override fun containsItem(itemId: Long) = sections.any { it.ordinal.toLong() == itemId }
    }

    /** Redraws every section that exists (data, filters or sort order changed). */
    private fun refreshAll() {
        supportFragmentManager.fragments.filterIsInstance<SectionPage>().forEach { it.refreshContent() }
    }

    /** Starts waiting trackers whose start time has passed and saves. @return true if one changed */
    fun activateDueAndSave(): Boolean {
        val now = System.currentTimeMillis()
        var changed = false
        for (addiction in addictions) if (addiction.activateIfDue(now)) changed = true
        if (changed) cacheHandler.write()
        return changed
    }

    /** Opens the screen to add a tracker (the "+" button of the counters section). */
    fun addTracker() {
        addNewAddiction.launch(
            Intent(this, Create::class.java)
                .putStringArrayListExtra(EXTRA_NAMES, addictions.mapTo(arrayListOf()) { it.name })
        )
    }

    // ---------------------------------------------------------------------------------------
    // Card actions (TrackerCardAdapter.Actions)
    // ---------------------------------------------------------------------------------------

    // By identity: two entries could have equal content (data class equality).
    private fun positionOf(addiction: Addiction) = addictions.indexOfFirst { it === addiction }

    private fun notTrackedYet(addiction: Addiction) =
        Snackbar.make(binding.root, getString(R.string.not_tracked_yet, addiction.name), Snackbar.LENGTH_SHORT).show()

    private fun openScreen(cls: Class<*>, addiction: Addiction) =
        startActivity(Intent(this, cls).putExtra(EXTRA_ADDICTION_POSITION, positionOf(addiction)))

    override fun open(addiction: Addiction) {
        if (addiction.status == Addiction.Status.Future) notTrackedYet(addiction)
        else openScreen(Summary::class.java, addiction)
    }

    override fun timeline(addiction: Addiction) {
        if (addiction.status == Addiction.Status.Future) notTrackedYet(addiction)
        else openScreen(Timeline::class.java, addiction)
    }

    override fun notes(addiction: Addiction) = openScreen(DailyNotes::class.java, addiction)
    override fun savings(addiction: Addiction) = openScreen(Savings::class.java, addiction)
    override fun milestones(addiction: Addiction) = openScreen(Milestones::class.java, addiction)

    override fun relapse(addiction: Addiction) {
        when (addiction.status) {
            Addiction.Status.Ongoing -> showRelapseSheet(addiction) { refreshAll() }
            Addiction.Status.Stopped, Addiction.Status.Future ->
                showConfirmDialog(getString(R.string.track_now), getString(R.string.start_tracking_now, addiction.name)) {
                    addiction.relapse()
                    cacheHandler.write()
                    refreshAll()
                }
        }
    }

    override fun stop(addiction: Addiction) {
        when (addiction.status) {
            Addiction.Status.Ongoing ->
                showConfirmDialog(getString(R.string.stop), getString(R.string.stop_confirm, addiction.name)) {
                    addiction.stopAbstaining()
                    cacheHandler.write()
                    refreshAll()
                    showNoteAfterRelapseIfEnabled(addiction)
                }
            Addiction.Status.Stopped ->
                Snackbar.make(binding.root, getString(R.string.already_stopped, addiction.name), Snackbar.LENGTH_SHORT).show()
            Addiction.Status.Future -> notTrackedYet(addiction)
        }
    }

    override fun delete(addiction: Addiction) {
        showConfirmDialog(getString(R.string.delete), getString(R.string.delete_confirm, addiction.name)) {
            if (addictions.remove(addiction)) {
                TabStore.forget(this, addiction.name)
                HabitStore.forgetEntry(this, addiction.name)
                cacheHandler.write()
                refreshAll()
            }
        }
    }

    override fun priority(addiction: Addiction) {
        var choice = addiction.priority.ordinal
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.edit_priority)
            .setSingleChoiceItems(R.array.priorities, choice) { _, which -> choice = which }
            .setPositiveButton(R.string.edit) { _, _ ->
                addiction.priority = Addiction.Priority.values()[choice]
                Trackers.sortByPriority()
                cacheHandler.write()
                refreshAll()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /**
     * Display options of one tracker. On top of the options of both UIs (counter / countdown,
     * precision) the new UI adds: the quick-access action on the card, which actions the "More"
     * menu shows, and to which of the user's tabs the tracker is added by hand.
     */
    override fun options(addiction: Addiction) {
        showDisplayOptionsDialog(addiction, addExtras = { container, current ->
            fun header(text: Int) = TextView(this).apply {
                setText(text)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(0, dp(16), 0, dp(4))
            }.also { container.addView(it) }

            fun offered(key: String) = TrackerCardAdapter.featureOf(key)?.let { isFeatureOn(it) } ?: true

            // Quick access: one action as a chip on the card, or none.
            header(R.string.quick_access)
            val quickKeys = listOf<String?>(null) + CardButtons.QUICK.filter { offered(it) }
            val quickGroup = RadioGroup(this)
            container.addView(quickGroup, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            val quickButtons = quickKeys.map { key ->
                RadioButton(this).apply {
                    id = View.generateViewId()
                    setText(if (key == null) R.string.quick_access_none else TrackerCardAdapter.labelOf(key))
                    quickGroup.addView(this, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }
            }
            // A choice whose feature group is off now shows as "None" but is kept unless changed.
            val quickIndex = quickKeys.indexOf(current.quickAction).takeIf { it >= 0 } ?: 0
            quickGroup.check(quickButtons[quickIndex].id)

            // Entries of the "More" menu
            header(R.string.visible_buttons)
            // Buttons of turned-off feature groups are not offered (they stay hidden anyway).
            val buttonBoxes = CardButtons.ALL.filter { offered(it) }.associateWith { key ->
                CheckBox(this).apply {
                    setText(TrackerCardAdapter.labelOf(key))
                    isChecked = key !in current.hiddenButtons
                    container.addView(this, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }
            }

            // Tabs (added by hand); tabs whose rule already matches are shown as checked + locked.
            val tabs = TabStore.load(this)
            val tabBoxes = if (tabs.isEmpty()) emptyMap() else {
                header(R.string.tabs_for_tracker)
                tabs.associateWith { tab ->
                    CheckBox(this).apply {
                        text = tab.name
                        isChecked = tab.contains(addiction)
                        isEnabled = !tab.rule.matches(addiction)
                        container.addView(this, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    }
                }
            }

            // Applied when "Save" is pressed.
            val applyChanges: (DisplaySettings) -> DisplaySettings = { settings ->
                if (tabBoxes.isNotEmpty()) {
                    for ((tab, box) in tabBoxes) {
                        if (!box.isEnabled) continue
                        if (box.isChecked) tab.members.add(addiction.name) else tab.members.remove(addiction.name)
                    }
                    TabStore.save(this, tabs)
                }
                val chosen = quickButtons.indexOfFirst { it.id == quickGroup.checkedRadioButtonId }
                val quick = if (chosen == quickIndex) current.quickAction else quickKeys.getOrNull(chosen)
                // Keep the hidden state of buttons that were not offered.
                settings.copy(
                    hiddenButtons = current.hiddenButtons.filter { it !in buttonBoxes.keys }.toSet() +
                        buttonBoxes.filterValues { !it.isChecked }.keys,
                    quickAction = quick
                )
            }
            applyChanges
        }) {
            cacheHandler.write()
            refreshAll()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------------------------------
    // Lifecycle and menu
    // ---------------------------------------------------------------------------------------

    override fun onPause() {
        binding.bottomNav.cancelItemAnimations()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        // Feature switches may have been changed in the settings.
        updateSections()
        binding.pager.post { binding.pager.requestTransform() }
        // After a rotation the pager restores its page without calling onPageSelected: bring the
        // bottom bar and the title in line with the page that is shown.
        sections.getOrNull(binding.pager.currentItem)?.let { section ->
            buildingBottomNav = true
            try {
                if (binding.bottomNav.selectedItemId != section.ordinal) binding.bottomNav.selectedItemId = section.ordinal
            } finally {
                buildingBottomNav = false
            }
            showSectionTitle(section)
        }
        // Same for the highlight in the bottom bar (unless it is gliding there right now).
        if (!navIndicator.isAnimating && !navFollowsPager) navIndicator.jumpTo(binding.pager.currentItem.toFloat())
        invalidateOptionsMenu()
        if (!startLogged) {
            startLogged = true
            DiagnosticsLog.event("app_start", "ms" to (SystemClock.elapsedRealtime() - createdAt), "trackers" to addictions.size)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    /** "Manage filters" only belongs to the counters section. */
    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.manage_tabs)?.isVisible = sections.getOrNull(binding.pager.currentItem) == Section.COUNTERS
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val section = sections.getOrNull(binding.pager.currentItem) ?: Section.COUNTERS
        when (item.itemId) {
            R.id.info -> showInfo(if (section == Section.COUNTERS) R.string.app_name else section.title, section.info)
            R.id.manage_tabs -> startActivity(Intent(this, Tabs::class.java))
            R.id.go_to_settings -> goToSettings.launch(Intent(this, Settings::class.java))
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }
}
