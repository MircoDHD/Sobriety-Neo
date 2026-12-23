package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Healthy habits: marks, schedules, strength, streak, reminders, references and insights. */
class HabitsTest {

    /** A Monday, so weekday schedules are easy to read. */
    private val monday = LocalDate(2026, 6, 1)
    private fun day(n: Int) = monday.plus(n, DateTimeUnit.DAY)
    private val berlin = TimeZone.of("Europe/Berlin")

    private fun habit(
        schedule: HabitSchedule = HabitSchedule(), target: Double? = null, id: String = "h1", name: String = "Run"
    ) = Habit(id = id, name = name, createdOn = monday, schedule = schedule, target = target)

    private fun Habit.doneOn(vararg days: Int) = days.fold(this) { h, d -> h.withDone(day(d)) }

    // --- Marks ---

    @Test
    fun tappingGoesThroughDoneSkippedAndOpen() {
        val done = habit().withNextMark(monday)
        assertTrue(done.isDone(monday))
        val skipped = done.withNextMark(monday)
        assertTrue(skipped.isSkipped(monday))
        assertFalse(skipped.isDone(monday))
        assertEquals(habit(), skipped.withNextMark(monday))
    }

    @Test
    fun measuredHabitIsDoneOnlyWhenTheTargetIsReached() {
        val h = habit(target = 30.0)
        assertFalse(h.withDone(monday, 20.0).isDone(monday))
        assertTrue(h.withDone(monday, 30.0).isDone(monday))
        assertTrue(h.withDone(monday).isDone(monday))
    }

    @Test
    fun aNewTargetDoesNotChangeEarlierDays() {
        val before = habit(target = 20.0).withDone(monday, 20.0).withDone(day(1), 5.0)
        for (changed in listOf(before.copy(target = 30.0), before.copy(target = null))) {
            assertTrue(changed.isDone(monday))
            assertFalse(changed.isDone(day(1)))
        }
        assertFalse(before.copy(target = 30.0).withDone(day(2), 20.0).isDone(day(2)))
        // A yes / no habit that is measured from now on keeps its days, too.
        assertTrue(habit().withDone(monday).copy(target = 30.0).isDone(monday))
    }

    // --- Schedules ---

    @Test
    fun weekdayHabitIsOnlyDueOnItsDays() {
        val h = habit(HabitSchedule(HabitFrequency.WEEKDAYS, weekdays = setOf(1, 3)))
        assertEquals(listOf(true, false, true, false, false, false, false, true), (0..7).map { h.isDue(day(it)) })
    }

    @Test
    fun timesPerWeekIsDueUntilReached() {
        val h = habit(HabitSchedule(HabitFrequency.TIMES_PER_WEEK, count = 2)).doneOn(0, 2)
        assertTrue(h.isDue(day(2)))
        assertFalse(h.isDue(day(3)))
        assertFalse(h.isDue(day(6)))
        // Seven days after the first time only one is left in the window.
        assertTrue(h.isDue(day(7)))
    }

    @Test
    fun everyThreeDaysIsDueAgainOnTheThirdDay() {
        val h = habit(HabitSchedule(HabitFrequency.EVERY_N_DAYS, count = 3)).doneOn(0)
        assertEquals(listOf(true, false, false, true), (0..3).map { h.isDue(day(it)) })
    }

    @Test
    fun scheduleIsNormalized() {
        assertEquals(HabitSchedule(), HabitSchedule(HabitFrequency.WEEKDAYS, setOf(0, 9)).normalized())
        assertEquals(HabitSchedule(), HabitSchedule(HabitFrequency.TIMES_PER_WEEK, count = 9).normalized())
        assertEquals(1, HabitSchedule(HabitFrequency.TIMES_PER_WEEK, count = 0).normalized().count)
        assertEquals(30, HabitSchedule(HabitFrequency.EVERY_N_DAYS, count = 500).normalized().count)
    }

    // --- Strength ---

    @Test
    fun strengthOfADailyHabitGrowsToAboutEightyPercentInAMonth() {
        val h = habit().doneOn(*(0..29).toList().toIntArray())
        assertNear(0.798, h.strength(day(29)), 0.01)
    }

    @Test
    fun oneMissedDayHardlyChangesTheStrength() {
        val h = habit().doneOn(*(0..59).toList().toIntArray())
        val before = h.strength(day(59))
        // Day 60 is missed and over on day 61.
        val after = h.strength(day(61))
        assertTrue(before - after < 0.06, "$before -> $after")
        assertEquals(0, h.streak(day(61)))
    }

    @Test
    fun openTodayAndSkippedDaysDoNotLowerTheStrength() {
        val h = habit().doneOn(0, 1, 2)
        val strength = h.strength(day(2))
        assertNear(strength, h.strength(day(3)))
        assertNear(strength, h.withSkipped(day(3)).withSkipped(day(4)).strength(day(5)))
    }

    @Test
    fun keepingAnyScheduleGrowsAtASimilarWeeklyPace() {
        fun after8Weeks(schedule: HabitSchedule, vararg perWeek: Int): Double {
            val days = (0 until 8).flatMap { w -> perWeek.map { it + 7 * w } }.toIntArray()
            return habit(schedule).doneOn(*days).strength(day(55))
        }
        val fixed = after8Weeks(HabitSchedule(HabitFrequency.WEEKDAYS, setOf(1, 3, 5)), 0, 2, 4)
        val free = after8Weeks(HabitSchedule(HabitFrequency.TIMES_PER_WEEK, count = 3), 0, 2, 4)
        assertNear(fixed, free, 0.05)
        assertTrue(fixed > 0.8 && fixed < 1.0, "$fixed")
    }

    @Test
    fun strengthStaysInRangeWhenNothingIsDone() {
        assertEquals(0.0, habit().strength(day(100)))
        // Clock set back to before the habit was added.
        assertEquals(0.0, habit().strength(LocalDate(2020, 1, 1)))
    }

    // --- Streak ---

    @Test
    fun streakIgnoresSkippedUnplannedAndOpenDays() {
        val h = habit().doneOn(0, 1, 3).withSkipped(day(2))
        assertEquals(3, h.streak(day(3)))
        assertEquals(3, h.streak(day(4)))
        assertEquals(0, h.streak(day(5)))
        val weekdays = habit(HabitSchedule(HabitFrequency.WEEKDAYS, setOf(1, 5))).doneOn(0, 4)
        assertEquals(2, weekdays.streak(day(6)))
    }

    @Test
    fun marksBeforeTheHabitWasAddedCount() {
        val h = habit().doneOn(-2, -1, 0)
        assertEquals(day(-2), h.firstDay())
        assertEquals(3, h.streak(monday))
    }

    // --- Reminders ---

    @Test
    fun nextReminderIsTheEarliestOfAllActiveHabits() {
        val data = HabitData(habits = listOf(
            habit(id = "a").copy(reminderMinute = 8 * 60),
            habit(id = "b").copy(reminderMinute = 20 * 60 + 30),
            habit(id = "c").copy(reminderMinute = 10 * 60, archived = true)
        ))
        assertEquals(at(berlin, 2026, 6, 1, 20, 30), data.nextReminderAt(at(berlin, 2026, 6, 1, 8), berlin))
        assertEquals(at(berlin, 2026, 6, 2, 8), data.nextReminderAt(at(berlin, 2026, 6, 1, 21), berlin))
        assertNull(HabitData(habits = listOf(habit())).nextReminderAt(0, berlin))
    }

    @Test
    fun reminderKeepsItsHourAcrossDaylightSaving() {
        val data = HabitData(habits = listOf(habit().copy(reminderMinute = 8 * 60)))
        // The clocks change in the night to 29 March 2026.
        assertEquals(at(berlin, 2026, 3, 29, 8), data.nextReminderAt(at(berlin, 2026, 3, 28, 9), berlin))
        // 02:30 does not exist on that day; there must still be a next moment after it.
        val night = HabitData(habits = listOf(habit().copy(reminderMinute = 150)))
        val now = at(berlin, 2026, 3, 29, 3, 30)
        assertTrue(assertNotNull(night.nextReminderAt(now, berlin)) > now)
    }

    @Test
    fun onlyOpenHabitsAreReminded() {
        val h = habit().copy(reminderMinute = 480)
        assertEquals(1, HabitData(habits = listOf(h)).remindersFor(monday, 480).size)
        assertEquals(0, HabitData(habits = listOf(h)).remindersFor(monday, 481).size)
        assertEquals(0, HabitData(habits = listOf(h.withDone(monday))).remindersFor(monday, 480).size)
        assertEquals(0, HabitData(habits = listOf(h.withSkipped(monday))).remindersFor(monday, 480).size)
        assertEquals(0, HabitData(habits = listOf(h.copy(archived = true))).remindersFor(monday, 480).size)
    }

    // --- End of the day ---

    @Test
    fun theDayCanEndAfterMidnight() {
        val halfPastMidnight = at(berlin, 2026, 6, 2, 0, 30)
        assertEquals(day(1), habitDay(halfPastMidnight, berlin, 0))
        assertEquals(monday, habitDay(halfPastMidnight, berlin, 1))
        assertEquals(monday, habitDay(at(berlin, 2026, 6, 2, 2, 59), berlin, 3))
        assertEquals(day(1), habitDay(at(berlin, 2026, 6, 2, 3), berlin, 3))
        // Never later than 3 o'clock, whatever the setting contains.
        assertEquals(day(1), habitDay(at(berlin, 2026, 6, 2, 3), berlin, 9))
    }

    @Test
    fun theNextDayBeginsAtTheChosenHour() {
        assertEquals(at(berlin, 2026, 6, 2), nextHabitDayAt(at(berlin, 2026, 6, 1, 12), berlin, 0))
        assertEquals(at(berlin, 2026, 6, 2, 3), nextHabitDayAt(at(berlin, 2026, 6, 1, 12), berlin, 3))
        assertEquals(at(berlin, 2026, 6, 2, 3), nextHabitDayAt(at(berlin, 2026, 6, 2, 0, 30), berlin, 3))
        // Exactly at the change the new day has begun, so the next one is a day later.
        assertEquals(at(berlin, 2026, 6, 3, 3), nextHabitDayAt(at(berlin, 2026, 6, 2, 3), berlin, 3))
        // Clock changes: 2 o'clock is skipped on 29 March and comes twice on 25 October.
        for (now in listOf(at(berlin, 2026, 3, 28, 23), at(berlin, 2026, 3, 29, 1, 30), at(berlin, 2026, 10, 25, 1))) {
            for (hour in 0..3) assertTrue(nextHabitDayAt(now, berlin, hour) > now, "$now $hour")
        }
    }

    @Test
    fun shownAreOpenAndMarkedHabitsButNotArchivedOnes() {
        val everyThree = HabitSchedule(HabitFrequency.EVERY_N_DAYS, count = 3)
        val data = HabitData(habits = listOf(
            habit(id = "daily"),
            habit(everyThree, id = "resting").doneOn(0),
            habit(everyThree, id = "marked").doneOn(0, 1),
            habit(id = "old").copy(archived = true)
        ))
        assertEquals(listOf("daily", "marked"), data.shownOn(day(1)).map { it.id })
    }

    // --- References to entries ---

    private fun linked(): HabitData {
        val (data, id) = HabitData().withEntry("Smoking") { "e1" }
        return data.withHabit(
            habit().doneOn(0).copy(ratings = listOf(HabitRating(5, id, HabitHelp.A_LOT)))
        )
    }

    @Test
    fun anEntryKeepsItsId() {
        val data = linked()
        assertEquals("e1", data.withEntry("Smoking") { "other" }.second)
        assertEquals("Smoking", data.entryName("e1"))
    }

    @Test
    fun deletingAnEntryRemovesItsRatingsButNotTheHabit() {
        val data = linked().withoutEntry("Smoking")
        val h = assertNotNull(data.habit("h1"))
        assertTrue(h.isDone(monday))
        assertEquals(emptyList(), h.ratings)
        // A new entry with the same name is another one.
        assertEquals("e2", data.withEntry("Smoking") { "e2" }.second)
        // An entry no habit knows about changes nothing.
        assertEquals(linked(), linked().withoutEntry("Coffee"))
    }

    @Test
    fun deletingAHabitForgetsUnusedEntries() {
        assertEquals(HabitData(), linked().withoutHabit("h1"))
    }

    // --- Answers to "did it help?" ---

    @Test
    fun answersAreSavedForEachEntry() {
        var ids = 0
        val data = HabitData().withHabit(habit()).withRatings(
            "h1", mapOf("Smoking" to HabitHelp.A_LOT, "Alcohol" to HabitHelp.NO_CRAVING, "Coffee" to null), 7, false,
            newId = { "e${++ids}" }
        )
        val ratings = data.habit("h1")!!.ratings.associate { data.entryName(it.entryId) to it.help }
        assertEquals(mapOf<String?, HabitHelp>("Smoking" to HabitHelp.A_LOT, "Alcohol" to HabitHelp.NO_CRAVING), ratings)
        assertNull(data.entryId("Coffee"), "nothing was answered for it")
    }

    @Test
    fun answeringAgainReplacesOnlyTheSameDayAndEntry() {
        val old = linked().withRatings("h1", mapOf("Smoking" to HabitHelp.NOT, "Alcohol" to HabitHelp.NOT), 100, false)
        val new = old.withRatings("h1", mapOf("Smoking" to HabitHelp.A_BIT), 101, false) { it.timeMillis >= 100 }
        fun helps(name: String) = new.habit("h1")!!.ratings.filter { it.entryId == new.entryId(name) }.map { it.help }
        assertEquals(listOf(HabitHelp.A_LOT, HabitHelp.A_BIT), helps("Smoking"))
        assertEquals(listOf(HabitHelp.NOT), helps("Alcohol"))
        // Taking the answer back removes it.
        val none = new.withRatings("h1", mapOf("Alcohol" to null), 102, false) { it.timeMillis >= 100 }
        assertNull(none.entryId("Alcohol"))
    }

    // --- File format and import ---

    @Test
    fun dataSurvivesTheFile() {
        val data = linked().withHabit(
            habit(HabitSchedule(HabitFrequency.WEEKDAYS, setOf(2, 4)), target = 2.5, id = "h2")
                .withDone(monday, 3.0).withSkipped(day(1)).copy(unit = "km", reminderMinute = 61, archived = true)
        )
        assertEquals(data, HabitJson.decodeFromString<HabitData>(HabitJson.encodeToString(data)))
    }

    @Test
    fun aFileOfALaterVersionCanStillBeRead() {
        val text = """{"version":2,"new":true,"habits":[{"id":"x","name":"Swim","created_on":"2026-06-01",
            "schedule":{"frequency":"HOURLY","count":3},"days":{"2026-06-01":{"amount":1.0,"mood":4}},
            "ratings":[{"time":1,"entry":"e","help":"MAGIC"}]}],"entries":[{"id":"e","name":"Smoking"}]}"""
        val h = HabitJson.decodeFromString<HabitData>(text).normalized().habits.single()
        assertEquals(HabitSchedule(), h.schedule)
        assertTrue(h.isDone(monday))
        assertEquals(HabitHelp.NO_CRAVING, h.ratings.single().help)
    }

    @Test
    fun normalizedDropsUnknownReferencesAndBadValues() {
        val h = habit(target = -1.0).copy(
            ratings = listOf(HabitRating(1, "ghost")), reminderMinute = 9999
        )
        val clean = HabitData(habits = listOf(h, h)).normalized().habits.single()
        assertNull(clean.target)
        assertNull(clean.reminderMinute)
        assertEquals(emptyList(), clean.ratings)
    }

    @Test
    fun importIntoAnEmptyAppKeepsEverything() {
        val result = HabitData().withImported(linked(), mapOf("Smoking" to "Smoking")) { "new" }
        val h = result.habits.single()
        assertEquals("Smoking", result.entryName(h.ratings.single().entryId))
        assertEquals(HabitHelp.A_LOT, h.ratings.single().help)
        assertTrue(h.isDone(monday))
    }

    @Test
    fun importFollowsARenamedEntry() {
        // "Smoking" exists already with id e1 but means another entry; the import became "Smoking (2)".
        val here = HabitData().withEntry("Smoking") { "e1" }.first.let {
            it.withHabit(habit(id = "mine").copy(ratings = listOf(HabitRating(1, "e1"))))
        }
        val result = here.withImported(linked(), mapOf("Smoking" to "Smoking (2)")) { "e2" }
        assertEquals("Smoking", result.entryName(result.habit("mine")!!.ratings.single().entryId))
        assertEquals("Smoking (2)", result.entryName(result.habit("h1")!!.ratings.single().entryId))
        assertEquals("e2", result.habit("h1")!!.ratings.single().entryId)
    }

    @Test
    fun importingTheSameHabitAgainNeverChangesWhatIsHere() {
        val here = linked().withHabit(linked().habit("h1")!!.copy(name = "Jog").withSkipped(day(1)))
        val backup = linked().withHabit(linked().habit("h1")!!.doneOn(1, 2))
        val h = here.withImported(backup, mapOf("Smoking" to "Smoking")).habits.single()
        assertEquals("Jog", h.name)
        assertTrue(h.isSkipped(day(1)), "the mark here wins")
        assertTrue(h.isDone(day(2)), "the missing day is added")
        assertEquals(1, h.ratings.size)
    }

    // --- Insights ---

    @Test
    fun helpNeedsThreeClearRatings() {
        fun rated(vararg help: HabitHelp) =
            habit().copy(ratings = help.mapIndexed { i, h -> HabitRating(i.toLong(), "e", h) }).helpSummaries().single()
        assertFalse(rated(HabitHelp.A_LOT, HabitHelp.A_BIT, HabitHelp.NO_CRAVING).enough)
        val s = rated(HabitHelp.A_LOT, HabitHelp.A_BIT, HabitHelp.NOT)
        assertTrue(s.enough)
        assertEquals(2, s.helped)
        assertEquals(3, s.rated)
    }

    @Test
    fun cravingListPutsHelpfulHabitsFirst() {
        val good = habit(id = "good").copy(ratings = List(3) { HabitRating(it.toLong(), "e", HabitHelp.A_LOT) })
        val bad = habit(id = "bad").copy(ratings = List(3) { HabitRating(it.toLong(), "e", HabitHelp.NOT) })
        // "No craving" says nothing about the habit: same place as one without ratings.
        val calm = habit(id = "calm").copy(ratings = List(5) { HabitRating(it.toLong(), "e", HabitHelp.NO_CRAVING) })
        val data = HabitData(habits = listOf(bad, habit(id = "new"), good, calm, habit(id = "old").copy(archived = true)))
        assertEquals(listOf("good", "new", "calm", "bad"), data.habitsForCraving("e").map { it.id })
        assertEquals("good", data.habitsForCraving(null).first().id)
    }

    @Test
    fun moodNeedsSevenDaysOnEachSide() {
        val h = habit().doneOn(0, 1, 2, 3, 4, 5, 6)
        val a = tracker(at(berlin, 2026, 5, 1) to 0L)
        (0..12).forEach { a.setMood(day(it), if (it < 7) 4 else 2) }
        assertNull(h.moodComparison(listOf(a), day(20)))
        a.setMood(day(13), 2)
        val m = assertNotNull(h.moodComparison(listOf(a), day(20)))
        assertEquals(MoodComparison(4.0, 7, 2.0, 7), m)
        // Skipped days are neither.
        assertNull(h.withSkipped(day(13)).moodComparison(listOf(a), day(20)))
    }

    @Test
    fun relapsesAreComparedWithTheDayBefore() {
        // Relapses on days 5, 10 and 15; the habit was done on every day except 4 and 9.
        val times = listOf(5, 10, 15).map { at(berlin, 2026, 6, 1 + it, 12) }
        val a = tracker(
            at(berlin, 2026, 5, 1) to times[0], times[0] to times[1], times[1] to times[2], times[2] to 0L
        )
        val h = habit().doneOn(*(0..24).filter { it != 4 && it != 9 }.toIntArray())
        // Another habit was marked on those two days, so they are known.
        val data = HabitData(habits = listOf(h, habit(id = "h2").doneOn(4, 9)))
        assertEquals(
            RelapseComparison(doneBefore = 1, relapses = 3, doneOther = 22, otherDays = 22),
            h.relapseComparison(a, data.markedDays(), day(25), berlin)
        )
        // Without that mark both days are unknown and only one relapse is left: too early.
        assertNull(h.relapseComparison(a, h.days.keys, day(25), berlin))
    }

    @Test
    fun startingAgainAfterStoppingIsNoRelapse() {
        val a = tracker(
            at(berlin, 2026, 5, 1) to at(berlin, 2026, 6, 3), at(berlin, 2026, 6, 6) to at(berlin, 2026, 6, 9),
            at(berlin, 2026, 6, 12) to at(berlin, 2026, 6, 15), at(berlin, 2026, 6, 18) to 0L
        )
        val h = habit().doneOn(*(0..40).toList().toIntArray())
        assertNull(h.relapseComparison(a, h.days.keys, day(41), berlin))
    }

    // --- Backup file ---

    @Test
    fun backupWithoutHabitsIsTheOldFormat() {
        assertEquals("[1]", BackupBundle.join("[1]", null))
        val old = BackupBundle.split("""[{"name":"x"}]""")
        assertEquals("""[{"name":"x"}]""", old.entries)
        assertNull(old.habits)
    }

    @Test
    fun backupKeepsBothSections() {
        val habits = HabitJson.encodeToString(linked())
        val sections = BackupBundle.split(BackupBundle.join("""[{"name":"a \"b\""}]""", habits))
        assertEquals("""[{"name":"a \"b\""}]""", sections.entries)
        assertEquals(linked(), HabitJson.decodeFromString<HabitData>(assertNotNull(sections.habits)))
    }

    @Test
    fun otherFilesAreRefused() {
        for (text in listOf("", "{}", "12", "{\"sobrietyNeoBackup\":1}", "not json")) {
            assertTrue(runCatching { BackupBundle.split(text) }.isFailure, text)
        }
    }
}
