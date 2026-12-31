package com.ggervzsss.gasta.app

import com.ggervzsss.gasta.ledger.Dashboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

/**
 * A small main-thread cache for a single immutable Home snapshot.
 * A tap can start one read while the destination is being composed. Only
 * successful reads return to the cache, never an old result after a restore.
 */
internal class ScreenReads<K : Any, V : Any>(
    private val scope: CoroutineScope,
    private val limit: Int,
    private val load: suspend (Dashboard, K) -> V,
) {
    private var owner: Dashboard? = null
    private val results = linkedMapOf<K, V>()
    private var opening: Pair<K, Deferred<V>>? = null

    fun reset(home: Dashboard) {
        opening?.second?.cancel()
        opening = null
        results.clear()
        owner = home
    }

    fun cached(home: Dashboard, key: K): V? = if (owner === home) results[key] else null

    fun prepare(home: Dashboard, key: K) {
        if (owner !== home || key in results || opening?.first == key) return
        opening?.second?.cancel()
        opening = key to scope.async { fetch(home, key) }
    }

    suspend fun read(home: Dashboard, key: K): V {
        cached(home, key)?.let { return it }
        val task = opening?.takeIf { owner === home && it.first == key }?.second
        if (task == null) return fetch(home, key)
        opening = null
        return try { task.await() } finally { task.cancel() }
    }

    private suspend fun fetch(home: Dashboard, key: K): V {
        val value = withContext(Dispatchers.Default) { load(home, key) }
        if (owner === home) {
            if (opening?.first == key) opening = null
            results[key] = value
            if (results.size > limit) results.remove(results.keys.first())
        }
        return value
    }
}
