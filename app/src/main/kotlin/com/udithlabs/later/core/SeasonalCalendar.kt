package com.udithlabs.later.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Year
import java.time.temporal.ChronoUnit
import kotlin.random.Random

data class SeasonalEvent(
    val id: String,
    val greeting: String,
    val quotes: List<String>,
)

/**
 * Seasonal holiday calendar using local dates.
 * Activates a few days before each holiday and stops automatically once the holiday ends.
 */
object SeasonalCalendar {

    private data class HolidaySpec(
        val id: String,
        val targets: List<LocalDate>,
        val leadDays: Long,
        val greeting: String,
        val quotes: List<String>,
    )

    // Anonymous Gregorian Computus algorithm for Easter Sunday
    fun getEasterDate(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    // US Thanksgiving: 4th Thursday of November
    fun getThanksgivingDate(year: Int): LocalDate {
        val nov1 = LocalDate.of(year, 11, 1)
        val offset = (DayOfWeek.THURSDAY.value - nov1.dayOfWeek.value + 7) % 7
        return nov1.plusDays(offset.toLong() + 21L)
    }

    @Volatile
    private var cachedDayResult: Pair<LocalDate, SeasonalEvent?>? = null

    fun getActive(today: LocalDate = LocalDate.now()): SeasonalEvent? {
        cachedDayResult?.let { (cachedDate, cachedEvent) ->
            if (cachedDate == today) return cachedEvent
        }
        val computed = computeActive(today)
        cachedDayResult = today to computed
        return computed
    }

    private fun computeActive(today: LocalDate): SeasonalEvent? {
        val y = today.year
        val specs = mutableListOf(
            HolidaySpec(
                id = "new-year",
                targets = listOf(LocalDate.of(y, 1, 1), LocalDate.of(y + 1, 1, 1)),
                leadDays = 4,
                greeting = "new year, same zero output.",
                quotes = listOf(
                    "new year, same zero output.",
                    "resolutions postponed until february.",
                    "starting the year horizontal.",
                    "countdown to nothing. happy new year.",
                ),
            ),
            HolidaySpec(
                id = "valentines",
                targets = listOf(LocalDate.of(y, 2, 14)),
                leadDays = 3,
                greeting = "my true love is a horizontal surface.",
                quotes = listOf(
                    "my true love is a horizontal surface.",
                    "roses are red, violets are blue, i’m not doing that today.",
                    "romantically committed to doing nothing.",
                    "happy valentine’s. let’s stay in and cancel plans.",
                ),
            ),
            HolidaySpec(
                id = "st-patricks",
                targets = listOf(LocalDate.of(y, 3, 17)),
                leadDays = 3,
                greeting = "too lazy to look for a four-leaf clover.",
                quotes = listOf(
                    "too lazy to look for a four-leaf clover.",
                    "wearing zero green. pinching feels like effort.",
                    "found a pot of gold. left it there, too heavy.",
                    "lucky enough to have nothing on the calendar.",
                ),
            ),
            HolidaySpec(
                id = "april-fools",
                targets = listOf(LocalDate.of(y, 4, 1)),
                leadDays = 2,
                greeting = "april fools: i finished a task. (no i didn’t.)",
                quotes = listOf(
                    "april fools: i finished a task. (no i didn’t.)",
                    "thought about pulling a prank. too much prep.",
                    "productivity set to 100%. just kidding.",
                    "the real joke is pretending to be busy.",
                ),
            ),
            HolidaySpec(
                id = "easter",
                targets = listOf(getEasterDate(y)),
                leadDays = 4,
                greeting = "hiding eggs requires standing up. pass.",
                quotes = listOf(
                    "hiding eggs requires standing up. pass.",
                    "the easter bunny works way too hard.",
                    "i’m basically a large round easter egg anyway.",
                    "chocolate first. tasks never.",
                ),
            ),
            HolidaySpec(
                id = "earth-day",
                targets = listOf(LocalDate.of(y, 4, 22)),
                leadDays = 2,
                greeting = "saving the planet by never moving.",
                quotes = listOf(
                    "saving the planet by never moving.",
                    "my carbon footprint is tiny because i never move.",
                    "doing nothing is technically sustainable.",
                ),
            ),
            HolidaySpec(
                id = "star-wars",
                targets = listOf(LocalDate.of(y, 5, 4)),
                leadDays = 2,
                greeting = "do or do not. i strongly prefer do not.",
                quotes = listOf(
                    "do or do not. i strongly prefer do not.",
                    "may the fourth be with you. i’ll stay on the couch.",
                    "use the force so i don’t have to reach.",
                ),
            ),
            HolidaySpec(
                id = "summer-solstice",
                targets = listOf(LocalDate.of(y, 6, 21)),
                leadDays = 2,
                greeting = "longest day of the year. maximum hours to waste.",
                quotes = listOf(
                    "longest day of the year. maximum hours to waste.",
                    "extra daylight, same zero plans.",
                ),
            ),
            HolidaySpec(
                id = "lazy-day",
                targets = listOf(LocalDate.of(y, 8, 10)),
                leadDays = 3,
                greeting = "happy lazy day. finally, my time to not shine.",
                quotes = listOf(
                    "happy lazy day. finally, my time to not shine.",
                    "national lazy day. been training all year for this.",
                    "my big holiday. celebrating by doing nothing.",
                ),
            ),
            HolidaySpec(
                id = "halloween",
                targets = listOf(LocalDate.of(y, 10, 31)),
                leadDays = 5,
                greeting = "nothing scarier than an active to-do list.",
                quotes = listOf(
                    "nothing scarier than an active to-do list.",
                    "dressed as someone who’s busy. spooky.",
                    "too lazy to haunt anything. just floating.",
                    "trick or treat. mostly sitting.",
                    "boo. (lowercase, minimum effort.)",
                ),
            ),
            HolidaySpec(
                id = "thanksgiving",
                targets = listOf(getThanksgivingDate(y)),
                leadDays = 3,
                greeting = "thankful for zero obligations.",
                quotes = listOf(
                    "thankful for zero obligations.",
                    "pre-gaming the post-dinner nap.",
                    "grateful to be horizontal.",
                    "stuffed with nothing. still need a nap.",
                ),
            ),
            HolidaySpec(
                id = "christmas",
                targets = listOf(LocalDate.of(y, 12, 25)),
                leadDays = 4,
                greeting = "merry christmas. my gift to you is zero output.",
                quotes = listOf(
                    "merry christmas. my gift to you is zero output.",
                    "santa checked the list twice. i didn’t even make one.",
                    "all i want for christmas is to stay right here.",
                    "wrapping presents sounds like a lot of folding.",
                    "silent night. very still night.",
                ),
            ),
        )

        if (Year.isLeap(y.toLong())) {
            specs.add(
                HolidaySpec(
                    id = "leap-day",
                    targets = listOf(LocalDate.of(y, 2, 29)),
                    leadDays = 1,
                    greeting = "a whole extra day to accomplish nothing.",
                    quotes = listOf(
                        "a whole extra day to accomplish nothing.",
                        "bonus day unlocked. spending it lying down.",
                    ),
                ),
            )
        }

        val thirteenth = LocalDate.of(y, today.monthValue, 13)
        if (thirteenth.dayOfWeek == DayOfWeek.FRIDAY) {
            specs.add(
                HolidaySpec(
                    id = "friday-13",
                    targets = listOf(thirteenth),
                    leadDays = 1,
                    greeting = "friday the 13th. safest move is staying still.",
                    quotes = listOf(
                        "friday the 13th. safest move is staying still.",
                        "can’t have bad luck if you don’t do anything.",
                    ),
                ),
            )
        }

        var best: HolidaySpec? = null
        var bestDays = Long.MAX_VALUE
        for (spec in specs) {
            for (target in spec.targets) {
                val daysUntil = ChronoUnit.DAYS.between(today, target)
                if (daysUntil in 0..spec.leadDays && daysUntil < bestDays) {
                    best = spec
                    bestDays = daysUntil
                }
            }
        }
        return best?.let { SeasonalEvent(it.id, it.greeting, it.quotes) }
    }

    fun pickDistinct(list: List<String>, avoid: String, random: Random = Random): String {
        if (list.size <= 1) return list.first()
        val idx = random.nextInt(list.size)
        val candidate = list[idx]
        return if (candidate == avoid) list[(idx + 1) % list.size] else candidate
    }

    fun pickWithSeasonal(
        regularPool: List<String>,
        avoid: String,
        chance: Float = 0.42f,
        today: LocalDate = LocalDate.now(),
        random: Random = Random,
    ): String {
        val active = getActive(today)
        if (active != null && random.nextFloat() < chance) {
            return pickDistinct(active.quotes, avoid, random)
        }
        return pickDistinct(regularPool, avoid, random)
    }
}
