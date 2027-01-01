package me.rerere.rikkahub.ui.pages.chat

import org.koin.compose.koinInject
import me.rerere.tts.provider.TTSManager
import me.rerere.rikkahub.service.OrbisVoiceCallPreflight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.ui.UIMessagePart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getSelectedTTSProvider
import me.rerere.tts.provider.TTSProviderSetting
import me.rerere.rikkahub.ui.components.ui.permission.PermissionManager
import me.rerere.rikkahub.ui.components.ui.permission.PermissionRecordAudio
import me.rerere.rikkahub.ui.components.ui.permission.rememberPermissionState
import me.rerere.rikkahub.ui.context.LocalASRState
import me.rerere.rikkahub.ui.context.LocalTTSState
import me.rerere.rikkahub.ui.context.LocalToaster

/** Lives above adaptive drawer branches, so resizing does not recreate the voice session. */
@Composable
fun rememberVoiceModeStarter(vm: ChatVM, settings: Settings): () -> Unit {
    val context = LocalContext.current.applicationContext
    val asr = LocalASRState.current
    val tts = LocalTTSState.current
    val toaster = LocalToaster.current
    val permission = rememberPermissionState(PermissionRecordAudio)
    PermissionManager(permission)
    val voice = vm.voiceSession
    val host = vm.callHost
    val manager = koinInject<TTSManager>()
    val diagnostic by host.diagnostic.collectAsStateWithLifecycle()
    val selected = settings.getSelectedTTSProvider() as? TTSProviderSetting.MiniMax
    val state by voice.state.collectAsStateWithLifecycle()
    var folded by remember(vm) { mutableStateOf(false) }
    var setup by remember(vm) { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(host, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) host.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            host.stop()
        }
    }

    fun blocked(): String? = when {
        vm.currentChatModel.value == null -> context.getString(R.string.chat_page_voice_select_model)
        asr.state.value.isRecording -> context.getString(R.string.chat_page_voice_finish_dictation)
        vm.messageQueue.value.messages.isNotEmpty() || vm.conversationJob.value?.isActive == true -> "请等当前回复结束再拨打"
        vm.conversation.value.currentMessages.any { message ->
            message.parts.any { it is UIMessagePart.Tool && it.isPending }
        } -> context.getString(R.string.chat_page_voice_pending_tools)
        else -> null
    }

    val preflight = if (setup) OrbisVoiceCallPreflight.firstFailure(settings, vm.assistant.value) else null
    if (setup) {
        AlertDialog(
            onDismissRequest = { setup = false },
            title = { Text("打电话") },
            text = { Text("手机本地识别，沿用当前会话和 MiniMax 音色。聊天里只留通话摘要，长通话和挂断时会用当前模型总结。切到后台会结束通话。" + listOfNotNull(preflight?.explanation, diagnostic).joinToString( "\n", prefix = "\n")) },
            confirmButton = {
                TextButton(onClick = {
                    val reason = blocked()
                    when {
                        preflight != null -> toaster.show(message = preflight.explanation)
                        reason != null -> toaster.show(message = reason)
                        selected == null || selected.apiKey.isBlank() || selected.voiceId.isBlank() || !selected.baseUrl.startsWith("https://") ->
                            toaster.show(message = "请先在语音设置里选好 MiniMax 和音色")
                        !permission.allRequiredPermissionsGranted -> permission.requestPermissions()
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> {
                            setup = false
                            tts.stop()
                            folded = false
                            host.start(vm.newPhoneCall(), manager, selected, settings)
                        }
                    }
                }) { Text("拨打") }
            },
            dismissButton = { TextButton(onClick = { setup = false }) { Text("取消") } },
        )
    }

    if (state.isActive) {
        if (!folded) {
            val assistant by vm.assistant.collectAsStateWithLifecycle()
            CallCard(settings, assistant, voice, host, state.phase) { folded = true }
        }
        val view = LocalView.current
        DisposableEffect(view) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        }
    }
    return { if (voice.state.value.isActive) folded = false else setup = true }
}
