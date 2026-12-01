package app.ubdialer.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ubdialer.core.CallerInfo
import app.ubdialer.core.NumberUtils
import app.ubdialer.core.NumberMeta
import app.ubdialer.core.T9
import app.ubdialer.data.AppContainer
import app.ubdialer.data.db.BlockedNumberEntity
import app.ubdialer.data.db.ReportTypes
import app.ubdialer.data.db.SourceEntity
import app.ubdialer.data.db.UserReportEntity
import app.ubdialer.data.settings.AppSettings
import app.ubdialer.data.update.SourceUpdate
import app.ubdialer.data.update.UpdateScheduler
import app.ubdialer.system.CallKind
import app.ubdialer.system.CallRecord
import app.ubdialer.system.ContactItem
import app.ubdialer.system.SimOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val KEEP = 5_000L

// ---------------------------------------------------------------- Contacts

class ContactsViewModel(private val c: AppContainer) : ViewModel() {
    private val trigger = MutableStateFlow(0)
    val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val all: StateFlow<List<ContactItem>> = trigger
        .flatMapLatest { c.contacts.observe() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    val visible: StateFlow<List<ContactItem>> = combine(all, query) { list, q ->
        val text = q.trim()
        if (text.isEmpty()) list else {
            val digits = NumberUtils.clean(text)
            list.filter { item ->
                item.name.contains(text, ignoreCase = true) ||
                    (digits.length >= 2 && item.numbers.any { n ->
                        NumberUtils.clean(n.number).contains(digits)
                    })
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    val favourites: StateFlow<List<ContactItem>> = all
        .map { l -> l.filter { it.starred } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    fun refresh() {
        trigger.update { it + 1 }
    }

    fun setStarred(contact: ContactItem, starred: Boolean) {
        viewModelScope.launch { c.contacts.setStarred(contact.contactId, starred) }
    }

    fun delete(contact: ContactItem, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = c.contacts.delete(contact.lookupKey)
            done(ok)
        }
    }

    fun find(contactId: Long): ContactItem? = all.value.firstOrNull { it.contactId == contactId }
}

// ---------------------------------------------------------------- History

enum class HistoryFilter(val label: String) {
    ALL("All"), MISSED("Missed"), INCOMING("Incoming"), OUTGOING("Outgoing"), REJECTED("Rejected")
}

class HistoryViewModel(private val c: AppContainer) : ViewModel() {
    private val trigger = MutableStateFlow(0)
    val filter = MutableStateFlow(HistoryFilter.ALL)
    val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val records: StateFlow<List<CallRecord>> = trigger
        .flatMapLatest { c.callLog.observe() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    val visible: StateFlow<List<CallRecord>> = combine(records, filter, query) { list, f, q ->
        val text = q.trim()
        val digits = NumberUtils.clean(text)
        list.filter { r ->
            val kindOk = when (f) {
                HistoryFilter.ALL -> true
                HistoryFilter.MISSED -> r.kind == CallKind.MISSED
                HistoryFilter.INCOMING -> r.kind == CallKind.INCOMING
                HistoryFilter.OUTGOING -> r.kind == CallKind.OUTGOING
                HistoryFilter.REJECTED -> r.kind == CallKind.REJECTED || r.kind == CallKind.BLOCKED
            }
            val textOk = text.isEmpty() ||
                (r.cachedName?.contains(text, ignoreCase = true) == true) ||
                (digits.length >= 2 && NumberUtils.clean(r.number).contains(digits))
            kindOk && textOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    fun refresh() {
        trigger.update { it + 1 }
    }

    fun delete(record: CallRecord) {
        viewModelScope.launch { c.callLog.delete(record.id) }
    }

    fun clearAll() {
        viewModelScope.launch { c.callLog.clearAll() }
    }

    fun markMissedRead() {
        viewModelScope.launch { c.callLog.markMissedRead() }
    }
}

// ---------------------------------------------------------------- Dial pad

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DialerViewModel(private val c: AppContainer, contacts: ContactsViewModel) : ViewModel() {
    val digits = MutableStateFlow("")
    val region = MutableStateFlow("US")

    init {
        viewModelScope.launch { region.value = c.region.current() }
    }

    val formatted: StateFlow<String> = combine(digits, region) { d, r -> format(d, r) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), "")

    val suggestions: StateFlow<List<ContactItem>> = combine(digits, contacts.all) { d, list ->
        if (d.length < 2 || d.startsWith("+") || NumberUtils.isDialCode(d)) emptyList()
        else list.filter { item ->
            T9.matchesName(item.name, d) ||
                item.numbers.any { NumberUtils.clean(it.number).contains(d) }
        }.take(6)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    val info: StateFlow<CallerInfo?> = combine(digits, region, c.identityCache.version) { d, r, _ -> d to r }
        .debounce(150)
        .mapLatest { (d, r) ->
            if (d.length < 3 || NumberUtils.isDialCode(d)) null else c.identity.identify(d, r)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), null)

    fun press(ch: Char) {
        digits.update { current ->
            when {
                ch == '+' && current.isNotEmpty() -> current
                current.length >= 32 -> current
                else -> current + ch
            }
        }
    }

    fun backspace() {
        digits.update { it.dropLast(1) }
    }

    fun clear() {
        digits.value = ""
    }

    fun set(number: String) {
        digits.value = NumberUtils.cleanDialString(number)
    }

    private fun format(d: String, r: String): String {
        if (d.isEmpty() || NumberUtils.isDialCode(d)) return d
        return try {
            val f = c.numberInfo.newFormatter(r)
            var out = d
            for (ch in d) out = f.inputDigit(ch)
            out
        } catch (_: Exception) {
            d
        }
    }

    /** True when the typed number is long enough to judge and Android's number rules say it cannot exist. */
    fun looksInvalid(d: String, info: CallerInfo?): Boolean =
        d.length >= 5 && !NumberUtils.isDialCode(d) && info != null && !info.meta.possible
}

// ---------------------------------------------------------------- Number lookup

@OptIn(ExperimentalCoroutinesApi::class)
class LookupViewModel(private val c: AppContainer) : ViewModel() {
    val input = MutableStateFlow("")
    val region = MutableStateFlow("US")

    init {
        viewModelScope.launch { region.value = c.region.current() }
    }

    val result: StateFlow<CallerInfo?> = combine(input, region, c.identityCache.version) { i, r, _ -> i to r }
        .mapLatest { (i, r) ->
            if (NumberUtils.clean(i).isEmpty()) null else c.identity.identify(i, r)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), null)

    fun regions(): List<String> = c.numberInfo.regions().map { it.code }.filter { it != "001" }
    fun regionName(code: String) = c.numberInfo.countryName(code)
    fun callingCode(code: String) = c.numberInfo.callingCodeFor(code)

    suspend fun priority(): List<String> = c.settings.settings.first().priorityCountries

    fun block(number: String) = launchInvalidate { c.identity.block(number, region.value) }
    fun unblock(number: String) = launchInvalidate { c.identity.unblock(number, region.value) }

    fun report(number: String, type: String, category: String?, note: String?, name: String?) =
        launchInvalidate { c.identity.report(number, region.value, type, category, note, name) }

    fun saveLabel(number: String, name: String) =
        launchInvalidate { c.identity.saveLabel(number, region.value, name) }

    private fun launchInvalidate(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            c.identityCache.invalidate()
        }
    }

    companion object {
        val CATEGORIES = listOf("Spam", "Scam", "Telemarketing", "Robocall", "Other")
    }
}

// ---------------------------------------------------------------- Settings and data

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val sources: StateFlow<List<SourceEntity>> = c.database.spamDao().observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())
    val entryCount: StateFlow<Int> = c.database.spamDao().observeEntryCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), 0)
    val blocked: StateFlow<List<BlockedNumberEntity>> = c.database.userDao().observeBlocked()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())
    val reports: StateFlow<List<UserReportEntity>> = c.database.userDao().observeReports()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP), emptyList())

    val updating = MutableStateFlow(false)
    val updateMessages = MutableStateFlow<List<String>>(emptyList())
    val sims = MutableStateFlow<List<SimOption>>(emptyList())

    fun loadSims() {
        sims.value = c.sims.list()
    }

    fun regionName(code: String) = c.numberInfo.countryName(code)
    fun regions(): List<String> = c.numberInfo.regions().map { it.code }.filter { it != "001" }

    fun setTheme(mode: app.ubdialer.core.ThemeMode) = viewModelScope.launch { c.settings.setTheme(mode) }
    fun setDefaultSim(id: String?) = viewModelScope.launch { c.settings.setDefaultSim(id) }
    fun setCallerId(on: Boolean) = viewModelScope.launch { c.settings.setCallerId(on) }
    fun setSpamWarnings(on: Boolean) = viewModelScope.launch { c.settings.setSpamWarnings(on) }
    fun setAutoBlock(mode: app.ubdialer.core.AutoBlockMode) = viewModelScope.launch { c.settings.setAutoBlock(mode) }
    fun setPriority(codes: List<String>) = viewModelScope.launch { c.settings.setPriorityCountries(codes) }

    fun setAutoUpdates(on: Boolean) = viewModelScope.launch {
        c.settings.setAutoUpdates(on)
        UpdateScheduler.apply(c.app, on, settings.value.wifiOnly)
    }

    fun setWifiOnly(on: Boolean) = viewModelScope.launch {
        c.settings.setWifiOnly(on)
        UpdateScheduler.apply(c.app, settings.value.autoUpdates, on)
    }

    fun updateNow() {
        if (updating.value) return
        viewModelScope.launch {
            updating.value = true
            val results = c.updater.updateAll()
            updateMessages.value = results.map { r ->
                val name = app.ubdialer.data.update.SpamSources.all.firstOrNull { it.id == r.sourceId }?.name ?: r.sourceId
                when (r) {
                    is SourceUpdate.Updated -> "$name: updated, ${r.count} entries."
                    is SourceUpdate.NotModified -> "$name: already up to date."
                    is SourceUpdate.Unchanged -> "$name: downloaded, nothing changed."
                    is SourceUpdate.Failed -> "$name: not updated. ${r.message}"
                }
            }
            c.identityCache.invalidate()
            updating.value = false
        }
    }

    fun unblock(number: String) = viewModelScope.launch {
        c.database.userDao().unblock(number)
        c.identityCache.invalidate()
    }

    fun block(number: String, region: String) = viewModelScope.launch {
        c.identity.block(number, region)
        c.identityCache.invalidate()
    }

    fun blockWithDefaultRegion(number: String) {
        if (number.isBlank()) return
        viewModelScope.launch {
            c.identity.block(number, c.region.current())
            c.identityCache.invalidate()
        }
    }

    fun deleteReport(id: Long) = viewModelScope.launch {
        c.database.userDao().deleteReport(id)
        c.identityCache.invalidate()
    }

    fun clearMyData() = viewModelScope.launch {
        val dao = c.database.userDao()
        dao.clearReports(); dao.clearLabels(); dao.clearBlocked()
        c.identityCache.invalidate()
    }

    suspend fun defaultRegion(): String = c.region.current()
}

/** Used by screens that only need to look a number up (history rows, home cards). */
class IdentityViewModel(val c: AppContainer) : ViewModel() {
    val version = c.identityCache.version
    suspend fun info(number: String): CallerInfo = c.identityCache.get(number)
    fun meta(number: String, region: String): NumberMeta = c.numberInfo.analyze(number, region)
    @Suppress("unused") val reportTypes = ReportTypes
}
