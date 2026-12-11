package app.flyrecorder.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.R
import app.flyrecorder.data.SettingsRepository
import app.flyrecorder.data.online.KeyVault
import app.flyrecorder.data.online.OnlineError
import app.flyrecorder.data.online.OnlineMode
import app.flyrecorder.data.online.OnlinePolicy
import app.flyrecorder.data.online.OnlineProvider
import app.flyrecorder.data.online.OnlineReader
import app.flyrecorder.data.online.OnlineResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The "Test connection" chip on the Online AI page. */
sealed interface ConnectionState {
    data object NotChecked : ConnectionState
    data object Checking : ConnectionState
    data object Connected : ConnectionState
    data class Failed(val error: OnlineError) : ConnectionState
}

/** Online AI settings (Figma 77:1276, 78:1318). The key goes straight into [KeyVault]; only its masked form comes back. */
class OnlineAiViewModel(
    private val settings: SettingsRepository,
    private val vault: KeyVault,
    private val reader: OnlineReader,
) : ViewModel() {
    /** Masked key per provider ("sk-ant-••••3kF9"), for the providers that have one. */
    private val _masked = MutableStateFlow<Map<OnlineProvider, String>>(emptyMap())
    val masked: StateFlow<Map<OnlineProvider, String>> = _masked.asStateFlow()

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.NotChecked)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private var testJob: Job? = null

    init {
        viewModelScope.launch { refreshMasked() }
    }

    fun setEnabled(on: Boolean) = viewModelScope.launch { settings.setOnlineEnabled(on) }
    fun setMode(mode: OnlineMode) = viewModelScope.launch { settings.setOnlineMode(mode) }

    fun setProvider(p: OnlineProvider) = viewModelScope.launch {
        settings.setOnlineProvider(p)
        resetConnection()
    }

    fun setModel(p: OnlineProvider, model: String) = viewModelScope.launch {
        settings.setOnlineModel(p, model)
        resetConnection()
    }

    fun setBaseUrl(url: String) = viewModelScope.launch {
        settings.setOnlineBaseUrl(url)
        resetConnection()
    }

    fun saveKey(p: OnlineProvider, key: String) = viewModelScope.launch {
        if (key.isBlank()) return@launch
        withContext(Dispatchers.IO) { vault.put(p, key) }
        refreshMasked()
        // A fresh key is worth checking straight away.
        test()
    }

    fun clearKey(p: OnlineProvider) = viewModelScope.launch {
        withContext(Dispatchers.IO) { vault.clear(p) }
        refreshMasked()
        resetConnection()
    }

    fun test() {
        testJob?.cancel()
        testJob = viewModelScope.launch {
            val p = settings.prefs.first().onlineAi
            val key = withContext(Dispatchers.IO) { vault.get(p.provider) }
            // Test the settings as they are, even with the main switch off.
            val config = OnlinePolicy.configFor(p.copy(enabled = true), key)
            if (config == null) {
                _connection.value = ConnectionState.NotChecked
                return@launch
            }
            _connection.value = ConnectionState.Checking
            _connection.value = when (val r = reader.test(config)) {
                is OnlineResult.Ok -> ConnectionState.Connected
                is OnlineResult.Failed -> ConnectionState.Failed(r.error)
            }
        }
    }

    private fun resetConnection() {
        testJob?.cancel()
        _connection.value = ConnectionState.NotChecked
    }

    private suspend fun refreshMasked() {
        _masked.value = withContext(Dispatchers.IO) {
            OnlineProvider.entries.mapNotNull { p -> vault.masked(p)?.let { p to it } }.toMap()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FlyApplication
                val c = app.container
                OnlineAiViewModel(c.settings, c.keyVault, c.onlineReader)
            }
        }
    }
}

/** What went wrong, in a few words; [provider] names who declined ("Claude declined to read it"). */
fun onlineErrorText(context: Context, e: OnlineError, provider: String): String = when (e) {
    OnlineError.InvalidKey -> context.getString(R.string.online_err_invalid_key)
    OnlineError.NoAccess -> context.getString(R.string.online_err_no_access)
    OnlineError.ModelNotFound -> context.getString(R.string.online_err_model)
    OnlineError.RateLimited -> context.getString(R.string.online_err_rate)
    OnlineError.Network -> context.getString(R.string.online_err_network)
    OnlineError.Refused -> context.getString(R.string.online_err_refused, provider)
    OnlineError.BadAnswer -> context.getString(R.string.online_err_bad_answer)
    is OnlineError.Http -> context.getString(R.string.online_err_http, e.code)
}
