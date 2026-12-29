package eu.kanade.tachiyomi.ui.rankings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetLibraryManga
import java.io.IOException

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class RankingsViewModel(
    private val getLibraryManga: GetLibraryManga,
    private val historyRepository: HistoryRepository,
) : ViewModel() {

    enum class SortBy { CHAPTERS, HOURS }

    data class Item(
        val title: String,
        val chapters: Long,
        val hours: Double,
        val readers: Long = 0,
        val mangaUrl: String = "",
        val sourceId: Long = 0,
    )

    data class State(
        val isGlobal: Boolean = false,
        val sortBy: SortBy = SortBy.CHAPTERS,
        val isLoading: Boolean = true,
        val items: List<Item> = emptyList(),
        val error: String? = null,
        val globalConfigured: Boolean = BuildConfig.SUPABASE_URL.isNotBlank() &&
            BuildConfig.SUPABASE_ANON_KEY.isNotBlank(),
    )

    private val client = OkHttpClient()
    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun showLocal() {
        mutableState.value = mutableState.value.copy(isGlobal = false, error = null)
        refresh()
    }

    fun showGlobal() {
        mutableState.value = mutableState.value.copy(isGlobal = true, error = null)
        refresh()
    }

    fun setSort(sortBy: SortBy) {
        mutableState.value = mutableState.value.copy(sortBy = sortBy)
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val current = mutableState.value
            mutableState.value = current.copy(isLoading = true, error = null)
            try {
                val items = withContext(Dispatchers.IO) {
                    if (current.isGlobal) loadGlobal(current.sortBy) else loadLocal(current.sortBy)
                }
                mutableState.value = mutableState.value.copy(isLoading = false, items = items, error = null)
            } catch (e: Exception) {
                mutableState.value = mutableState.value.copy(
                    isLoading = false,
                    items = emptyList(),
                    error = e.message ?: "Unable to load rankings",
                )
            }
        }
    }

    private suspend fun loadLocal(sortBy: SortBy): List<Item> {
        val library = getLibraryManga.await()
        if (library.isEmpty()) return emptyList()
        val historyByManga = historyRepository.getHistoryByMangaIds(library.map { it.id })
        return library.map { entry ->
            val durationMillis = historyByManga[entry.id].orEmpty().sumOf { it.readDuration.coerceAtLeast(0L) }
            Item(
                title = entry.manga.title,
                chapters = entry.readCount,
                hours = durationMillis.toDouble() / 3_600_000.0,
                mangaUrl = entry.manga.url,
                sourceId = entry.manga.source,
            )
        }.sortedWith(
            if (sortBy == SortBy.CHAPTERS) {
                compareByDescending<Item> { it.chapters }.thenBy { it.title.lowercase() }
            } else {
                compareByDescending<Item> { it.hours }.thenBy { it.title.lowercase() }
            },
        ).take(100)
    }

    private fun loadGlobal(sortBy: SortBy): List<Item> {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val anonKey = BuildConfig.SUPABASE_ANON_KEY
        if (baseUrl.isBlank() || anonKey.isBlank()) {
            throw IOException("Global rankings need Supabase setup. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties.")
        }

        val payload = JSONObject()
            .put("p_sort", if (sortBy == SortBy.HOURS) "hours" else "chapters")
            .put("p_limit", 100)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("$baseUrl/rest/v1/rpc/get_global_manga_rankings")
            .post(payload)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Supabase returned HTTP ${response.code}. Check the project URL, key, and SQL migrations.")
            }
            val json = JSONArray(response.body?.string().orEmpty())
            return buildList {
                for (index in 0 until json.length()) {
                    val row = json.getJSONObject(index)
                    add(
                        Item(
                            title = row.optString("title", "Unknown title"),
                            chapters = row.optLong("chapters_read", 0),
                            hours = row.optDouble("reading_hours", 0.0),
                            readers = row.optLong("reader_count", 0),
                            mangaUrl = row.optString("manga_url", ""),
                            sourceId = row.optLong("source_id", 0),
                        ),
                    )
                }
            }
        }
    }
}
