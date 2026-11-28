package com.nrsuite.pro.logs

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.local.db.RuntimeLogEntity
import com.nrsuite.pro.data.local.db.SessionHistoryEntity
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogsUiState(
    val searchQuery: String = "",
    val selectedCategory: String = "ALL",
    val selectedLevel: String = "ALL",
    val logs: List<RuntimeLogEntity> = emptyList(),
    val sessions: List<SessionHistoryEntity> = emptyList(),
    val exportMessage: String? = null
)

class LogsViewModel(private val container: AppContainer) : ViewModel() {
    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow("ALL")
    private val selectedLevel = MutableStateFlow("ALL")
    private val exportMessage = MutableStateFlow<String?>(null)
    private val json = Json { prettyPrint = true }

    val uiState: StateFlow<LogsUiState> = combine(
        searchQuery,
        selectedCategory,
        selectedLevel,
        container.loggingRepository.logs,
        container.loggingRepository.sessions,
        exportMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val query = values[0] as String
        val cat = values[1] as String
        val lvl = values[2] as String
        @Suppress("UNCHECKED_CAST")
        val allLogs = values[3] as List<RuntimeLogEntity>
        @Suppress("UNCHECKED_CAST")
        val sessions = values[4] as List<SessionHistoryEntity>
        val msg = values[5] as String?

        val filtered = allLogs.filter { entry ->
            val catOk = cat == "ALL" || entry.category == cat
            val lvlOk = lvl == "ALL" || entry.level == lvl
            val queryOk = query.isBlank() ||
                entry.message.contains(query, ignoreCase = true) ||
                entry.details.contains(query, ignoreCase = true) ||
                entry.category.contains(query, ignoreCase = true)
            catOk && lvlOk && queryOk
        }

        LogsUiState(
            searchQuery = query,
            selectedCategory = cat,
            selectedLevel = lvl,
            logs = filtered,
            sessions = sessions,
            exportMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LogsUiState()
    )

    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun setCategory(cat: String) { selectedCategory.value = cat }
    fun setLevel(lvl: String) { selectedLevel.value = lvl }
    fun dismissMessage() { exportMessage.value = null }

    fun exportJsonToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val snapshot = container.loggingRepository.getAllLogsSnapshot()
                val content = json.encodeToString(snapshot)
                withContext(Dispatchers.IO) {
                    container.appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open output stream.")
                }
                container.loggingRepository.log(
                    LogCategory.STORAGE,
                    LogLevel.INFO,
                    "Exported ${snapshot.size} log entries to JSON"
                )
                exportMessage.value = "Exported ${snapshot.size} logs to JSON."
            } catch (e: Exception) {
                exportMessage.value = "JSON export failed: ${e.message}"
            }
        }
    }

    fun exportCsvToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val snapshot = container.loggingRepository.getAllLogsSnapshot()
                val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                val sb = StringBuilder("id,timestamp_iso,category,level,message,details\n")
                for (item in snapshot) {
                    val iso = sdf.format(Date(item.timestamp))
                    val msg = item.message.replace("\"", "\"\"")
                    val det = item.details.replace("\"", "\"\"")
                    sb.append("${item.id},\"$iso\",${item.category},${item.level},\"$msg\",\"$det\"\n")
                }
                withContext(Dispatchers.IO) {
                    container.appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(sb.toString().toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open output stream.")
                }
                container.loggingRepository.log(
                    LogCategory.STORAGE,
                    LogLevel.INFO,
                    "Exported ${snapshot.size} log entries to CSV"
                )
                exportMessage.value = "Exported ${snapshot.size} logs to CSV."
            } catch (e: Exception) {
                exportMessage.value = "CSV export failed: ${e.message}"
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            container.loggingRepository.clearLogs()
            exportMessage.value = "Runtime logs cleared."
        }
    }

    fun clearSessions() {
        viewModelScope.launch {
            container.loggingRepository.clearSessions()
            exportMessage.value = "Session history cleared."
        }
    }
}
