package me.rerere.rikkahub.ui.hooks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.StateFlow
import me.rerere.asr.ASRState

@Composable
fun rememberCustomAsrState(): CustomAsrState {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val notes = remember(context, scope) { LocalVoiceNote(context, scope) }
    DisposableEffect(notes) { onDispose { notes.dispose() } }
    return notes
}

interface CustomAsrState {
    val state: StateFlow<ASRState>
    // A caller may own the error event instead of retaining it in the activity state.
    fun begin(onError: ((String) -> Unit)? = null): Boolean
    fun finish(deliver: (String, String) -> Unit)
    fun cancel()
}
