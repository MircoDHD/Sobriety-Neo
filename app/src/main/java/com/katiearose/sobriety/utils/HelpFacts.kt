package com.katiearose.sobriety.utils

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.katiearose.sobriety.R

/*
 * Encouraging facts for the "Good to know" card at the top of Help now (Sobriety Neo).
 *
 * The user picks once what they want to quit (any number of topics, see [FactTopic]); the card
 * then rotates short facts about what gets better after quitting, from the picked topics plus a
 * set of general facts that fit any addiction. Without a pick only the general facts are shown.
 *
 * The facts are researched and checked against their sources (WHO, CDC, NHS, NIDA, NIAAA, …);
 * each fact has a short source name that is shown under it. Facts and source names live in
 * res/values/strings_help_facts.xml (two arrays per topic of the same length; the fact texts are
 * translated, the source names are not). The research notes with the links are kept outside the
 * repository.
 *
 * Only the choice of topics is stored (a local setting); nothing is sent anywhere.
 */

/** One fact, the name of its source (e.g. "NHS") and its topic (null = general). */
data class HelpFact(val text: String, val source: String, val topic: FactTopic?)

/**
 * The topics the user can pick, in the order of the list. [key] is stored in the settings and
 * must never change.
 */
enum class FactTopic(
    val key: String,
    @StringRes val title: Int,
    @ArrayRes val facts: Int,
    @ArrayRes val sources: Int
) {
    NICOTINE("nicotine", R.string.fact_topic_nicotine, R.array.help_facts_nicotine, R.array.help_facts_nicotine_sources),
    ALCOHOL("alcohol", R.string.fact_topic_alcohol, R.array.help_facts_alcohol, R.array.help_facts_alcohol_sources),
    CANNABIS("cannabis", R.string.fact_topic_cannabis, R.array.help_facts_cannabis, R.array.help_facts_cannabis_sources),
    MDMA("mdma", R.string.fact_topic_mdma, R.array.help_facts_mdma, R.array.help_facts_mdma_sources),
    AMPHETAMINE("amphetamine", R.string.fact_topic_amphetamine, R.array.help_facts_amphetamine, R.array.help_facts_amphetamine_sources),
    METHAMPHETAMINE("methamphetamine", R.string.fact_topic_methamphetamine, R.array.help_facts_methamphetamine, R.array.help_facts_methamphetamine_sources),
    COCAINE("cocaine", R.string.fact_topic_cocaine, R.array.help_facts_cocaine, R.array.help_facts_cocaine_sources),
    OPIOIDS("opioids", R.string.fact_topic_opioids, R.array.help_facts_opioids, R.array.help_facts_opioids_sources),
    GAMBLING("gambling", R.string.fact_topic_gambling, R.array.help_facts_gambling, R.array.help_facts_gambling_sources),
    PORNOGRAPHY("pornography", R.string.fact_topic_pornography, R.array.help_facts_pornography, R.array.help_facts_pornography_sources),
    GAMING("gaming", R.string.fact_topic_gaming, R.array.help_facts_gaming, R.array.help_facts_gaming_sources),
    SOCIAL_MEDIA("social_media", R.string.fact_topic_social_media, R.array.help_facts_social_media, R.array.help_facts_social_media_sources),
    SUGAR("sugar", R.string.fact_topic_sugar, R.array.help_facts_sugar, R.array.help_facts_sugar_sources),
    CAFFEINE("caffeine", R.string.fact_topic_caffeine, R.array.help_facts_caffeine, R.array.help_facts_caffeine_sources);

    companion object {
        fun fromKey(key: String): FactTopic? = entries.firstOrNull { it.key == key }
    }
}

/** Setting: also show the general facts (on by default). */
private const val PREF_FACTS_GENERAL = "help_facts_general"

/** Setting with the keys of the picked topics ([FactTopic.key]). */
private const val PREF_FACT_TOPICS = "help_fact_topics"

/** The topics the user picked (empty = only general facts). */
fun Context.chosenFactTopics(): Set<FactTopic> =
    getSharedPref().getStringSet(PREF_FACT_TOPICS, null).orEmpty().mapNotNull { FactTopic.fromKey(it) }.toSet()

fun Context.setChosenFactTopics(topics: Set<FactTopic>) {
    getSharedPref().edit { putStringSet(PREF_FACT_TOPICS, topics.map { it.key }.toSet()) }
}

/** All facts that can be shown: the general ones plus those of the picked topics. */
fun Context.helpFactPool(): List<HelpFact> {
    fun load(@ArrayRes facts: Int, @ArrayRes sources: Int, topic: FactTopic?): List<HelpFact> {
        val texts = resources.getStringArray(facts)
        val names = resources.getStringArray(sources)
        // Both arrays have the same length; a translation that is shorter must not crash the app.
        return texts.indices.map { HelpFact(texts[it], names.getOrElse(it) { "" }, topic) }
    }
    val topics = chosenFactTopics().sortedBy { it.ordinal }.flatMap { load(it.facts, it.sources, it) }
    // General facts can be turned off in the settings; while no topic is picked they are
    // always shown, so the card is never empty.
    val withGeneral = topics.isEmpty() || getSharedPref().getBoolean(PREF_FACTS_GENERAL, true)
    val general = if (withGeneral) load(R.array.help_facts_general, R.array.help_facts_general_sources, null) else emptyList()
    return general + topics
}
