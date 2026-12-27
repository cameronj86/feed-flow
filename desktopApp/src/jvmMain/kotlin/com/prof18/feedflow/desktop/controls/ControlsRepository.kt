package com.prof18.feedflow.desktop.controls

import co.touchlab.kermit.Logger
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Reads `controls.conf`, creating it with the defaults the first time. */
internal class ControlsRepository(
    private val dispatcherProvider: DispatcherProvider,
    val file: File = File(configHome(), "feedflow/controls.conf"),
) {
    private val controlsMutableState = MutableStateFlow(Controls.Default)
    val controls: StateFlow<Controls> = controlsMutableState.asStateFlow()

    suspend fun reload() = withContext(dispatcherProvider.io) {
        try {
            if (!file.exists()) {
                file.parentFile.mkdirs()
                file.writeText(DEFAULT_CONTROLS_FILE)
            }
            controlsMutableState.value = parseControls(file.readText())
        } catch (e: IOException) {
            Logger.e("Couldn't read ${file.path}, keeping the current controls", e)
        }
    }
}

// A Flatpak sets XDG_CONFIG_HOME to its own folder under ~/.var/app.
private fun configHome(): File =
    System.getenv("XDG_CONFIG_HOME")?.takeIf(String::isNotBlank)?.let(::File)
        ?: File(System.getProperty("user.home"), ".config")
