package com.mmlab.supercontroller.feature.devices.pad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.devices.PhoneConnectors
import com.mmlab.supercontroller.core.devices.hid.BondedComputer
import com.mmlab.supercontroller.core.devices.hid.HidState
import com.mmlab.supercontroller.core.devices.pad.PadData
import com.mmlab.supercontroller.core.devices.pad.PadMapper
import com.mmlab.supercontroller.core.devices.pad.PadProfile
import com.mmlab.supercontroller.core.devices.pad.PadState
import com.mmlab.supercontroller.core.devices.pad.PadStore
import com.mmlab.supercontroller.core.domain.automation.IdGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PadUiState(
    val data: PadData = PadData(),
    val link: HidState = HidState.Unavailable,
    val computers: List<BondedComputer> = emptyList(),
    val playing: Boolean = false,
) {
    val connected: Boolean get() = link is HidState.Connected
}

/** أحداث صفحة اليد. */
data class PadActions(
    val update: (PadProfile) -> Unit = {},
    val select: (String) -> Unit = {},
    val add: (String) -> Unit = {},
    val delete: (String) -> Unit = {},
    val refresh: () -> Unit = {},
    val visible: () -> Unit = {},
    val connect: (BondedComputer) -> Unit = {},
    val play: (Boolean) -> Unit = {},
    val touch: (PadState) -> Unit = {},
)

@HiltViewModel
class PadViewModel @Inject constructor(private val store: PadStore, private val phone: PhoneConnectors, private val ids: IdGenerator) : ViewModel() {
    private val computers = MutableStateFlow(emptyList<BondedComputer>())
    private val playing = MutableStateFlow(false)
    private val touch = MutableStateFlow(PadState())
    private var loop: Job? = null

    val uiState: StateFlow<PadUiState> = combine(store.data, phone.hid.state, computers, playing) { d, link, pcs, on ->
        PadUiState(d, link, pcs, on)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PadUiState())

    fun update(p: PadProfile) = edit { it.withProfile(p) }

    fun select(id: String) = edit { it.copy(current = id) }

    /** ملف جديد ينسخ الحالي ثم يصير هو المختار. */
    fun add(name: String) = edit { d ->
        val p = d.profile.copy(id = ids.newId(), name = name.trim())
        d.copy(profiles = d.profiles + p, current = p.id)
    }

    fun delete(id: String) = edit { d -> if (d.profiles.size < 2) d else d.copy(profiles = d.profiles.filterNot { it.id == id }, current = "") }

    /** بعد منح إذن Bluetooth: يسجّل الهاتف ويقرأ الأجهزة المقترنة ويعود لآخر كمبيوتر. */
    fun refresh() {
        phone.hid.start()
        computers.value = phone.hid.bonded()
        val last = uiState.value.data.address
        if (last.isNotEmpty() && !uiState.value.connected) viewModelScope.launch { phone.hid.ensure(last) }
    }

    fun connect(c: BondedComputer) {
        edit { it.copy(address = c.address, computer = c.name) }
        viewModelScope.launch { phone.hid.ensure(c.address) }
    }

    fun touch(s: PadState) {
        touch.value = s
    }

    /** أثناء اللعب تُقرأ حالة الأصابع بنبضة ثابتة ويُرسل ما تغيّر. */
    fun play(on: Boolean) {
        playing.value = on
        loop?.cancel()
        if (!on) return
        touch.value = PadState()
        loop = viewModelScope.launch {
            val mapper = PadMapper()
            try {
                while (isActive) {
                    val out = mapper.next(uiState.value.data.profile, touch.value)
                    if (out.isNotEmpty()) phone.hid.send(out)
                    delay(TICK_MS)
                }
            } finally {
                phone.hid.send(mapper.release(uiState.value.data.profile))
            }
        }
    }

    private fun edit(change: (PadData) -> PadData) {
        viewModelScope.launch { store.update(change) }
    }

    private companion object {
        const val TICK_MS = 10L
    }
}
