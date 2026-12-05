package com.medhanta.lead

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medhanta.lead.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ListUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val equipment: List<Equipment> = emptyList(),
    val statuses: Map<Long, Status> = emptyMap(),
)

class AppViewModel : ViewModel() {

    var me: Me? = null; private set
    var types: List<LogbookType> = emptyList(); private set
    var selected: Equipment? = null
    var pendingVoiceText: String? = null   // handed from the voice screen to the log form

    private val _list = MutableStateFlow(ListUiState())
    val list: StateFlow<ListUiState> = _list

    fun hasPermission(code: String) = me?.permissions?.contains(code) == true

    fun loadAll() {
        _list.value = _list.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                me = Repo.me()
                if (types.isEmpty()) types = Repo.logbookTypes()
                val eq = Repo.equipment()
                val st = Repo.statuses()
                _list.value = ListUiState(loading = false, equipment = eq, statuses = st)
            } catch (e: Exception) {
                _list.value = _list.value.copy(loading = false, error = e.message ?: "Could not load equipment.")
            }
        }
    }

    fun select(e: Equipment) { selected = e }

    fun typeFor(key: String): LogbookType? = types.firstOrNull { it.key == key }

    /** Activity types the current user may record for this equipment kind. */
    fun recordableTypes(kind: String): List<LogbookType> =
        types.filter { it.mayRecord && it.appliesTo.contains(kind) && it.key != "voice_notes" && it.key != "breakdown_advice" }
}
