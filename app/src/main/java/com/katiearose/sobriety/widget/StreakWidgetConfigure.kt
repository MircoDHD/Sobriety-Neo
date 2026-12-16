package com.katiearose.sobriety.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RadioButton
import androidx.appcompat.app.AppCompatActivity
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityWidgetConfigureBinding
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.setInfoClick

/**
 * Set-up screen of the home screen widget [StreakWidget] (Sobriety Neo). The launcher opens it
 * when the widget is placed (and on Android 12+ when it is reconfigured). The user picks the entry
 * and what label is visible on the home screen. Without "Add widget" the launcher removes the
 * widget again, because the result stays RESULT_CANCELED.
 */
class StreakWidgetConfigure : AppCompatActivity() {

    private companion object {
        const val STATE_SELECTED_ENTRY = "state_selected_entry"
        const val STATE_SHOW_NAME = "state_show_name"
        const val STATE_OWN_LABEL = "state_own_label"
    }

    private lateinit var binding: ActivityWidgetConfigureBinding
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        // Cancelled unless the user confirms (also when they press back).
        setResult(Activity.RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // The screen is exported (the launcher must reach it): only accept ids of widgets that
        // really belong to this app, so no other app can make it write settings for foreign ids.
        val owner = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.packageName
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || owner != packageName) {
            finish()
            return
        }

        binding = ActivityWidgetConfigureBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnInfo.setInfoClick(R.string.widget_configure_title, R.string.info_widget)
        binding.btnCancel.setOnClickListener { finish() }

        Trackers.ensureLoaded(this)
        val names = Trackers.addictions.map { it.name }
        val current = WidgetSettings.load(this, widgetId)
        if (names.isEmpty()) {
            binding.noEntries.visibility = View.VISIBLE
            binding.btnAdd.isEnabled = false
        }
        val selectedEntry = savedInstanceState?.getString(STATE_SELECTED_ENTRY) ?: current?.entryName
        // One radio button per entry; the restored / current one (when reconfiguring) or the first is checked.
        names.forEachIndexed { index, name ->
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                text = name
                tag = name
            }
            binding.entries.addView(button)
            if (name == selectedEntry || (selectedEntry == null && index == 0)) binding.entries.check(button.id)
        }

        binding.showName.isChecked = savedInstanceState?.getBoolean(STATE_SHOW_NAME, current?.showName ?: false)
            ?: current?.showName ?: false
        binding.labelInput.setText(savedInstanceState?.getString(STATE_OWN_LABEL) ?: current?.ownLabel ?: "")
        // The own label is only used while the name is hidden.
        fun updateLabelState() { binding.labelLayout.isEnabled = !binding.showName.isChecked }
        binding.showName.setOnCheckedChangeListener { _, _ -> updateLabelState() }
        updateLabelState()

        binding.btnAdd.setOnClickListener { save() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!::binding.isInitialized) return
        val checked = binding.entries.findViewById<RadioButton>(binding.entries.checkedRadioButtonId)
        (checked?.tag as? String)?.let { outState.putString(STATE_SELECTED_ENTRY, it) }
        outState.putBoolean(STATE_SHOW_NAME, binding.showName.isChecked)
        outState.putString(STATE_OWN_LABEL, binding.labelInput.text?.toString().orEmpty())
    }

    private fun save() {
        val checked = binding.entries.findViewById<RadioButton>(binding.entries.checkedRadioButtonId) ?: return
        WidgetSettings.save(
            this, widgetId,
            WidgetSettings(
                entryName = checked.tag as String,
                showName = binding.showName.isChecked,
                ownLabel = binding.labelInput.text?.toString()?.trim() ?: ""
            )
        )
        // Only the fact that a widget was set up is logged, not what it shows.
        DiagnosticsLog.event("widget_configured", "shows_name" to binding.showName.isChecked)
        StreakWidget.update(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}
