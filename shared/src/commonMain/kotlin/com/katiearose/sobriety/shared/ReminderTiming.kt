package com.katiearose.sobriety.shared

/**
 * From which moment on a daily reminder looks for its next alarm (Sobriety Neo).
 *
 * The reminders use inexact alarms, so Android decides when they really go off, and the simple
 * answer "the next reminder time after now" goes wrong in two cases:
 *  - **Early:** some phones deliver alarms in groups, a few minutes before their time. A reminder
 *    for 20:00 that came at 19:57 would then be set for 20:00 again and come twice.
 *  - **Late:** if the app is opened at 20:05 while the alarm for 20:00 is still on its way, setting
 *    it again would move it to tomorrow and today's reminder would be lost.
 *
 * All times are epoch milliseconds, 0 = none.
 *
 * @param planned the moment the pending alarm is meant for
 * @param handled the moment the last alarm that went off was meant for
 * @param window how much too early or too late an alarm may be
 * @return the next alarm is the first reminder time AFTER this moment
 */
fun reminderSearchStart(now: Long, planned: Long, handled: Long, window: Long): Long = when {
    // Limited to the window: after the clock was set back, "handled" can be far in the future.
    handled - now in 0..window -> handled
    planned > handled && now - planned in 0..window -> planned - 1
    else -> now
}
