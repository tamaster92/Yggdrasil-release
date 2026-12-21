package dev.yggdrasil.core.data.ra

import dev.yggdrasil.core.data.db.RaProgressDao
import dev.yggdrasil.core.data.db.RaProgressEntity
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Keeps the person's RetroAchievements progress in the database and refreshes it politely. */
class RaProgressStore(
    private val dao: RaProgressDao,
    private val source: RaProgressSource,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pauseMs: Long = CALL_GAP_MS,
) {
    /** The cached progress for a game, or null when it has never been fetched. */
    suspend fun cached(raGameId: Int): RaProgress? = dao.byId(raGameId)?.let { decode(it) }

    /**
     * Fetches a game's progress unless a cached copy is newer than [maxAgeMs]. Returns the fresh or cached copy, or null when
     * there is nothing cached and the fetch failed. A failed fetch keeps whatever was cached.
     */
    suspend fun refresh(
        raGameId: Int,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    ): RaProgress? {
        val have = cached(raGameId)
        if (have != null && clock() - have.fetchedAt < maxAgeMs) return have
        val fresh = source.progress(raGameId) ?: return have
        val stamped = fresh.copy(fetchedAt = clock())
        dao.put(encode(stamped))
        return stamped
    }

    /** Refreshes many games one after another, with a gap between calls. Returns how many were fetched or already fresh. */
    suspend fun refreshAll(
        raGameIds: List<Int>,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ): Int {
        var done = 0
        for ((i, id) in raGameIds.withIndex()) {
            progress(i + 1, raGameIds.size)
            val wasFresh = cached(id)?.let { clock() - it.fetchedAt < maxAgeMs } ?: false
            if (!wasFresh && i > 0) delay(pauseMs)
            if (refresh(id, maxAgeMs) != null) done++
        }
        return done
    }

    companion object {
        const val DEFAULT_MAX_AGE_MS = 10 * 60 * 1000L
        private const val CALL_GAP_MS = 1_100L

        fun encode(p: RaProgress): RaProgressEntity =
            RaProgressEntity(
                raGameId = p.raGameId,
                title = p.title,
                total = p.total,
                earned = p.earned,
                points = p.totalPoints,
                earnedPoints = p.earnedPoints,
                achievementsJson =
                    JSONArray(
                        p.achievements.map {
                            JSONObject()
                                .put("id", it.id).put("title", it.title).put("description", it.description)
                                .put("points", it.points).put("badge", it.badge).put("earnedAt", it.earnedAt).put("hardcore", it.hardcore)
                        },
                    ).toString(),
                fetchedAt = p.fetchedAt,
            )

        fun decode(row: RaProgressEntity): RaProgress? =
            try {
                val array = JSONArray(row.achievementsJson)
                val list =
                    (0 until array.length()).map { i ->
                        val o = array.getJSONObject(i)
                        RaAchievement(
                            o.getInt("id"),
                            o.getString("title"),
                            o.getString("description"),
                            o.getInt("points"),
                            o.getString("badge"),
                            o.getLong("earnedAt"),
                            o.getBoolean("hardcore"),
                        )
                    }
                RaProgress(row.raGameId, row.title, list, row.fetchedAt)
            } catch (_: JSONException) {
                null
            }
    }
}
