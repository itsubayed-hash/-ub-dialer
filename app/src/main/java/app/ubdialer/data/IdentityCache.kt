package app.ubdialer.data

import app.ubdialer.core.CallerInfo
import app.ubdialer.system.RegionProvider
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Remembers lookups while a list is on screen. Cleared whenever the user's block list or reports change. */
class IdentityCache(
    private val identity: IdentityService,
    private val region: RegionProvider
) {
    private val map = ConcurrentHashMap<String, CallerInfo>()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    suspend fun regionCode(): String = region.current()

    suspend fun get(number: String): CallerInfo {
        map[number]?.let { return it }
        val info = identity.identify(number, region.current())
        map[number] = info
        return info
    }

    fun invalidate() {
        map.clear()
        _version.update { it + 1 }
    }
}
