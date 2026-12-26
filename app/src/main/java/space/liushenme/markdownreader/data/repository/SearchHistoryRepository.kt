package space.liushenme.markdownreader.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import space.liushenme.markdownreader.data.preferences.readerPreferencesDataStore

internal const val MAX_SEARCH_HISTORY = 12

/** 本机搜索历史只留在本机：此键同时用于在 WebDAV 导出/恢复过滤中排除。 */
internal const val SEARCH_HISTORY_PREF_KEY = "bookshelf_search_history_v1"

/**
 * Put a submitted search term at the front, drop duplicates (case-insensitive) and keep the
 * newest [MAX_SEARCH_HISTORY] items. Trimming only: the actual matching logic also trims.
 */
internal fun updatedSearchHistory(current: List<String>, rawQuery: String): List<String> {
    val query = rawQuery.trim()
    if (query.isEmpty()) return current
    return (listOf(query) + current.filterNot { it.equals(query, ignoreCase = true) })
        .take(MAX_SEARCH_HISTORY)
}

/** 书架「搜索书籍」页的搜索历史；持久化在 DataStore，重启应用后仍保留。 */
@Singleton
class SearchHistoryRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val dataStore = readerPreferencesDataStore(context)
    private val gson = Gson()
    // 写操作不依赖搜索页的 ViewModel：用户点返回 / 结果后立即离开页面时，写入仍会完成。
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val history: Flow<List<String>> = dataStore.data.map { prefs -> decode(prefs[KEY]) }

    fun recordAsync(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        writeScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY] = gson.toJson(updatedSearchHistory(decode(prefs[KEY]), query))
            }
        }
    }

    fun clearAsync() {
        writeScope.launch {
            dataStore.edit { prefs -> prefs.remove(KEY) }
        }
    }

    private fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            gson.fromJson(raw, Array<String>::class.java)?.filterNotNull().orEmpty()
        }.getOrDefault(emptyList())
    }

    private companion object {
        val KEY = stringPreferencesKey(SEARCH_HISTORY_PREF_KEY)
    }
}
