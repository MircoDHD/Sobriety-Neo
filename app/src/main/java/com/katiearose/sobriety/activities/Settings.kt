package com.katiearose.sobriety.activities

import android.graphics.Typeface
import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.ScreenShareProtection
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textfield.TextInputEditText
import androidx.appcompat.app.AlertDialog
import android.widget.TextView
import android.widget.LinearLayout
import android.view.WindowManager
import android.view.View
import android.text.InputFilter
import com.katiearose.sobriety.notifications.CheckInReminder
import com.katiearose.sobriety.notifications.WaitTimerNotification
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.PREF_BREATH_VIBRATION
import com.katiearose.sobriety.widget.StreakWidget
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.notifications.MilestoneNotifier
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.*
import com.katiearose.sobriety.BuildConfig
import com.katiearose.sobriety.R
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.utils.MAX_AVERAGE_ATTEMPTS_WINDOW
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.animationsEnabled
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.DefaultMilestones
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.milestoneText
import com.katiearose.sobriety.utils.showInfoHtml
import com.katiearose.sobriety.databinding.DialogAddMilestoneBinding
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.showInfo
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter

/**
 * Settings screen. The list of settings itself is declared in `res/xml/root_preferences.xml`;
 * this class only adds the behavior that XML can not express (theme switching, data export and
 * import, input checks).
 */
class Settings : AppCompatActivity(), PreferenceFragmentCompat.OnPreferenceStartScreenCallback {

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.settings_activity)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings, SettingsFragment())
                .commit()
        }
        // The title follows the page: "Settings" on the main page, the group name on a sub page
        // (also after going back and after a rotation).
        supportFragmentManager.addOnBackStackChangedListener { showPageTitle() }
        showPageTitle()
    }

    private fun showPageTitle() {
        val top = supportFragmentManager.backStackEntryCount
        title = if (top == 0) getString(R.string.settings)
            else supportFragmentManager.getBackStackEntryAt(top - 1).breadCrumbTitle ?: getString(R.string.settings)
    }

    /**
     * Sobriety Neo: a group of the main page was tapped. Its settings open as their own page
     * (same fragment class with the group as root), sliding in from the side; Back returns.
     */
    override fun onPreferenceStartScreen(caller: PreferenceFragmentCompat, pref: PreferenceScreen): Boolean {
        // Groups are only one level deep: a second tap during the slide (or a tap while the
        // screen is being saved) must not push another page.
        if (supportFragmentManager.isStateSaved || supportFragmentManager.backStackEntryCount > 0) return true
        val page = SettingsFragment().apply {
            arguments = Bundle().apply { putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, pref.key) }
        }
        val transaction = supportFragmentManager.beginTransaction()
        if (animationsEnabled()) transaction.setCustomAnimations(
            R.anim.page_push_enter, R.anim.page_push_exit, R.anim.page_pop_enter, R.anim.page_pop_exit
        )
        transaction.replace(R.id.settings, page, pref.key)
            .setBreadCrumbTitle(pref.title)
            .addToBackStack(pref.key)
            .commit()
        return true
    }

    // "i" button in the top bar (Sobriety Neo), see utils/InfoUtils.kt.
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean =
        if (item.itemId == R.id.info) {
            // The settings explanation is formatted (bold names), so it is HTML.
            showInfoHtml(R.string.settings, R.string.info_settings_html)
            true
        } else super.onOptionsItemSelected(item)

    class SettingsFragment : PreferenceFragmentCompat() {

        companion object {
            // Fixed date used to show what each date format looks like in the format list.
            private val sampleDate = LocalDate.of(2023, Month.JANUARY, 1)
        }

        private lateinit var cacheHandler: CacheHandler

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            // Opaque page, so the pages do not shine through each other while sliding.
            val background = android.util.TypedValue()
            if (requireContext().theme.resolveAttribute(android.R.attr.colorBackground, background, true)) {
                view.setBackgroundColor(background.data)
            }
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            // rootKey: null for the main page, or the key of a group page (Sobriety Neo). Each page
            // only contains its own settings, so every lookup below may find nothing.
            setPreferencesFromResource(R.xml.root_preferences, rootKey)
            cacheHandler = CacheHandler(requireContext())
            findPreference<ListPreference>("theme")?.let { themePref ->
                // Android 9 and older have no system-wide dark mode, so they get a shorter list.
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                    themePref.setEntries(R.array.theme_entries_p)
                    themePref.setEntryValues(R.array.theme_entry_values_p)
                }
                themePref.setOnPreferenceChangeListener { _, _ ->
                    requireActivity().recreate()
                    true
                }
            }
            findPreference<SwitchPreferenceCompat>("material_you")?.setOnPreferenceChangeListener { _, _ ->
                requireActivity().recreate()
                true
            }
            findPreference<ListPreference>("date_format")?.let { dateFormatPref ->
                // Show an example date next to each pattern so people do not have to read "MMMM dd uuuu".
                dateFormatPref.entries = dateFormatPref.entryValues.map {
                    DateTimeFormatter.ofPattern(it.toString()).format(sampleDate)
                }.toTypedArray()
            }

            findPreference<EditTextPreference>("average_attempts_window")?.let { setUpAttemptsWindow(it) }

            // Export: the system file picker asks where to save, then everything is written there.
            val getExport = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
                if (uri != null) {
                    cacheHandler.exportData(Main.addictions, uri)
                }
            }
            findPreference<Preference>("data_export")?.setOnPreferenceClickListener {
                getExport.launch("sobriety_data.json")
                true
            }

            // Import: the file is added to the existing data (nothing is replaced). On success
            // the screen closes and tells the main screen to sort and save the new list.
            val getImport = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                if (uri != null) {
                    val success = cacheHandler.importData(uri) { imported -> addImported(imported) }
                    if (success) {
                        val intent = Intent()
                            .putExtra("import", true)
                        requireActivity().setResult(Activity.RESULT_OK, intent)
                        requireActivity().finish()
                    }
                }
            }
            findPreference<Preference>("data_import")?.setOnPreferenceClickListener {
                getImport.launch(arrayOf<String>("application/json"))
                true
            }

            setUpAppLock()
            setUpScreenShareProtection()
            setUpNotifications()
            setUpCheckInReminder()
            setUpHelpNowPreferences()
            setUpFeatures()
            setUpDiagnostics()
            setUpDefaultMilestones()
            setUpNewUiPreferences()

            // Sobriety Neo: the tutorials can be opened again at any time.
            findPreference<Preference>("open_tutorials")?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), Tutorial::class.java))
                true
            }

            findPreference<Preference>("pref_app_version")?.summary = BuildConfig.VERSION_NAME

            findPreference<Preference>("pref_app_issue_tracker")?.setOnPreferenceClickListener {
                val i = Intent(Intent.ACTION_VIEW)
                i.data = Uri.parse(requireContext().getString(R.string.app_issue_url))
                startActivity(i)
                true
            }
        }

        /** Number of attempts for the average: a whole number only (see the check below). */
        private fun setUpAttemptsWindow(averageAttemptsWindow: EditTextPreference) {
            averageAttemptsWindow.setOnBindEditTextListener { editText ->
                editText.inputType = InputType.TYPE_CLASS_NUMBER
            }
            // Only accept a whole number from 0 to MAX_AVERAGE_ATTEMPTS_WINDOW. An empty field
            // used to be saved and then crashed the app on every start.
            averageAttemptsWindow.setOnPreferenceChangeListener { _, newValue ->
                val number = newValue.toString().trim().toIntOrNull()
                val valid = number != null && number in 0..MAX_AVERAGE_ATTEMPTS_WINDOW
                if (!valid) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.error_invalid_attempts_window, MAX_AVERAGE_ATTEMPTS_WINDOW),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                valid // returning false means "do not save this value"
            }
        }

        /**
         * Sobriety Neo: settings that only exist in the new UI (true black theme, tabs, order of
         * the cards). They are removed in the classic variant.
         */
        private fun setUpNewUiPreferences() {
            val amoled = findPreference<SwitchPreferenceCompat>("amoled_black")
            if (!BuildConfig.NEW_UI) {
                amoled?.let { it.parent?.removePreference(it) }
                findPreference<PreferenceCategory>("category_layout")?.let { it.parent?.removePreference(it) }
                return
            }
            amoled?.setOnPreferenceChangeListener { _, _ ->
                requireActivity().recreate()
                true
            }
            findPreference<Preference>("manage_tabs")?.setOnPreferenceClickListener {
                // The tabs screen only exists in the new UI, so it is opened by its name.
                startActivity(Intent().setClassName(requireContext(), "com.katiearose.sobriety.activities.Tabs"))
                true
            }
        }

        /**
         * Sobriety Neo: default milestones for new entries (see [DefaultMilestones]).
         *  - "Edit default milestones": uncheck to remove, "Add" for a new one, "Reset" for the
         *    standard list (1 day ... 5 years).
         *  - "Add to existing entries": adds the list to every entry that does not have them yet.
         */
        private fun setUpDefaultMilestones() {
            val editPref = findPreference<Preference>("edit_default_milestones")
            fun updateSummary() {
                editPref?.summary = DefaultMilestones.get(requireContext())
                    .joinToString(", ") { requireContext().milestoneText(it) }
            }
            updateSummary()
            editPref?.setOnPreferenceClickListener {
                showEditDefaultMilestonesDialog { updateSummary() }
                true
            }
            findPreference<Preference>("apply_default_milestones")?.setOnPreferenceClickListener {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.apply_default_milestones)
                    .setMessage(R.string.apply_default_milestones_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        Trackers.ensureLoaded(requireContext())
                        val list = DefaultMilestones.get(requireContext())
                        var changed = 0
                        Main.addictions.forEach { if (DefaultMilestones.addTo(it, list)) changed++ }
                        if (changed > 0) cacheHandler.writeCache(Main.addictions)
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.apply_default_milestones_done, changed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .show()
                true
            }
        }

        private fun showEditDefaultMilestonesDialog(onChanged: () -> Unit) {
            val context = requireContext()
            val list = DefaultMilestones.get(context)
            val checked = BooleanArray(list.size) { true }
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.edit_default_milestones)
                .setMultiChoiceItems(list.map { context.milestoneText(it) }.toTypedArray(), checked) { _, which, isChecked ->
                    checked[which] = isChecked
                }
                .setPositiveButton(R.string.save) { _, _ ->
                    DefaultMilestones.set(context, list.filterIndexed { i, _ -> checked[i] })
                    onChanged()
                }
                .setNeutralButton(R.string.add) { _, _ ->
                    // Keep the current choice, then ask for the new milestone.
                    DefaultMilestones.set(context, list.filterIndexed { i, _ -> checked[i] })
                    showAddDefaultMilestoneDialog(onChanged)
                }
                .setNegativeButton(R.string.reset_to_standard) { _, _ ->
                    DefaultMilestones.reset(context)
                    onChanged()
                }
                .show()
        }

        private fun showAddDefaultMilestoneDialog(onChanged: () -> Unit) {
            val context = requireContext()
            val view = DialogAddMilestoneBinding.inflate(layoutInflater)
            var unitIndex = 1 // days
            view.unitInput.setText(resources.getStringArray(R.array.time_units)[unitIndex], false)
            view.unitInput.setOnItemClickListener { _, _, position, _ -> unitIndex = position }
            val dialog = MaterialAlertDialogBuilder(context)
                .setTitle(R.string.add)
                .setView(view.root)
                .create()
            view.btnSaveMilestone.setOnClickListener {
                val number = view.milestoneNumberInput.text.toString().toIntOrNull()
                if (number == null || number <= 0 || number > 9999) {
                    view.milestoneNumberInputLayout.error = getString(R.string.error_amount_too_large, 9999)
                    return@setOnClickListener
                }
                DefaultMilestones.set(
                    context,
                    DefaultMilestones.get(context) + (number to DefaultMilestones.UNITS[unitIndex].second)
                )
                onChanged()
                dialog.dismiss()
            }
            dialog.show()
        }

        /**
         * Sobriety Neo: the app lock section (see [AppLock]). Turning it on first asks for a new
         * PIN (twice); the switch only stays on once a PIN is saved. Turning it off deletes the
         * stored PIN hash. The fingerprint switch can only be turned on when the phone has a
         * fingerprint or face unlock set up.
         */
        private fun setUpAppLock() {
            val enabled = findPreference<SwitchPreferenceCompat>(AppLock.PREF_ENABLED) ?: return
            val biometric = findPreference<SwitchPreferenceCompat>(AppLock.PREF_BIOMETRIC)
            val context = requireContext()
            // On but without a stored PIN (e.g. data restored on a new phone): show it as off.
            if (enabled.isChecked && !AppLock.isEnabled(context)) enabled.isChecked = false
            if (!AppLock.canUseBiometric(context)) {
                biometric?.isChecked = false
                biometric?.summary = getString(R.string.app_lock_biometric_unavailable)
                biometric?.isSelectable = false
            }
            enabled.setOnPreferenceChangeListener { _, newValue ->
                if (newValue as Boolean) {
                    askForNewPin {
                        enabled.isChecked = true
                        AppLock.markUnlocked()
                        // This screen was created without FLAG_SECURE; hide it from now on, too.
                        requireActivity().window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE
                        )
                        DiagnosticsLog.event("app_lock", "on" to true)
                    }
                } else {
                    enabled.isChecked = false
                    AppLock.clearPin(context)
                    requireActivity().window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    DiagnosticsLog.event("app_lock", "on" to false)
                }
                false
            }
            findPreference<Preference>("app_lock_change_pin")?.setOnPreferenceClickListener {
                askForNewPin { }
                true
            }
        }

        /**
         * Sobriety Neo: "Hide while sharing the screen" (see [ScreenShareProtection]). Only
         * Android 15 and newer support it, so the switch is hidden on older versions. A change is
         * applied to this screen right away; other screens follow when they come to the front.
         */
        private fun setUpScreenShareProtection() {
            val switch = findPreference<SwitchPreferenceCompat>(ScreenShareProtection.PREF_KEY) ?: return
            if (!ScreenShareProtection.isSupported) {
                switch.parent?.isVisible = false
                return
            }
            switch.setOnPreferenceChangeListener { _, newValue ->
                // The preference is saved after this listener returns; post so apply() reads the new value.
                view?.post { activity?.let { ScreenShareProtection.apply(it) } }
                DiagnosticsLog.event("screen_share_protection", "on" to (newValue as Boolean))
                true
            }
        }

        /** Dialog for a new PIN, entered twice; [onSaved] runs after it was stored. */
        private fun askForNewPin(onSaved: () -> Unit) {
            val context = requireContext()
            fun field(hint: Int): Pair<TextInputLayout, TextInputEditText> {
                val layout = TextInputLayout(context).apply { this.hint = getString(hint) }
                val input = TextInputEditText(layout.context).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                    filters = arrayOf(InputFilter.LengthFilter(AppLock.PIN_MAX))
                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                    // Password input switches to a monospace font; keep the normal one.
                    typeface = Typeface.DEFAULT
                }
                layout.addView(input)
                return layout to input
            }
            val (firstLayout, first) = field(R.string.app_lock_pin)
            val (secondLayout, second) = field(R.string.app_lock_pin_repeat)
            val padding = (20 * resources.displayMetrics.density).toInt()
            val content = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padding, padding / 2, padding, 0)
                addView(TextView(context).apply { setText(R.string.app_lock_set_pin_text) })
                addView(firstLayout)
                addView(secondLayout)
            }
            val dialog = MaterialAlertDialogBuilder(context)
                .setTitle(R.string.app_lock_set_pin_title)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .show()
            AppLock.secureDialog(dialog)
            // Own click handler, so the dialog stays open while the input is wrong.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pin = first.text?.toString().orEmpty()
                firstLayout.error = if (pin.length < AppLock.PIN_MIN || !pin.all { it.isDigit() })
                    getString(R.string.app_lock_pin_too_short) else null
                secondLayout.error = if (second.text?.toString() != pin) getString(R.string.app_lock_pin_mismatch) else null
                if (firstLayout.error == null && secondLayout.error == null) {
                    AppLock.setPin(context, pin)
                    Toast.makeText(context, R.string.app_lock_pin_saved, Toast.LENGTH_SHORT).show()
                    onSaved()
                    dialog.dismiss()
                }
            }
        }

        /**
         * Sobriety Neo: the milestone notifications switch. On Android 13+ the app has to ask for
         * the notification permission first; if the user says no, the switch goes back off and
         * a short message explains why. See [MilestoneNotifier].
         */
        private fun setUpNotifications() {
            val switch = findPreference<SwitchPreferenceCompat>("milestone_notifications") ?: return
            val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) {
                    switch.isChecked = true
                    MilestoneNotifier.onEnabled(requireContext())
                } else {
                    Toast.makeText(requireContext(), R.string.milestone_notifications_denied, Toast.LENGTH_LONG).show()
                }
            }
            // The setting may still be on although the permission was taken away in Android's settings.
            if (switch.isChecked && !MilestoneNotifier.hasPermission(requireContext())) switch.isChecked = false
            // Milestones turned off (Settings → Features): the switch can not be used.
            if (!requireContext().isFeatureOn(Feature.MILESTONES)) {
                switch.isEnabled = false
                switch.summary = getString(R.string.feature_off_hint)
            }
            switch.setOnPreferenceChangeListener { _, newValue ->
                val on = newValue as Boolean
                when {
                    !on -> {
                        // Turned off: the value is stored first, then the alarm is cancelled.
                        switch.isChecked = false
                        MilestoneNotifier.reschedule(requireContext())
                        DiagnosticsLog.event("milestone_notifications", "on" to false)
                        false
                    }
                    MilestoneNotifier.hasPermission(requireContext()) -> {
                        switch.isChecked = true
                        MilestoneNotifier.onEnabled(requireContext())
                        DiagnosticsLog.event("milestone_notifications", "on" to true)
                        false
                    }
                    else -> {
                        // Android 13+: ask first, the result callback turns the switch on.
                        askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        false
                    }
                }
            }
        }

        /**
         * Sobriety Neo: the daily check-in reminder switch and its time. Like the milestone
         * notifications, Android 13+ asks for the notification permission first. See
         * [CheckInReminder].
         */
        /**
         * Sobriety Neo: the feature switches (see [Feature]). They only hide things; the
         * notifications of a group that is turned off stop, and start again when it is turned on.
         */
        private fun setUpFeatures() {
            for (feature in Feature.values()) {
                findPreference<SwitchPreferenceCompat>(feature.prefKey)?.setOnPreferenceChangeListener { pref, newValue ->
                    (pref as SwitchPreferenceCompat).isChecked = newValue as Boolean
                    // The value is stored now, so the notifiers see the new state.
                    val ctx = requireContext()
                    // Milestones turned on again: count from now, so milestones reached while they
                    // were off are not announced late.
                    if (feature == Feature.MILESTONES && newValue && MilestoneNotifier.isEnabled(ctx)) MilestoneNotifier.onEnabled(ctx)
                    else MilestoneNotifier.reschedule(ctx)
                    CheckInReminder.reschedule(ctx)
                    if (feature == Feature.HELP_NOW && !newValue) WaitTimerNotification.cancel(ctx)
                    // Widgets show the next milestone and must follow the switch.
                    StreakWidget.updateAll(ctx)
                    DiagnosticsLog.event("feature", "name" to feature.name, "on" to newValue)
                    false
                }
            }
        }

        /**
         * Sobriety Neo: settings for the Help now wait timer notification and breathing haptics.
         * Never prompts for POST_NOTIFICATIONS (the timer notification silently skips when
         * permission is missing); turning the timer notification off dismisses any active one.
         */
        private fun setUpHelpNowPreferences() {
            val helpNowOn = requireContext().isFeatureOn(Feature.HELP_NOW)
            findPreference<SwitchPreferenceCompat>(WaitTimerNotification.PREF_ENABLED)?.let { switch ->
                if (!helpNowOn) {
                    switch.isEnabled = false
                    switch.summary = getString(R.string.feature_off_hint)
                }
                switch.setOnPreferenceChangeListener { _, newValue ->
                    if (!(newValue as Boolean)) WaitTimerNotification.cancel(requireContext())
                    true
                }
            }
            findPreference<SwitchPreferenceCompat>(PREF_BREATH_VIBRATION)?.let { switch ->
                if (!helpNowOn) {
                    switch.isEnabled = false
                    switch.summary = getString(R.string.feature_off_hint)
                }
            }
        }

        private val TAG_REMINDER_TIME = "check_in_reminder_time"

        private fun setUpCheckInReminder() {
            val switch = findPreference<SwitchPreferenceCompat>(CheckInReminder.PREF_ENABLED) ?: return
            val timePref = findPreference<Preference>("check_in_reminder_time_pref") ?: return
            // Daily check-in turned off (Settings → Features): the reminder can not be used.
            if (!requireContext().isFeatureOn(Feature.CHECK_IN)) {
                switch.isEnabled = false
                switch.summary = getString(R.string.feature_off_hint)
            }
            fun showTime() {
                val ctx = context ?: return
                val minutes = CheckInReminder.minutes(ctx)
                // Shown in the phone's 12 / 24 hour format. A fixed day in January, so a daylight
                // saving change today can not shift the shown hour.
                timePref.summary = android.text.format.DateFormat.getTimeFormat(ctx).format(
                    java.util.GregorianCalendar(2000, java.util.Calendar.JANUARY, 15, minutes / 60, minutes % 60).time
                )
            }
            showTime()
            // A time picker brought back after a rotation lost its "OK" callback: close it.
            (parentFragmentManager.findFragmentByTag(TAG_REMINDER_TIME) as? androidx.fragment.app.DialogFragment)
                ?.dismissAllowingStateLoss()
            val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) {
                    switch.isChecked = true
                    CheckInReminder.reschedule(requireContext())
                } else {
                    Toast.makeText(requireContext(), R.string.milestone_notifications_denied, Toast.LENGTH_LONG).show()
                }
            }
            if (switch.isChecked && !MilestoneNotifier.hasPermission(requireContext())) switch.isChecked = false
            switch.setOnPreferenceChangeListener { _, newValue ->
                val on = newValue as Boolean
                when {
                    !on || MilestoneNotifier.hasPermission(requireContext()) -> {
                        // The value is stored first, then the alarm is set or cancelled.
                        switch.isChecked = on
                        CheckInReminder.reschedule(requireContext())
                        DiagnosticsLog.event("check_in_reminder", "on" to on)
                    }
                    else -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                false
            }
            timePref.setOnPreferenceClickListener {
                if (parentFragmentManager.isStateSaved) return@setOnPreferenceClickListener true
                val minutes = CheckInReminder.minutes(requireContext())
                val picker = com.google.android.material.timepicker.MaterialTimePicker.Builder()
                    .setTitleText(R.string.check_in_reminder_time)
                    .setTimeFormat(
                        if (android.text.format.DateFormat.is24HourFormat(requireContext()))
                            com.google.android.material.timepicker.TimeFormat.CLOCK_24H
                        else com.google.android.material.timepicker.TimeFormat.CLOCK_12H
                    )
                    .setHour(minutes / 60)
                    .setMinute(minutes % 60)
                    .build()
                picker.addOnPositiveButtonClickListener {
                    val ctx = context ?: return@addOnPositiveButtonClickListener
                    ctx.getSharedPref().edit().putInt(CheckInReminder.PREF_TIME, picker.hour * 60 + picker.minute).apply()
                    showTime()
                    CheckInReminder.reschedule(ctx)
                }
                picker.show(parentFragmentManager, TAG_REMINDER_TIME)
                true
            }
        }

        /**
         * Sobriety Neo: the "Diagnostics" section (optional, anonymous log, see [DiagnosticsLog]).
         * Export writes the log to a file chosen by the user, so it can be sent to the developer.
         */
        private fun setUpDiagnostics() {
            val exportPref = findPreference<Preference>("diagnostics_export")
            val deletePref = findPreference<Preference>("diagnostics_delete")
            fun updateSize() {
                val kb = (DiagnosticsLog.sizeBytes(requireContext()) + 1023) / 1024
                deletePref?.summary = getString(R.string.diagnostics_size, kb)
            }
            updateSize()

            findPreference<Preference>("diagnostics_info")?.setOnPreferenceClickListener {
                requireContext().showInfo(R.string.diagnostics_what, R.string.info_diagnostics)
                true
            }
            val getDiagnosticsExport = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
                if (uri != null) {
                    val ok = DiagnosticsLog.export(requireContext(), uri)
                    Toast.makeText(
                        requireContext(),
                        if (ok) R.string.diagnostics_exported else R.string.diagnostics_export_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            exportPref?.setOnPreferenceClickListener {
                getDiagnosticsExport.launch("sobriety_neo_diagnostics.txt")
                true
            }
            deletePref?.setOnPreferenceClickListener {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.diagnostics_delete)
                    .setMessage(R.string.diagnostics_delete_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        DiagnosticsLog.clear(requireContext())
                        updateSize()
                    }
                    .show()
                true
            }
        }

        /**
         * Adds imported addictions to the app's list.
         *
         * Names must be unique (the create screen enforces it), so an imported addiction whose
         * name already exists gets a number: "Smoking" becomes "Smoking (2)". Nothing is
         * overwritten or lost. Importing the same file twice therefore creates copies instead of
         * silently producing two entries with the same name, as the old version did.
         */
        private fun addImported(imported: List<Addiction>) {
            val usedNames = Main.addictions.mapTo(HashSet()) { it.name }
            for (addiction in imported) {
                var name = addiction.name
                var counter = 2
                while (name in usedNames) {
                    name = "${addiction.name} ($counter)"
                    counter++
                }
                usedNames.add(name)
                Main.addictions.add(if (name == addiction.name) addiction else addiction.copy(name = name))
            }
        }
    }
}
