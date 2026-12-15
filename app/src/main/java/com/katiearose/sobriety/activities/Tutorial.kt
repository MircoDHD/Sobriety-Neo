package com.katiearose.sobriety.activities

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityTutorialBinding
import com.katiearose.sobriety.databinding.ItemTutorialPageBinding
import com.katiearose.sobriety.databinding.ItemTutorialTopicBinding
import com.katiearose.sobriety.utils.TutorialContent
import com.katiearose.sobriety.utils.TutorialPage
import com.katiearose.sobriety.utils.TutorialTopic
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.isTutorialTopicDone
import com.katiearose.sobriety.utils.markTutorialShown
import com.katiearose.sobriety.utils.markTutorialTopicDone
import com.katiearose.sobriety.utils.shouldShowTutorialOnStart

/**
 * Modular tutorials screen shared by both UI variants (`neo` and `classic`).
 *
 * Combines two views in one activity so users can explore features in any order without activity
 * stack churn:
 *  1. **Topic list:** short modular cards (icon, title, one-line summary and a check mark once
 *     viewed). When opened on the first app launch ([EXTRA_FIRST_START] or `tutorial_shown` false),
 *     a welcome card with a prominent "Skip" button appears above the list.
 *  2. **Topic viewer:** a [ViewPager2] presenting the topic's 2-4 concise pages with a progress
 *     bar, page counter, Skip, Back and Next / Done controls.
 *
 * Closing the activity in any way (Skip, Back, Up arrow or leaving the app) sets `tutorial_shown`
 * via [markTutorialShown] so the first-start prompt never repeats uninvited.
 */
class Tutorial : AppCompatActivity() {

    companion object {
        /**
         * Boolean intent extra telling [Tutorial] to show the welcome banner and prominent Skip
         * button above the topic list (used when launching automatically on the first app start).
         */
        const val EXTRA_FIRST_START = "com.katiearose.sobriety.EXTRA_FIRST_START"

        private const val STATE_SHOW_WELCOME = "state_show_welcome"
        private const val STATE_OPEN_TOPIC_ID = "state_open_topic_id"
        private const val STATE_OPEN_PAGE_INDEX = "state_open_page_index"
    }

    private lateinit var binding: ActivityTutorialBinding
    private lateinit var topics: List<TutorialTopic>
    private val topicAdapter = TopicListAdapter()

    /** Whether the first-start welcome card should stay visible above the topic list. */
    private var showWelcome = false

    /** Currently open topic in the viewer, or `null` while showing the topic list. */
    private var currentTopic: TutorialTopic? = null

    /**
     * Intercepts system Back only while viewing a topic so pressing Back returns to the topic list
     * instead of closing the whole tutorial screen at once.
     */
    private val backToTopicListCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            showTopicList()
        }
    }

    /** Updates the step counter, progress bar and navigation buttons whenever the page changes. */
    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            val topic = currentTopic ?: return
            updateViewerControls(topic, position)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityTutorialBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        onBackPressedDispatcher.addCallback(this, backToTopicListCallback)

        topics = TutorialContent.topics()
        // Remember across rotations whether this session started as the first-launch welcome flow,
        // even after tutorial_shown gets written to SharedPreferences.
        showWelcome = savedInstanceState?.getBoolean(STATE_SHOW_WELCOME)
            ?: (intent.getBooleanExtra(EXTRA_FIRST_START, false) || shouldShowTutorialOnStart())

        binding.welcomeCard.visibility = if (showWelcome) View.VISIBLE else View.GONE
        binding.btnSkipFirstStart.setOnClickListener { finish() }

        binding.topicList.layoutManager = LinearLayoutManager(this)
        binding.topicList.adapter = topicAdapter

        binding.pagePager.registerOnPageChangeCallback(pageChangeCallback)
        binding.btnSkipTopic.setOnClickListener { showTopicList() }
        binding.btnBack.setOnClickListener {
            val prev = binding.pagePager.currentItem - 1
            if (prev >= 0) binding.pagePager.currentItem = prev
        }
        binding.btnNext.setOnClickListener {
            val topic = currentTopic ?: return@setOnClickListener
            val next = binding.pagePager.currentItem + 1
            if (next < topic.pages.size) {
                binding.pagePager.currentItem = next
            } else {
                markTutorialTopicDone(topic.id)
                showTopicList()
            }
        }

        val restoredTopicId = savedInstanceState?.getString(STATE_OPEN_TOPIC_ID)
        val restoredTopic = restoredTopicId?.let { id -> topics.firstOrNull { it.id == id } }
        if (restoredTopic != null) {
            openTopic(restoredTopic, savedInstanceState.getInt(STATE_OPEN_PAGE_INDEX, 0))
        } else {
            showTopicList()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_WELCOME, showWelcome)
        currentTopic?.let { topic ->
            outState.putString(STATE_OPEN_TOPIC_ID, topic.id)
            outState.putInt(STATE_OPEN_PAGE_INDEX, binding.pagePager.currentItem)
        }
    }

    /**
     * Marks `tutorial_shown` when the user leaves the activity without a configuration change
     * (e.g. swiping the app away from Recents), ensuring the first-start flow never loops.
     */
    override fun onStop() {
        if (!isChangingConfigurations) {
            markTutorialShown()
        }
        super.onStop()
    }

    /**
     * Marks `tutorial_shown` synchronously before returning to the caller so a main screen that
     * checks [shouldShowTutorialOnStart] in `onResume` sees the updated flag immediately.
     */
    override fun finish() {
        markTutorialShown()
        super.finish()
    }

    override fun onDestroy() {
        binding.pagePager.unregisterOnPageChangeCallback(pageChangeCallback)
        super.onDestroy()
    }

    /** Switches from the topic viewer back to the overview list and refreshes check marks. */
    @SuppressLint("NotifyDataSetChanged")
    private fun showTopicList() {
        currentTopic = null
        backToTopicListCallback.isEnabled = false
        setTitle(R.string.tutorial_title)
        binding.topicViewerContainer.visibility = View.GONE
        binding.topicListContainer.visibility = View.VISIBLE
        topicAdapter.notifyDataSetChanged()
    }

    /**
     * Opens [topic] in the page viewer starting at [startPage].
     *
     * @param topic the tutorial module to display
     * @param startPage initial zero-based page index (0 for taps, restored index on rotation)
     */
    private fun openTopic(topic: TutorialTopic, startPage: Int = 0) {
        currentTopic = topic
        backToTopicListCallback.isEnabled = true
        setTitle(topic.titleRes)
        binding.topicListContainer.visibility = View.GONE
        binding.topicViewerContainer.visibility = View.VISIBLE

        binding.pagePager.adapter = PageAdapter(topic.pages)
        val clampedPage = startPage.coerceIn(0, (topic.pages.size - 1).coerceAtLeast(0))
        if (clampedPage > 0) {
            binding.pagePager.setCurrentItem(clampedPage, false)
        }
        updateViewerControls(topic, clampedPage)
    }

    /**
     * Synchronizes the progress bar, `"1 / N"` indicator and Back / Next / Done buttons for
     * [position] inside [topic]. Reaching the final page also marks the topic as viewed so users
     * who swipe to the end and navigate back with a gesture still receive their check mark.
     */
    private fun updateViewerControls(topic: TutorialTopic, position: Int) {
        val total = topic.pages.size.coerceAtLeast(1)
        val isLastPage = position >= total - 1
        if (isLastPage) {
            markTutorialTopicDone(topic.id)
        }

        binding.pageProgress.max = total * 100
        binding.pageProgress.setProgressCompat((position + 1) * 100, true)
        binding.pageIndicator.text = getString(R.string.tutorial_page_indicator, position + 1, total)
        binding.btnBack.visibility = if (position == 0) View.GONE else View.VISIBLE
        binding.btnNext.setText(if (isLastPage) R.string.tutorial_done else R.string.tutorial_next)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            if (currentTopic != null) showTopicList() else finish()
            return true
        }
        return handleInfoMenuItem(item.itemId, R.string.tutorial_title, R.string.info_tutorial) ||
            super.onOptionsItemSelected(item)
    }

    // ---------------------------------------------------------------------------------------
    // Adapters: modular topic cards and per-topic pages
    // ---------------------------------------------------------------------------------------

    /** ViewHolder for one modular topic card in the overview list. */
    private inner class TopicHolder(val item: ItemTutorialTopicBinding) :
        RecyclerView.ViewHolder(item.root)

    /** RecyclerView adapter rendering all topics from [TutorialContent] with completion state. */
    private inner class TopicListAdapter : RecyclerView.Adapter<TopicHolder>() {

        override fun getItemCount(): Int = topics.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TopicHolder =
            TopicHolder(
                ItemTutorialTopicBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

        override fun onBindViewHolder(holder: TopicHolder, position: Int) {
            val topic = topics[position]
            val title = getString(topic.titleRes)
            val summary = getString(topic.summaryRes)
            val done = isTutorialTopicDone(topic.id)

            holder.item.topicIcon.setImageResource(topic.iconRes)
            holder.item.topicTitle.text = title
            holder.item.topicSummary.text = summary
            holder.item.topicDoneIcon.visibility = if (done) View.VISIBLE else View.GONE
            holder.item.root.contentDescription = if (done) {
                getString(R.string.tutorial_topic_a11y_done, title, summary)
            } else {
                getString(R.string.tutorial_topic_a11y_pending, title, summary)
            }
            holder.item.root.setOnClickListener { openTopic(topic) }
        }
    }

    /** ViewHolder for one swipeable page inside a tutorial topic's [ViewPager2]. */
    private class PageHolder(val page: ItemTutorialPageBinding) :
        RecyclerView.ViewHolder(page.root)

    /** [ViewPager2] adapter binding the 2-4 pages of the currently selected [TutorialTopic]. */
    private class PageAdapter(private val pages: List<TutorialPage>) :
        RecyclerView.Adapter<PageHolder>() {

        override fun getItemCount(): Int = pages.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder =
            PageHolder(
                ItemTutorialPageBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            val item = pages[position]
            holder.page.pageIcon.setImageResource(item.iconRes)
            holder.page.pageTitle.setText(item.titleRes)
            holder.page.pageBody.setText(item.bodyRes)
        }
    }
}
