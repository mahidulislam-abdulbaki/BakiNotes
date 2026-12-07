package com.mahidul.bakinotes.notifications

/** Reminder-এর পরের ঘটনার সময় হিসাব। Android ছাড়া, তাই unit test করা যায়। */
object ReminderMath {
    const val DAY_MS = 86_400_000L

    /**
     * একবারের reminder: at ভবিষ্যতে হলে at, নইলে null।
     * পুনরাবৃত্ত reminder: at থেকে ধাপে ধাপে এগিয়ে এখনকার পরের সময়।
     */
    fun nextFire(at: Long, repeatDays: Long, now: Long): Long? {
        if (repeatDays <= 0) return if (at > now) at else null
        if (at > now) return at
        val step = repeatDays * DAY_MS
        val steps = (now - at) / step + 1
        return at + steps * step
    }
}
