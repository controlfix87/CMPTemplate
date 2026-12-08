package net.controlfix.cmptemplate.core.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * Anonymous counters for the owner's banners: how often one became visible and how often it was tapped.
 * Implemented by the data layer; the ad component only calls it.
 */
interface BannerStats {
    /** The banner became visible (call once per screen visit, see [BannerVisit]). */
    fun recordView(banner: PromoBanner)

    /** The banner was tapped; call before its link opens. */
    fun recordTap(banner: PromoBanner)
}

/** Which banner places already counted a view in the current screen visit, so a recomposition or scrolling back does not count again. */
class BannerVisit {
    private val seen = mutableSetOf<String>()

    /** True the first time [banner] is seen in this visit. */
    fun firstView(banner: PromoBanner): Boolean = seen.add(banner.location + "\n" + banner.id)

    /** The visit ended (the app went to the background): the next time the banner shows counts again. */
    fun reset() = seen.clear()
}

/** The counter of one (UTC [day] as YYYY-MM-DD, [banner] id, [location] key). */
data class BannerStatKey(val day: String, val banner: String, val location: String)

data class BannerStatCount(val views: Int = 0, val taps: Int = 0)

/** One entry of the request body. */
data class BannerStatEvent(val key: BannerStatKey, val views: Int, val taps: Int)

/**
 * The counters not sent yet, per [BannerStatKey]. Immutable; kept as one string in DataStore ([encode]).
 * Only aggregate numbers: no device or user identifier and no time of day.
 */
class BannerCounters(val counts: Map<BannerStatKey, BannerStatCount> = emptyMap()) {
    val isEmpty: Boolean get() = counts.isEmpty()

    fun add(key: BannerStatKey, views: Int, taps: Int): BannerCounters {
        val old = counts[key] ?: BannerStatCount()
        return BannerCounters(counts + (key to BannerStatCount((old.views + views).coerceAtMost(CAP), (old.taps + taps).coerceAtMost(CAP))))
    }

    /** Without the days the server would refuse: older than [MAX_AGE_DAYS], in the future or not a date. */
    fun prune(today: LocalDate): BannerCounters = BannerCounters(counts.filterKeys { k ->
        val age = runCatching { LocalDate.parse(k.day).daysUntil(today) }.getOrNull()
        age != null && age in 0..MAX_AGE_DAYS
    })

    /** The events to send, at most [MAX_EVENTS] per request, each count cut to the server's [MAX_COUNT]; oldest day first. */
    fun batches(today: LocalDate): List<List<BannerStatEvent>> = prune(today).counts.entries
        .filter { it.value.views > 0 || it.value.taps > 0 }
        .sortedWith(compareBy({ it.key.day }, { it.key.banner }, { it.key.location }))
        .map { BannerStatEvent(it.key, it.value.views.coerceAtMost(MAX_COUNT), it.value.taps.coerceAtMost(MAX_COUNT)) }
        .chunked(MAX_EVENTS)

    /** What is left after [sent] was accepted; counts recorded in the meantime stay. */
    fun minus(sent: List<BannerStatEvent>): BannerCounters {
        val left = counts.toMutableMap()
        for (e in sent) {
            val c = left[e.key] ?: continue
            val next = BannerStatCount((c.views - e.views).coerceAtLeast(0), (c.taps - e.taps).coerceAtLeast(0))
            if (next.views == 0 && next.taps == 0) left.remove(e.key) else left[e.key] = next
        }
        return BannerCounters(left)
    }

    fun encode(): String = counts.entries.joinToString("\n") { (k, c) -> listOf(k.day, k.banner, k.location, c.views, c.taps).joinToString("\t") }

    override fun equals(other: Any?) = other is BannerCounters && other.counts == counts
    override fun hashCode() = counts.hashCode()

    companion object {
        const val MAX_EVENTS = 50
        const val MAX_COUNT = 10_000
        const val MAX_AGE_DAYS = 14
        /** Stored counts stay far below Int range. */
        private const val CAP = 1_000_000
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        /** The UTC date of [nowMs]. */
        fun today(nowMs: Long): LocalDate = LocalDate.fromEpochDays(nowMs.floorDiv(DAY_MS).toInt())

        /** A key for [banner] now; null when the banner has no id or location to count under. */
        fun keyOf(banner: PromoBanner, nowMs: Long): BannerStatKey? {
            val id = clean(banner.id)
            val location = clean(banner.location)
            return if (id.isEmpty() || location.isEmpty()) null else BannerStatKey(today(nowMs).toString(), id, location)
        }

        private fun clean(s: String) = s.filter { it >= ' ' && it != '\u007f' }

        fun decode(s: String?): BannerCounters = BannerCounters(
            s.orEmpty().lineSequence().mapNotNull { line ->
                val p = line.split('\t')
                val views = p.getOrNull(3)?.toIntOrNull()
                val taps = p.getOrNull(4)?.toIntOrNull()
                if (p.size != 5 || views == null || taps == null || views < 0 || taps < 0) null
                else BannerStatKey(p[0], p[1], p[2]) to BannerStatCount(views, taps)
            }.toMap(),
        )
    }
}

/** Decides when the counters are sent: only when something is pending, at most once every 6 hours (a failed try counts). */
object BannerFlush {
    const val MIN_GAP_MS = 6 * 60 * 60 * 1000L

    fun isDue(hasPending: Boolean, lastAttemptMs: Long, nowMs: Long): Boolean =
        hasPending && (lastAttemptMs <= 0 || nowMs - lastAttemptMs >= MIN_GAP_MS || nowMs < lastAttemptMs)
}
