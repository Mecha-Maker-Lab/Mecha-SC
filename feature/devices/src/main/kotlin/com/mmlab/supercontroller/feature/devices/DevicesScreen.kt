package com.mmlab.supercontroller.feature.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DevicesViewModel @Inject constructor(hub: Optional<DeviceHub>) : ViewModel() {
    private val hub = hub.getOrNull()
    val uiState = (this.hub?.devices ?: flowOf(emptyList())).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    fun power(d: Device, on: Boolean) {
        viewModelScope.launch { hub?.power(d.id, on) }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}

/** أجهزتي: القائمة مع مفتاح تشغيل لكل جهاز. */
@Composable
fun DevicesRoute(onBack: () -> Unit, viewModel: DevicesViewModel = hiltViewModel()) {
    val devices by viewModel.uiState.collectAsStateWithLifecycle()
    val c = Oz.colors
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(R.string.dv_title), onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (devices.isEmpty()) item { Text(stringResource(R.string.dv_empty), style = MaterialTheme.typography.bodyLarge, color = c.ink) }
            items(devices, key = { it.id }) { d ->
                RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
                    Text(d.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                    if (d.room.isNotBlank()) Text(d.room, color = c.inkMuted)
                    d.on?.let { on -> Switch(on, { viewModel.power(d, it) }, enabled = d.reachable) }
                }
            }
        }
    }
}
