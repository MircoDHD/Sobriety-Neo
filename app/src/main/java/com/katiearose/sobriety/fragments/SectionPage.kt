package com.katiearose.sobriety.fragments

/**
 * A section of the new main screen (Sobriety Neo) whose content shows the data of the entries.
 *
 * The sections load their content in onStart, not only in onResume: the pager keeps the
 * neighbouring sections started, so they are already filled while the user swipes towards them.
 * When data changes (a relapse, a deleted entry, an import) the main screen calls
 * [refreshContent] on every section that exists, so none of them shows old data.
 */
interface SectionPage {
    /** Reloads the content from the current data. Does nothing if the view does not exist. */
    fun refreshContent()
}
