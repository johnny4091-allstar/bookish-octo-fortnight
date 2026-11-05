package com.example.paintracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.paintracker.data.PainStore
import com.example.paintracker.domain.HistoryFilters
import com.example.paintracker.domain.PainData
import com.example.paintracker.domain.PainRecord
import com.example.paintracker.domain.RecordDraft
import com.example.paintracker.domain.Reflection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class Tab { Record, History, Reflect, Reports }

class PainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PainStore(File(app.filesDir, "pain-data.json"))
    private val saveLock = Mutex()

    private val _data = MutableStateFlow(PainData())
    val data: StateFlow<PainData> = _data.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _tab = MutableStateFlow(Tab.Record)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _draft = MutableStateFlow(RecordDraft(occurredAt = System.currentTimeMillis()))
    val draft: StateFlow<RecordDraft> = _draft.asStateFlow()

    private val _filters = MutableStateFlow(HistoryFilters())
    val filters: StateFlow<HistoryFilters> = _filters.asStateFlow()

    init {
        viewModelScope.launch {
            val loadedData = withContext(Dispatchers.IO) { store.load() }
            _data.value = loadedData
            _loaded.value = true
        }
    }

    fun selectTab(tab: Tab) {
        _tab.value = tab
    }

    fun updateDraft(transform: (RecordDraft) -> RecordDraft) = _draft.update(transform)

    fun updateFilters(filters: HistoryFilters) {
        _filters.value = filters
    }

    /** Saves the draft as a new record. Returns false (and jumps to the locations step) if no location was picked. */
    fun saveDraft(): Boolean {
        val d = _draft.value
        if (d.locations.isEmpty()) {
            _draft.value = d.copy(step = 1)
            return false
        }
        val record = d.toRecord(UUID.randomUUID().toString())
        mutate { it.copy(records = (it.records + record).sortedByDescending { r -> r.occurredAt }) }
        _draft.value = RecordDraft(occurredAt = System.currentTimeMillis())
        _tab.value = Tab.History
        return true
    }

    fun deleteRecord(id: String): PainRecord? {
        val record = _data.value.records.find { it.id == id } ?: return null
        mutate { it.copy(records = it.records.filterNot { r -> r.id == id }) }
        return record
    }

    fun restoreRecord(record: PainRecord) {
        mutate { it.copy(records = (it.records + record).sortedByDescending { r -> r.occurredAt }) }
    }

    fun addReflection(date: String, rating: String, functionLevel: Int, notes: String) {
        val reflection = Reflection(UUID.randomUUID().toString(), date, rating, functionLevel, notes.trim())
        mutate { it.copy(reflections = (it.reflections + reflection).sortedByDescending { r -> r.date }) }
    }

    fun deleteReflection(id: String): Reflection? {
        val reflection = _data.value.reflections.find { it.id == id } ?: return null
        mutate { it.copy(reflections = it.reflections.filterNot { r -> r.id == id }) }
        return reflection
    }

    fun restoreReflection(reflection: Reflection) {
        mutate { it.copy(reflections = (it.reflections + reflection).sortedByDescending { r -> r.date }) }
    }

    private fun mutate(transform: (PainData) -> PainData) {
        _data.update(transform)
        viewModelScope.launch(Dispatchers.IO) {
            // Always write the latest snapshot, so overlapping saves end with the newest data on disk.
            saveLock.withLock { store.save(_data.value) }
        }
    }
}
