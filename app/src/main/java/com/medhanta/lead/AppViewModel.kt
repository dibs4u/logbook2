package com.medhanta.lead

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medhanta.lead.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the "Log saved" page shows. */
data class SavedLog(
    val equipmentId: Long,
    val code: String,
    val name: String,
    val location: String,
    val activity: String,
    val text: String,
    val savedAt: java.time.Instant,
    val needsVerification: Boolean,
)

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
    var lastSaved: SavedLog? = null
    var schema: Map<String, TypeSchema>? = null   // cached per app session

    private val _list = MutableStateFlow(ListUiState())
    val list: StateFlow<ListUiState> = _list

    fun hasPermission(code: String) = me?.permissions?.contains(code) == true
    fun setMe(m: Me) { me = m }

    fun logout() {
        me = null; types = emptyList(); schema = null; selected = null; pendingVoiceText = null
        com.medhanta.lead.net.Net.jwt = null
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.CookieManager.getInstance().flush()
        _list.value = ListUiState()
    }

    // Log types the app offers for quick recording (remarks/checklist/calibration only).
    private val supportedKeys = setOf(
        "general_log", "equipment_cleaning", "area_cleaning", "change_over", "requalification", "calibration"
    )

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

    /** Activity types the current user may record for this equipment kind (supported subset). */
    fun recordableTypes(kind: String): List<LogbookType> =
        types.filter { it.mayRecord && it.appliesTo.contains(kind) && it.key in supportedKeys }
            .sortedBy { if (it.key == "general_log") 0 else 1 }
}
