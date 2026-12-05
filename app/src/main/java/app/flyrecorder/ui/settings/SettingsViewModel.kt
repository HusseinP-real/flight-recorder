package app.flyrecorder.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.ClockFormat
import app.flyrecorder.data.DistanceUnit
import app.flyrecorder.data.SettingsRepository
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.ThemeSeed
import kotlinx.coroutines.launch

/** Writes Settings; the screen reads the current values from LocalPrefs. */
class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    fun setSeed(v: ThemeSeed) = viewModelScope.launch { settings.setSeed(v) }
    fun setDarkMode(v: DarkMode) = viewModelScope.launch { settings.setDarkMode(v) }
    fun setDistance(v: DistanceUnit) = viewModelScope.launch { settings.setDistance(v) }
    fun setClock(v: ClockFormat) = viewModelScope.launch { settings.setClock(v) }

    companion object {
        val Factory = viewModelFactory {
            initializer { SettingsViewModel((this[APPLICATION_KEY] as FlyApplication).container.settings) }
        }
    }
}
