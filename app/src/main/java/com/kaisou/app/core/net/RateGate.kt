package com.kaisou.app.core.net

// Android logging
import android.util.Log
// Coroutines
import kotlinx.coroutines.delay
// Java networking and concurrency
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.Semaphore

// What a service answers when it has been asked too much: the wait it asks for, in milliseconds
class TooManyRequests(val retryAfterMillis: Long) : IOException("Too many requests") {
    // Holds the code of the answer that asks for a rest
    companion object {
        // The code of the answer, which HttpURLConnection has no name for
        const val Code = 429
        private const val DefaultWaitMillis = 4_000L
        private const val MillisPerSecond = 1_000L

        // The wait the answer asks for in its Retry-After header, a few seconds when it does not say
        fun of(connection: HttpURLConnection): TooManyRequests {
            val seconds = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
            return TooManyRequests(seconds?.times(MillisPerSecond) ?: DefaultWaitMillis)
        }
    }
}

// The gate of one service: a few requests at once, and when it says too many all of them wait, then the turned away ones go again
class RateGate(
    private val name: String,
    maxAtOnce: Int,
    private val maxWaitMillis: Long = MaxWaitMillis,
    initialBudget: Int = 0,
    private val windowMillis: Long = WindowMillis,
    private val log: (String) -> Unit = { Log.w(Tag, it) }
) {
    private val permits = Semaphore(maxAtOnce, true)

    // How much may be spent in a window, zero for a gate with no budget, which follows the limit the service says it has
    @Volatile
    private var budget = initialBudget

    // Sets the budget from the limit the service says it has, keeping a few places for what comes from elsewhere
    fun limitIs(limit: Int) {
        if (budget > 0 && limit > 0) budget = (limit - BudgetReserve).coerceAtLeast(MinBudget)
    }

    // When each request of the last window went and what it cost, so no more than the budget is spent in any window
    private val sentAt = ArrayDeque<Pair<Long, Int>>()

    // Told after each place is taken, so the window is kept on the phone and a new start knows what the last one spent
    @Volatile
    var onSent: ((List<Pair<Long, Int>>) -> Unit)? = null

    // Takes back what an app that ran before had spent, which the service still counts
    fun restore(entries: List<Pair<Long, Int>>) {
        synchronized(sentAt) {
            sentAt.clear()
            sentAt.addAll(entries.sortedBy { it.first })
        }
    }

    // How much of the budget the last window has spent
    val used: Int
        get() = synchronized(sentAt) {
            val now = System.currentTimeMillis()
            sentAt.filter { now - it.first < windowMillis }.sumOf { it.second }
        }

    // Takes places in the budget of the window, leaving a few for the account, and says how long to wait when none is free
    private fun claim(cost: Int, essential: Boolean): Long {
        if (budget <= 0) return 0L
        val wanted = cost.coerceIn(1, budget)
        val ceiling = if (essential) budget else (budget - EssentialReserve).coerceAtLeast(wanted)
        val kept: List<Pair<Long, Int>>
        synchronized(sentAt) {
            val now = System.currentTimeMillis()
            while (sentAt.isNotEmpty() && now - sentAt.first().first >= windowMillis) sentAt.removeFirst()
            var spent = sentAt.sumOf { it.second }
            if (spent + wanted > ceiling) {
                // The wait ends when the oldest ones have left enough of the window for this one
                for (entry in sentAt) {
                    spent -= entry.second
                    if (spent + wanted <= ceiling) return entry.first + windowMillis - now + 1L
                }
                return windowMillis
            }
            sentAt.addLast(now to wanted)
            kept = sentAt.toList()
        }
        onSent?.invoke(kept)
        return 0L
    }

    @Volatile
    private var openAtMillis = 0L

    // Told the moment the gate opens again whenever it rests, so the screen can tell why things are slow and for how long
    @Volatile
    var onRest: ((Long) -> Unit)? = null

    // Whether the gate is resting now, so who has something kept can show it instead of waiting
    val resting: Boolean get() = openAtMillis > System.currentTimeMillis()

    // Rests the gate until the moment a service says its limit comes back, so requests wait instead of being turned away
    fun restUntil(reopenMillis: Long) {
        val capped = reopenMillis.coerceAtMost(System.currentTimeMillis() + MaxEarlyWaitMillis)
        if (capped > openAtMillis) openAtMillis = capped
    }

    // Makes the request when the gate is open, and again when it was turned away, a few times, other failures going up as they are
    fun <T> run(request: () -> T): T {
        var turnedAway = 0
        while (true) {
            permits.acquire()
            try {
                val wait = openAtMillis - System.currentTimeMillis()
                if (wait > 0) Thread.sleep(wait)
                return request()
            } catch (error: TooManyRequests) {
                close(error)
                if (++turnedAway > MaxRetries) throw error
            } finally {
                permits.release()
            }
        }
    }

    // The same without holding a thread while it rests, so leaving the screen gives it up, and one that is not patient never waits
    suspend fun <T> runWaiting(patient: Boolean = true, cost: Int = 1, essential: Boolean = false, request: () -> T): T {
        var turnedAway = 0
        while (true) {
            if (!patient && resting) throw TooManyRequests(openAtMillis - System.currentTimeMillis())
            awaitOpen()

            // With the budget of the window used, a patient request waits for a place and one that is not patient is turned away
            val full = claim(cost, essential)
            if (full > 0L) {
                if (!patient) throw TooManyRequests(full)
                if (full > NoticeMillis) onRest?.invoke(System.currentTimeMillis() + full)
                delay(full)
                continue
            }
            permits.acquire()
            try {
                // The gate may have closed while this one waited for its turn
                if (resting) continue
                return request()
            } catch (error: TooManyRequests) {
                close(error)
                if (!patient || ++turnedAway > MaxRetries) throw error
            } finally {
                permits.release()
            }
        }
    }

    // Waits for the gate to open, telling the screen when the wait is long enough to be noticed
    suspend fun awaitOpen() {
        while (true) {
            val reopen = openAtMillis
            val wait = reopen - System.currentTimeMillis()
            if (wait <= 0) return
            if (wait > NoticeMillis) onRest?.invoke(reopen)
            delay(wait)
        }
    }

    // Closes the gate for as long as the service asks, up to the longest this one waits
    private fun close(error: TooManyRequests) {
        val wait = error.retryAfterMillis.coerceAtMost(maxWaitMillis)
        val reopen = System.currentTimeMillis() + wait
        if (reopen > openAtMillis) {
            openAtMillis = reopen
            onRest?.invoke(reopen)
        }
        log("$name asked for ${wait}ms of rest")
    }

    // Constants of the gate
    private companion object {
        // Name of the log tag of the gate
        const val Tag = "RateGate"

        // The longest a request waits for a service to rest, and how many times it goes again
        const val MaxWaitMillis = 20_000L

        // A rest shorter than this is not worth telling the screen
        const val NoticeMillis = 2_000L

        // The window the budget of a gate is counted in, a minute as the limit of the services is
        const val WindowMillis = 60_000L

        // Places of the limit left free, places only what changes the account may use, and the least a budget can be
        const val BudgetReserve = 3
        const val EssentialReserve = 3
        const val MinBudget = 5

        // The longest the gate rests before it is turned away, for a limit that the service says is nearly used
        const val MaxEarlyWaitMillis = 60_000L
        const val MaxRetries = 2
    }
}

// The gate of each service the app asks. The numbers are how many requests go at once
object Gates {
    // AniList asks for about a minute once its limit is over, and asking before that is only turned away again
    private const val AniListWaitMillis = 90_000L

    // AniList gives 30 requests a minute, so the app sends at most this many in a minute and keeps a few free
    private const val AniListBudget = 27

    val AniList = RateGate("AniList", maxAtOnce = 2, maxWaitMillis = AniListWaitMillis, initialBudget = AniListBudget)
    val AniZip = RateGate("ani.zip", maxAtOnce = 3)
    val Tmdb = RateGate("TMDB", maxAtOnce = 6)
    val Tvdb = RateGate("TheTVDB", maxAtOnce = 4)
    val TvMaze = RateGate("TVmaze", maxAtOnce = 2)
    val Imdb = RateGate("IMDb", maxAtOnce = 2)
    val Mal = RateGate("MyAnimeList", maxAtOnce = 3)
    val Google = RateGate("Google Translate", maxAtOnce = 3)
    val Jikan = RateGate("Jikan", maxAtOnce = 1)
    val News = RateGate("News", maxAtOnce = 2)
    val MangaDex = RateGate("MangaDex", maxAtOnce = 2)
    val MangaUpdates = RateGate("MangaUpdates", maxAtOnce = 1)
    val Fandom = RateGate("Fandom", maxAtOnce = 2)
}
