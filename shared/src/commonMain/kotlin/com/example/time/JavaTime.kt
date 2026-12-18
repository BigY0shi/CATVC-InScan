package com.example.time

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// The part of java.time the app uses, under the same names and with the same meaning, for code that
// also runs on iOS (Kotlin/Native has no java.time). Backed by kotlinx-datetime. Only what the
// screens need is here; add to it rather than reaching for platform time APIs in shared code.

class Locale private constructor(val tag: String) {
    companion object {
        val US = Locale("en-US")
    }
}

// String.lowercase(Locale.US) as on the JVM. The app only ever passes Locale.US, which lowercases
// the same way as the invariant rules.
@Suppress("UNUSED_PARAMETER")
fun String.lowercase(locale: Locale): String = lowercase()

@Suppress("UNUSED_PARAMETER")
fun Char.titlecase(locale: Locale): String = titlecase()

@Suppress("UNUSED_PARAMETER")
fun Char.lowercase(locale: Locale): String = lowercase()

enum class TextStyle { FULL, SHORT, NARROW }

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    val value: Int get() = ordinal + 1

    @Suppress("UNUSED_PARAMETER")
    fun getDisplayName(style: TextStyle, locale: Locale): String {
        val full = name.lowercase().replaceFirstChar { it.uppercase() }
        return when (style) {
            TextStyle.FULL -> full
            TextStyle.SHORT -> full.take(3)
            TextStyle.NARROW -> full.take(1)
        }
    }

    fun plus(days: Long): DayOfWeek = entries[((ordinal + days % 7 + 7) % 7).toInt()]

    companion object {
        fun of(value: Int): DayOfWeek = entries[value - 1]
    }
}

enum class Month {
    JANUARY, FEBRUARY, MARCH, APRIL, MAY, JUNE, JULY, AUGUST, SEPTEMBER, OCTOBER, NOVEMBER, DECEMBER;

    val value: Int get() = ordinal + 1

    @Suppress("UNUSED_PARAMETER")
    fun getDisplayName(style: TextStyle, locale: Locale): String {
        val full = name.lowercase().replaceFirstChar { it.uppercase() }
        return when (style) {
            TextStyle.FULL -> full
            TextStyle.SHORT -> full.take(3)
            TextStyle.NARROW -> full.take(1)
        }
    }

    companion object {
        fun of(value: Int): Month = entries[value - 1]
    }
}

open class ZoneId internal constructor(internal val tz: TimeZone) {
    val id: String get() = tz.id
    override fun equals(other: Any?) = other is ZoneId && other.tz == tz
    override fun hashCode() = tz.hashCode()
    override fun toString() = tz.id

    companion object {
        fun systemDefault(): ZoneId = ZoneId(TimeZone.currentSystemDefault())
        fun of(id: String): ZoneId = ZoneId(TimeZone.of(id))
    }
}

class ZoneOffset private constructor(tz: TimeZone) : ZoneId(tz) {
    companion object {
        val UTC = ZoneOffset(TimeZone.UTC)
    }
}

class Instant private constructor(internal val k: kotlin.time.Instant) : Comparable<Instant> {
    fun toEpochMilli(): Long = k.toEpochMilliseconds()
    val epochSecond: Long get() = k.epochSeconds
    fun atZone(zone: ZoneId): ZonedDateTime = ZonedDateTime(k.toLocalDateTime(zone.tz), zone, this)
    fun isBefore(other: Instant) = k < other.k
    fun isAfter(other: Instant) = k > other.k
    fun plusSeconds(s: Long) = Instant(k + s.seconds)
    fun minusSeconds(s: Long) = Instant(k - s.seconds)
    fun plusMillis(ms: Long) = Instant(k + ms.milliseconds)
    fun minusMillis(ms: Long) = Instant(k - ms.milliseconds)
    fun plus(d: Duration) = Instant(k + d.millis.milliseconds)
    fun minus(d: Duration) = Instant(k - d.millis.milliseconds)
    override fun compareTo(other: Instant) = k.compareTo(other.k)
    override fun equals(other: Any?) = other is Instant && other.k == k
    override fun hashCode() = k.hashCode()
    // ISO-8601 in UTC, as java.time prints it: 2026-11-26T02:54:00Z, with 3, 6 or 9 fraction digits when needed.
    override fun toString(): String = k.toString()

    companion object {
        fun now(): Instant = Instant(Clock.System.now())
        fun ofEpochMilli(ms: Long): Instant = Instant(kotlin.time.Instant.fromEpochMilliseconds(ms))
        fun ofEpochSecond(s: Long): Instant = Instant(kotlin.time.Instant.fromEpochSeconds(s))
        // Throws IllegalArgumentException for text that isn't an ISO-8601 instant, as java.time's
        // DateTimeParseException (also an IllegalArgumentException) did.
        fun parse(text: CharSequence): Instant = Instant(kotlin.time.Instant.parse(text))
        val MAX: Instant = Instant(kotlin.time.Instant.DISTANT_FUTURE)
        val MIN: Instant = Instant(kotlin.time.Instant.DISTANT_PAST)
        val EPOCH: Instant = ofEpochMilli(0)
    }
}

class Duration private constructor(internal val millis: Long) : Comparable<Duration> {
    fun toMillis() = millis
    fun toMinutes() = millis / 60_000
    fun toHours() = millis / 3_600_000
    fun toDays() = millis / 86_400_000
    val seconds: Long get() = millis / 1000
    val isNegative: Boolean get() = millis < 0
    override fun compareTo(other: Duration) = millis.compareTo(other.millis)
    override fun equals(other: Any?) = other is Duration && other.millis == millis
    override fun hashCode() = millis.hashCode()

    companion object {
        fun between(start: Instant, end: Instant) = Duration(end.toEpochMilli() - start.toEpochMilli())
        fun ofMillis(ms: Long) = Duration(ms)
        fun ofSeconds(s: Long) = Duration(s * 1000)
        fun ofMinutes(m: Long) = Duration(m * 60_000)
        fun ofHours(h: Long) = Duration(h * 3_600_000)
        fun ofDays(d: Long) = Duration(d * 86_400_000)
        val ZERO = Duration(0)
    }
}

// A date and time with no zone, as LocalDate.atTime makes it; only for ZonedDateTime.of.
class LocalDateTime internal constructor(internal val dt: kotlinx.datetime.LocalDateTime) {
    fun toLocalDate() = LocalDate(dt.date)
    fun toLocalTime() = LocalTime(dt.time)
    override fun toString() = dt.toString()
}

class ZonedDateTime internal constructor(
    internal val dt: kotlinx.datetime.LocalDateTime,
    val zone: ZoneId,
    private val instant: Instant,
) {
    fun toLocalDate() = LocalDate(dt.date)
    fun toLocalTime() = LocalTime(dt.time)
    fun toInstant() = instant
    val year: Int get() = dt.year
    val hour: Int get() = dt.hour
    val minute: Int get() = dt.minute
    val dayOfWeek: DayOfWeek get() = toLocalDate().dayOfWeek
    fun format(f: DateTimeFormatter) = f.format(dt.date, dt.time)

    companion object {
        fun of(local: LocalDateTime, zone: ZoneId): ZonedDateTime =
            Instant.ofEpochMilli(local.dt.toInstant(zone.tz).toEpochMilliseconds()).atZone(zone)

        fun of(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int, nanos: Int, zone: ZoneId): ZonedDateTime =
            of(LocalDateTime(kotlinx.datetime.LocalDateTime(year, month, day, hour, minute, second, nanos)), zone)
    }
}

class LocalTime internal constructor(internal val t: kotlinx.datetime.LocalTime) : Comparable<LocalTime> {
    val hour: Int get() = t.hour
    val minute: Int get() = t.minute
    fun format(f: DateTimeFormatter) = f.format(null, t)
    override fun compareTo(other: LocalTime) = t.compareTo(other.t)
    override fun equals(other: Any?) = other is LocalTime && other.t == t
    override fun hashCode() = t.hashCode()
    override fun toString() = t.toString()

    companion object {
        fun now(): LocalTime = Instant.now().atZone(ZoneId.systemDefault()).toLocalTime()
        fun now(zone: ZoneId): LocalTime = Instant.now().atZone(zone).toLocalTime()
        fun of(hour: Int, minute: Int, second: Int = 0) = LocalTime(kotlinx.datetime.LocalTime(hour, minute, second))
    }
}

class LocalDate internal constructor(internal val d: kotlinx.datetime.LocalDate) : Comparable<LocalDate> {
    val year: Int get() = d.year
    val monthValue: Int get() = d.month.number
    val month: Month get() = Month.of(d.month.number)
    val dayOfMonth: Int get() = d.day
    val dayOfYear: Int get() = d.dayOfYear
    val dayOfWeek: DayOfWeek get() = DayOfWeek.of(d.dayOfWeek.ordinal + 1)

    fun plusDays(n: Long) = LocalDate(d.plus(n, DateTimeUnit.DAY))
    fun plusDays(n: Int) = plusDays(n.toLong())
    fun minusDays(n: Long) = LocalDate(d.minus(n, DateTimeUnit.DAY))
    fun minusDays(n: Int) = minusDays(n.toLong())
    fun plusWeeks(n: Long) = plusDays(n * 7)
    fun plusWeeks(n: Int) = plusWeeks(n.toLong())
    fun minusWeeks(n: Long) = minusDays(n * 7)
    fun minusWeeks(n: Int) = minusWeeks(n.toLong())
    fun plusMonths(n: Long) = LocalDate(d.plus(n, DateTimeUnit.MONTH))
    fun plusMonths(n: Int) = plusMonths(n.toLong())
    fun minusMonths(n: Long) = LocalDate(d.minus(n, DateTimeUnit.MONTH))
    fun minusMonths(n: Int) = minusMonths(n.toLong())
    fun plusYears(n: Long) = LocalDate(d.plus(n, DateTimeUnit.YEAR))
    fun plusYears(n: Int) = plusYears(n.toLong())
    fun minusYears(n: Long) = LocalDate(d.minus(n, DateTimeUnit.YEAR))
    fun minusYears(n: Int) = minusYears(n.toLong())
    fun withDayOfMonth(day: Int) = LocalDate(kotlinx.datetime.LocalDate(d.year, d.month, day))
    fun withDayOfYear(day: Int) = LocalDate(kotlinx.datetime.LocalDate(d.year, 1, 1).plus(DatePeriod(days = day - 1)))
    fun with(adjuster: TemporalAdjuster): LocalDate = adjuster.adjustInto(this)
    fun lengthOfMonth(): Int = withDayOfMonth(1).plusMonths(1).minusDays(1).dayOfMonth
    fun isBefore(other: LocalDate) = d < other.d
    fun isAfter(other: LocalDate) = d > other.d
    fun isEqual(other: LocalDate) = d == other.d
    fun toEpochDay(): Long = d.toEpochDays().toLong()
    fun atTime(hour: Int, minute: Int, second: Int = 0) = LocalDateTime(kotlinx.datetime.LocalDateTime(d, kotlinx.datetime.LocalTime(hour, minute, second)))
    fun atStartOfDay(zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(d.atStartOfDayIn(zone.tz).toEpochMilliseconds()).atZone(zone)
    fun format(f: DateTimeFormatter) = f.format(d, null)
    override fun compareTo(other: LocalDate) = d.compareTo(other.d)
    override fun equals(other: Any?) = other is LocalDate && other.d == d
    override fun hashCode() = d.hashCode()
    // yyyy-MM-dd, as java.time prints it.
    override fun toString() = d.toString()

    companion object {
        fun now(zone: ZoneId): LocalDate = Instant.now().atZone(zone).toLocalDate()
        fun now(): LocalDate = now(ZoneId.systemDefault())
        fun of(year: Int, month: Int, day: Int) = LocalDate(kotlinx.datetime.LocalDate(year, month, day))
        fun of(year: Int, month: Month, day: Int) = of(year, month.value, day)
        fun ofEpochDay(day: Long) = LocalDate(kotlinx.datetime.LocalDate.fromEpochDays(day))
        // Throws IllegalArgumentException for text that isn't yyyy-MM-dd.
        fun parse(text: CharSequence) = LocalDate(kotlinx.datetime.LocalDate.parse(text.toString()))
        val MIN = of(-9999, 1, 1)
        val MAX = of(9999, 12, 31)
    }
}

fun interface TemporalAdjuster {
    fun adjustInto(date: LocalDate): LocalDate
}

object TemporalAdjusters {
    fun previousOrSame(day: DayOfWeek) = TemporalAdjuster { d ->
        d.minusDays(((d.dayOfWeek.value - day.value + 7) % 7).toLong())
    }
    fun nextOrSame(day: DayOfWeek) = TemporalAdjuster { d ->
        d.plusDays(((day.value - d.dayOfWeek.value + 7) % 7).toLong())
    }
    fun previous(day: DayOfWeek) = TemporalAdjuster { d ->
        val back = (d.dayOfWeek.value - day.value + 7) % 7
        d.minusDays((if (back == 0) 7 else back).toLong())
    }
    fun next(day: DayOfWeek) = TemporalAdjuster { d ->
        val ahead = (day.value - d.dayOfWeek.value + 7) % 7
        d.plusDays((if (ahead == 0) 7 else ahead).toLong())
    }
    fun firstDayOfMonth() = TemporalAdjuster { d -> d.withDayOfMonth(1) }
    fun lastDayOfMonth() = TemporalAdjuster { d -> d.withDayOfMonth(d.lengthOfMonth()) }
}

enum class ChronoUnit {
    DAYS, WEEKS, MONTHS;

    // Whole units from [start] to [end], negative when [end] is earlier, as java.time counts them.
    fun between(start: LocalDate, end: LocalDate): Long = when (this) {
        DAYS -> start.d.daysUntil(end.d).toLong()
        WEEKS -> start.d.daysUntil(end.d).toLong() / 7
        MONTHS -> {
            var months = (end.year - start.year) * 12L + (end.monthValue - start.monthValue)
            if (months > 0 && end.dayOfMonth < start.dayOfMonth) months--
            if (months < 0 && end.dayOfMonth > start.dayOfMonth) months++
            months
        }
    }
}

// DateTimeFormatter.ofPattern for the letters the app uses: y, M, d, E, h, H, m, s, a, and 'quoted'
// text. English names only (every pattern in the app is Locale.US).
class DateTimeFormatter private constructor(private val tokens: List<Token>) {
    private sealed interface Token {
        data class Text(val text: String) : Token
        data class Field(val letter: Char, val count: Int) : Token
    }

    internal fun format(date: kotlinx.datetime.LocalDate?, time: kotlinx.datetime.LocalTime?): String = buildString {
        for (t in tokens) when (t) {
            is Token.Text -> append(t.text)
            is Token.Field -> append(field(t.letter, t.count, date, time))
        }
    }

    fun format(date: LocalDate): String = format(date.d, null)

    private fun field(c: Char, n: Int, date: kotlinx.datetime.LocalDate?, time: kotlinx.datetime.LocalTime?): String {
        fun d() = date ?: throw IllegalArgumentException("Unsupported field: $c (no date)")
        fun t() = time ?: throw IllegalArgumentException("Unsupported field: $c (no time)")
        fun pad(v: Int) = v.toString().padStart(n, '0')
        return when (c) {
            'y', 'u' -> if (n == 2) (d().year % 100).toString().padStart(2, '0') else pad(d().year)
            'M', 'L' -> when {
                n >= 4 -> Month.of(d().month.number).getDisplayName(TextStyle.FULL, Locale.US)
                n == 3 -> Month.of(d().month.number).getDisplayName(TextStyle.SHORT, Locale.US)
                else -> pad(d().month.number)
            }
            'd' -> pad(d().day)
            'E' -> DayOfWeek.of(d().dayOfWeek.ordinal + 1).getDisplayName(if (n >= 4) TextStyle.FULL else TextStyle.SHORT, Locale.US)
            'h' -> pad(((t().hour + 11) % 12) + 1)
            'H' -> pad(t().hour)
            'm' -> pad(t().minute)
            's' -> pad(t().second)
            'a' -> if (t().hour < 12) "AM" else "PM"
            else -> throw IllegalArgumentException("Unsupported pattern letter: $c")
        }
    }

    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun ofPattern(pattern: String, locale: Locale = Locale.US): DateTimeFormatter {
            val tokens = mutableListOf<Token>()
            var i = 0
            while (i < pattern.length) {
                val c = pattern[i]
                when {
                    c == '\'' -> {
                        val end = pattern.indexOf('\'', i + 1).takeIf { it > 0 } ?: pattern.length
                        tokens += Token.Text(if (end == i + 1) "'" else pattern.substring(i + 1, end))
                        i = end + 1
                    }
                    c.isLetter() -> {
                        var j = i
                        while (j < pattern.length && pattern[j] == c) j++
                        tokens += Token.Field(c, j - i)
                        i = j
                    }
                    else -> { tokens += Token.Text(c.toString()); i++ }
                }
            }
            return DateTimeFormatter(tokens)
        }
        val ISO_LOCAL_DATE: DateTimeFormatter = ofPattern("yyyy-MM-dd")
    }
}

// String.format for the few patterns the shared code used: whole numbers with thousands commas,
// and fixed decimals. Locale.US style.
object Fmt {
    fun grouped(n: Long): String {
        val neg = n < 0
        val digits = (if (neg) -n else n).toString().reversed().chunked(3).joinToString(",").reversed()
        return if (neg) "-$digits" else digits
    }

    // Rounded half up to [decimals] places, as String.format("%.Nf") did.
    fun fixed(v: Double, decimals: Int): String {
        var scale = 1L
        repeat(decimals) { scale *= 10 }
        val neg = v < 0
        val scaled = kotlin.math.floor(kotlin.math.abs(v) * scale + 0.5).toLong()
        val whole = scaled / scale
        val frac = scaled % scale
        val body = if (decimals == 0) whole.toString() else "$whole.${frac.toString().padStart(decimals, '0')}"
        return if (neg && scaled != 0L) "-$body" else body
    }
}
