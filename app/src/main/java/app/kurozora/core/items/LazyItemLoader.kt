package app.kurozora.core.items

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.shared.logging.KurozoraLogger

/**
 * Type-safe lazy item loader with debounced batch hydration.
 *
 * Unlike naive implementations that cancel an in-flight network request inside the debounce job,
 * this loader strictly separates [debounceJob] (batching window only) from independent batch
 * [activeFetchJobs] and tracks [inFlightIds] so fast scrolling never drops already-dispatched batches.
 */
class LazyItemLoader<T : Any>(
    private val scope: CoroutineScope,
    private val fetchByIds: suspend (List<String>) -> Map<String, T>,
    private val itemId: (T) -> String,
    private val debounceMillis: Long = 180L,
    private val chunkSize: Int = 25,
) {
    private val lock = Any()

    private val _items = MutableStateFlow<Map<String, T>>(emptyMap())
    val items: StateFlow<Map<String, T>> = _items.asStateFlow()

    private val _loadingIds = MutableStateFlow<Set<String>>(emptySet())
    val loadingIds: StateFlow<Set<String>> = _loadingIds.asStateFlow()

    private val pending = LinkedHashSet<String>()
    private val inFlightIds = HashSet<String>()
    private val activeFetchJobs = HashSet<Job>()
    private var debounceJob: Job? = null

    fun request(id: String) {
        if (id.isBlank()) return
        val shouldSchedule = synchronized(lock) {
            if (_items.value.containsKey(id) || id in inFlightIds || id in pending) {
                false
            } else {
                pending.add(id)
                _loadingIds.update { it + id }
                true
            }
        }
        if (shouldSchedule) {
            scheduleFlush()
        }
    }

    fun requestMany(ids: Collection<String>, immediate: Boolean = false) {
        if (ids.isEmpty()) return
        val added = synchronized(lock) {
            val currentItems = _items.value
            val toLoad = ids.filter { id ->
                id.isNotBlank() && !currentItems.containsKey(id) && id !in inFlightIds && id !in pending
            }
            if (toLoad.isEmpty()) {
                emptyList()
            } else {
                pending.addAll(toLoad)
                _loadingIds.update { it + toLoad }
                toLoad
            }
        }
        if (added.isNotEmpty()) {
            if (immediate) {
                synchronized(lock) {
                    debounceJob?.cancel()
                    debounceJob = null
                }
                dispatchPendingBatches()
            } else {
                scheduleFlush()
            }
        }
    }

    /**
     * Immediately inserts or updates a single item in the cache (e.g., after a local mutation
     * such as library status, favorite, or watch status toggle).
     */
    fun upsert(item: T) {
        upsert(itemId(item), item)
    }

    /**
     * Immediately inserts or updates a single item under an explicit [id].
     */
    fun upsert(id: String, item: T) {
        if (id.isBlank()) return
        synchronized(lock) {
            pending.remove(id)
            _items.update { it + (id to item) }
            _loadingIds.update { it - id }
        }
    }

    /**
     * Immediately inserts or updates multiple items (e.g., preloaded direct-object pages)
     * without wiping previously cached entries.
     */
    fun upsertAll(items: Collection<T>) {
        if (items.isEmpty()) return
        upsertAll(items.associateBy(itemId))
    }

    /**
     * Immediately inserts or updates a map of items without wiping previously cached entries.
     */
    fun upsertAll(items: Map<String, T>) {
        if (items.isEmpty()) return
        synchronized(lock) {
            pending.removeAll(items.keys)
            _items.update { it + items }
            _loadingIds.update { it - items.keys }
        }
    }

    fun replaceAll(items: Map<String, T>) {
        synchronized(lock) {
            pending.removeAll(items.keys)
            _items.value = items
            _loadingIds.update { it - items.keys }
        }
    }

    fun remove(id: String) {
        synchronized(lock) {
            pending.remove(id)
            _items.update { it - id }
            _loadingIds.update { it - id }
        }
    }

    /**
     * Resets all cached items and cancels pending/in-flight work (e.g., on full screen refresh or source switch).
     */
    fun clear() {
        val jobsToCancel = synchronized(lock) {
            debounceJob?.cancel()
            debounceJob = null
            pending.clear()
            inFlightIds.clear()
            val copy = activeFetchJobs.toList()
            activeFetchJobs.clear()
            _items.value = emptyMap()
            _loadingIds.value = emptySet()
            copy
        }
        jobsToCancel.forEach { it.cancel() }
    }

    private fun scheduleFlush() {
        synchronized(lock) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                if (debounceMillis > 0L) delay(debounceMillis)
                dispatchPendingBatches()
            }
        }
    }

    private fun dispatchPendingBatches() {
        val batchIds = synchronized(lock) {
            if (pending.isEmpty()) return
            val snapshot = pending.toList()
            pending.clear()
            inFlightIds.addAll(snapshot)
            snapshot
        }

        val effectiveChunkSize = chunkSize.coerceAtLeast(1)
        batchIds.chunked(effectiveChunkSize).forEach { chunk ->
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val loaded = fetchByIds(chunk)
                    if (loaded.isNotEmpty()) {
                        // Do not clobber newer local mutations if an item was already upserted?
                        // Actually, merge fetched values into cache (fetched items are fresh from server).
                        _items.update { current -> current + loaded }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KurozoraLogger.error("[LazyItemLoader]", "Batch fetch failed (${chunk.size} ids)", e)
                } finally {
                    synchronized(lock) {
                        inFlightIds.removeAll(chunk.toSet())
                        _loadingIds.update { current ->
                            val stillPending = pending.intersect(chunk.toSet())
                            current - (chunk.toSet() - stillPending)
                        }
                    }
                }
            }
            synchronized(lock) {
                activeFetchJobs.add(job)
            }
            job.invokeOnCompletion {
                synchronized(lock) {
                    activeFetchJobs.remove(job)
                }
            }
            job.start()
        }
    }
}
