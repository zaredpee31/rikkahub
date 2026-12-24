package me.rerere.rikkahub.ui.pages.chat

import me.rerere.rikkahub.companion.BearTopBar
import androidx.compose.foundation.interaction.MutableInteractionSource
import me.rerere.rikkahub.data.ai.mcp.McpManager
import me.rerere.rikkahub.ui.components.ai.McpPickerSheet
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.CompositionLocalProvider
import me.rerere.rikkahub.ui.components.message.LocalTrpgFill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowDpSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ui.toast.ToastType
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Menu03
import me.rerere.hugeicons.stroke.MessageAdd01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getSelectedASRProvider
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.ui.components.ai.ChatAttachmentPickerActions
import me.rerere.rikkahub.ui.components.ai.ChatInput
import me.rerere.rikkahub.ui.components.ai.GlassTopBarBlurRadius
import me.rerere.rikkahub.ui.components.ai.GlassTopBarGradient
import me.rerere.rikkahub.ui.components.ai.GlassShadow
import me.rerere.rikkahub.ui.components.ai.LocalGlassHazeState
import me.rerere.rikkahub.ui.components.ai.WaveBottomShape
import me.rerere.rikkahub.ui.components.ai.WaveExtra
import me.rerere.rikkahub.ui.components.ai.extendBottom
import me.rerere.rikkahub.ui.components.ai.waveBottomEdge
import me.rerere.rikkahub.ui.components.ai.liquidGlass
import me.rerere.rikkahub.ui.theme.MetaStyle
import me.rerere.rikkahub.ui.theme.TitleStyle
import me.rerere.rikkahub.ui.pages.assistant.detail.PalaceDialog
import me.rerere.rikkahub.ui.pages.assistant.detail.PalaceField
import me.rerere.rikkahub.ui.theme.palaceColors
import me.rerere.rikkahub.ui.components.ai.FilesPicker
import me.rerere.rikkahub.ui.components.ai.completion.WorkspaceCompletionProvider
import me.rerere.rikkahub.ui.components.ai.rememberChatAttachmentPickerActions
import me.rerere.rikkahub.ui.components.ai.ThinSnowflakeIcon
import me.rerere.rikkahub.ui.components.sticker.StickerPickerSheet
import me.rerere.rikkahub.ui.components.sticker.stickerTag
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.context.Navigator
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.rikkahub.ui.hooks.EditStateContent
import me.rerere.rikkahub.ui.hooks.useEditState
import me.rerere.rikkahub.utils.base64Decode
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.compose.ui.graphics.RectangleShape
import me.rerere.rikkahub.companion.LocalChatSkin
import me.rerere.rikkahub.companion.MusiTopBar
import me.rerere.rikkahub.companion.SkinBackground
import me.rerere.rikkahub.companion.SkinFillLayer
import me.rerere.rikkahub.companion.rememberChatSkin
import me.rerere.rikkahub.companion.skinColor
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import me.rerere.rikkahub.companion.SkinTopBar
import me.rerere.rikkahub.companion.ScallopShape
import me.rerere.rikkahub.companion.SkinIconImage
import androidx.compose.ui.text.style.TextAlign

@Composable
fun ChatPage(id: Uuid, text: String?, files: List<Uri>, nodeId: Uuid? = null) {
    val vm: ChatVM = koinViewModel(
        parameters = {
            parametersOf(id.toString())
        }
    )
    val filesManager: FilesManager = koinInject()
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()

    val setting by vm.settings.collectAsStateWithLifecycle()
    val conversation by vm.conversation.collectAsStateWithLifecycle()
    val loadingJob by vm.conversationJob.collectAsStateWithLifecycle()
    val processingStatus by vm.processingStatus.collectAsStateWithLifecycle()
    val currentChatModel by vm.currentChatModel.collectAsStateWithLifecycle()
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val errors by vm.errors.collectAsStateWithLifecycle()

    val drawerVm: ChatDrawerVM = koinViewModel(viewModelStoreOwner = LocalContext.current as ComponentActivity)
    val selectedFolderId by drawerVm.selectedFolderId.collectAsStateWithLifecycle()
    LaunchedEffect(selectedFolderId) {
        vm.updateDraftFolder(selectedFolderId)
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var showMemorySky by rememberSaveable { mutableStateOf(false) }
    if (showMemorySky) {
        me.rerere.rikkahub.ui.pages.memoryweb.MemorySkyDialog(onClose = { showMemorySky = false })
    }
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch {
            drawerState.close()
        }
    }

    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    val windowAdaptiveInfo = currentWindowDpSize()
    val isBigScreen =
        windowAdaptiveInfo.width > windowAdaptiveInfo.height && windowAdaptiveInfo.width >= 1100.dp

    LaunchedEffect(isBigScreen) {
        if (isBigScreen && drawerState.isOpen) {
            drawerState.close()
        }
    }

    val startVoiceMode = rememberVoiceModeStarter(vm, setting)

    val inputState = vm.inputState
    // 她打了字又自己删光了（不是发出去），报给服务器一次，心情那边算「打了字又删了」（情绪二期第 9 条）
    LaunchedEffect(inputState) {
        var peak = 0
        androidx.compose.runtime.snapshotFlow { inputState.textContent.text.length }.collect { len ->
            if (len > peak) peak = len
            if (len == 0) {
                if (peak >= 4 && !inputState.clearedByApp) me.rerere.rikkahub.companion.HomeLink.typingDeleted()
                inputState.clearedByApp = false
                peak = 0
            }
        }
    }

    LaunchedEffect(files, text) {
        if (files.isNotEmpty()) {
            val localFiles = filesManager.createChatFilesByContents(files)
            val contentTypes = files.mapNotNull { file ->
                filesManager.getFileMimeType(file)
            }
            val parts = buildList {
                localFiles.forEachIndexed { index, file ->
                    val type = contentTypes.getOrNull(index)
                    if (type?.startsWith("image/") == true) {
                        add(UIMessagePart.Image(url = file.toString()))
                    } else if (type?.startsWith("video/") == true) {
                        add(UIMessagePart.Video(url = file.toString()))
                    } else if (type?.startsWith("audio/") == true) {
                        add(UIMessagePart.Audio(url = file.toString()))
                    }
                }
            }
            inputState.messageContent = parts
        }
        text?.base64Decode()?.let { decodedText ->
            if (decodedText.isNotEmpty()) {
                inputState.setMessageText(decodedText)
            }
        }
    }

    val chatListState = rememberLazyListState()
    LaunchedEffect(nodeId, conversation.messageNodes.size) {
        if (!vm.chatListInitialized && conversation.messageNodes.isNotEmpty()) {
            if (nodeId != null) {
                val index = conversation.messageNodes.indexOfFirst { it.id == nodeId }
                if (index >= 0) {
                    chatListState.scrollToItem(index)
                }
            } else {
                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
            }
            vm.chatListInitialized = true
        }
    }

    when {
        isBigScreen -> {
            PermanentNavigationDrawer(
                drawerContent = {
                    ChatDrawerContent(
                        navController = navController,
                        settings = setting,
                        drawerVm = drawerVm,
                        currentConversationId = conversation.id,
                        onCloseDrawer = { scope.launch { drawerState.close() } },
                        onOpenMemory = { showMemorySky = true },
                    )
                }
            ) {
                ChatPageContent(
                    onStartVoiceMode = startVoiceMode,
                    inputState = inputState,
                    loadingJob = loadingJob,
                    processingStatus = processingStatus,
                    setting = setting,
                    conversation = conversation,
                    drawerState = drawerState,
                    navController = navController,
                    vm = vm,
                    chatListState = chatListState,
                    assistant = assistant,
                    currentChatModel = currentChatModel,
                    bigScreen = true,
                    errors = errors,
                    onDismissError = { vm.dismissError(it) },
                    onClearAllErrors = { vm.clearAllErrors() },
                )
            }
        }

        else -> {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ChatDrawerContent(
                        navController = navController,
                        settings = setting,
                        drawerVm = drawerVm,
                        currentConversationId = conversation.id,
                        onCloseDrawer = { scope.launch { drawerState.close() } },
                        onOpenMemory = { showMemorySky = true },
                    )
                }
            ) {
                ChatPageContent(
                    onStartVoiceMode = startVoiceMode,
                    inputState = inputState,
                    loadingJob = loadingJob,
                    processingStatus = processingStatus,
                    setting = setting,
                    conversation = conversation,
                    drawerState = drawerState,
                    navController = navController,
                    vm = vm,
                    chatListState = chatListState,
                    assistant = assistant,
                    currentChatModel = currentChatModel,
                    bigScreen = false,
                    errors = errors,
                    onDismissError = { vm.dismissError(it) },
                    onClearAllErrors = { vm.clearAllErrors() },
                )
            }
            BackHandler(drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
        }
    }
}

@Composable
private fun ChatPageContent(
    onStartVoiceMode: () -> Unit,
    inputState: ChatInputState,
    loadingJob: Job?,
    processingStatus: String? = null,
    setting: Settings,
    bigScreen: Boolean,
    conversation: Conversation,
    drawerState: DrawerState,
    navController: Navigator,
    vm: ChatVM,
    chatListState: LazyListState,
    assistant: Assistant,
    currentChatModel: Model?,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val workspaceRepository: WorkspaceRepository = koinInject()

    var previewMode by rememberSaveable { mutableStateOf(false) }
    val hazeState = rememberHazeState()
    var showFilesSheet by remember { mutableStateOf(false) }
    // 崽崽表情面板
    var showStickerSheet by remember { mutableStateOf(false) }
    // 药盒
    var showPillSheet by remember { mutableStateOf(false) }
    // 直接发一条文字消息：表情包 [崽崽:名]、骰子 [骰子:n]、语音 [语音:秒]文字；
    // 语音消息用 metadata 把录音文件路径挂到 Text part 上，骰子/表情不传
    val latestMusicChat by androidx.compose.runtime.rememberUpdatedState(conversation)
    var musicScrollJob by remember { mutableStateOf<Job?>(null) }
    fun sendSpecialText(text: String, metadata: JsonObject? = null) {
        if (currentChatModel == null) {
            toaster.show("请先选择模型", type = ToastType.Error)
        } else {
            val shareId = metadata?.get("musicShareId")
            val before = latestMusicChat
            vm.handleMessageSend(listOf(UIMessagePart.Text(text = text, metadata = metadata)))
            if (shareId != null) {
                // Wait for the actual new share and layout, not a captured item count.
                musicScrollJob?.cancel()
                musicScrollJob = scope.launch {
                    kotlinx.coroutines.withTimeoutOrNull(8000L) {
                        androidx.compose.runtime.snapshotFlow {
                            val chat = latestMusicChat
                            if (chat.id != before.id) return@snapshotFlow -1
                            val index = chat.messageNodes.indexOfLast { node ->
                                node.currentMessage.parts.any { part ->
                                    part is UIMessagePart.Text && part.metadata?.get("musicShareId") == shareId
                                }
                            }
                            if (index < 0 || before.messageNodes.any { it.id == chat.messageNodes[index].id }) null
                            else index.takeIf { chatListState.layoutInfo.totalItemsCount > it }
                        }.first { it != null }?.let { index ->
                            if (index >= 0) {
                                androidx.compose.runtime.withFrameNanos { }
                                val last = chatListState.layoutInfo.totalItemsCount - 1
                                if (latestMusicChat.id == before.id && last >= index) chatListState.scrollToItem(last)
                            }
                        }
                    }
                }
                return
            }
            scope.launch {
                delay(100.milliseconds)
                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
            }
        }
    }
    val attachmentPickerActions = rememberChatAttachmentPickerActions(
        inputState = inputState,
        setting = setting,
        onAttachmentAdded = { showFilesSheet = false },
    )
    val allowAudioVideoAttachments =
        currentChatModel?.findProvider(setting.providers) is ProviderSetting.Google

    val completionProviders = remember(assistant.workspaceId, conversation.workspaceCwd, workspaceRepository) {
        assistant.workspaceId?.let { workspaceId ->
            listOf(
                WorkspaceCompletionProvider(
                    workspaceId = workspaceId.toString(),
                    repository = workspaceRepository,
                    currentCwd = conversation.workspaceCwd,
                )
            )
        }.orEmpty()
    }

    TTSAutoPlay(vm = vm, setting = setting, conversation = conversation)

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        val chatSkin = rememberChatSkin()
        if (chatSkin?.background != null) {
            SkinBackground(chatSkin, modifier = Modifier.fillMaxSize().hazeSource(hazeState))
        } else {
            AssistantBackground(setting = setting, modifier = Modifier.hazeSource(hazeState))
            if (chatSkin != null) SkinBackground(chatSkin, modifier = Modifier.fillMaxSize())
        }
        CompositionLocalProvider(
            LocalGlassHazeState provides hazeState,
            LocalChatSkin provides chatSkin,
            // 12-02 跑团直播间卡片的按钮：把「小葵：……」填进输入框，她自己确认再发
            LocalTrpgFill provides { line -> if (inputState.textContent.text.isEmpty()) inputState.setMessageText(line) else inputState.appendText("\n" + line) },
        ) {
        Scaffold(
            topBar = {
                TopBar(
                    settings = setting,
                    assistant = assistant,
                    chatModel = currentChatModel,
                    conversation = conversation,
                    bigScreen = bigScreen,
                    drawerState = drawerState,
                    previewMode = previewMode,
                    loading = loadingJob != null,
                    hazeState = hazeState,
                    mcpManager = vm.mcpManager,
                    onUpdateAssistant = vm::updateAssistant,
                    onNewChat = {
                        navigateToChatPage(navController)
                    },
                    onClickMenu = {
                        previewMode = !previewMode
                    },
                    onUpdateTitle = {
                        vm.updateTitle(it)
                    },
                    musiShare = if (LocalChatSkin.current?.topBar?.layout != "musi" ||
                        loadingJob != null || currentChatModel == null || inputState.isEditing()) null
                    else { label, id ->
                        sendSpecialText(label, JsonObject(mapOf("musicShareId" to kotlinx.serialization.json.JsonPrimitive(id))))
                    },
                )
            },
            bottomBar = {
                val messageQueue by vm.messageQueue.collectAsStateWithLifecycle()
                val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
                ChatInput(
                    onStartVoiceMode = onStartVoiceMode,
                    voiceState = voiceState,
                    onStopVoiceMode = vm.voiceSession::stop,
                    state = inputState,
                    messageQueue = messageQueue,
                    onRemoveQueuedMessage = vm::removeQueuedMessage,
                    onBeginEditQueuedMessage = vm::beginEditQueuedMessage,
                    onFinishEditQueuedMessage = vm::finishEditQueuedMessage,
                    onResumeMessageQueue = vm::resumeMessageQueue,
                    loading = loadingJob != null,
                    settings = setting,
                    assistant = assistant,
                    chatModel = currentChatModel,
                    hazeState = hazeState,
                    completionProviders = completionProviders,
                    onCancelClick = {
                        vm.stopGeneration()
                    },
                    onSendClick = {
                        if (currentChatModel == null) {
                            toaster.show("请先选择模型", type = ToastType.Error)
                            return@ChatInput
                        }
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            val outgoing = inputState.getContents()
                            val line = (outgoing.singleOrNull() as? UIMessagePart.Text)?.text
                            if (chatSkin?.topBar?.layout == "musi" && line != null &&
                                me.rerere.rikkahub.companion.RadioDirector.send(assistant.id.toString(), conversation.id.toString(), line)) {
                                inputState.clearInput()
                                return@ChatInput
                            }
                            vm.handleMessageSend(outgoing)
                            scope.launch {
                                delay(100.milliseconds)
                                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
                            }
                        }
                        inputState.clearInput()
                    },
                    onLongSendClick = {
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            vm.handleMessageSend(
                                content = inputState.getContents(),
                                answer = false
                            )
                            scope.launch {
                                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
                            }
                        }
                        inputState.clearInput()
                    },
                    onUpdateAssistant = vm::updateAssistant,
                    onMoreClick = {
                        showFilesSheet = true
                    },
                    onOpenStickers = { showStickerSheet = true },
                    onOpenPills = { showPillSheet = true },
                    musicChatId = conversation.id.toString(),
                    onSendSpecial = ::sendSpecialText,
                )
            },
            containerColor = Color.Transparent,
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                ChatList(
                    innerPadding = innerPadding,
                    conversation = conversation,
                    state = chatListState,
                    loading = loadingJob != null,
                    processingStatus = processingStatus,
                    previewMode = previewMode,
                    settings = setting,
                    hazeState = hazeState,
                    errors = errors,
                    onDismissError = onDismissError,
                    onClearAllErrors = onClearAllErrors,
                    onRegenerate = {
                        vm.regenerateAtMessage(it)
                    },
                    onEdit = {
                        inputState.editingMessage = it.id
                        // 编辑时输入框里不显示附上的网页内容
                        inputState.setContents(me.rerere.rikkahub.webpage.WebPages.stripParts(it.parts))
                    },
                    onForkMessage = {
                        scope.launch {
                            val fork = vm.forkMessage(message = it)
                            navigateToChatPage(navController, chatId = fork.id)
                        }
                    },
                    onDelete = {
                        if (loadingJob != null) {
                            vm.showDeleteBlockedWhileGeneratingError()
                        } else {
                            vm.deleteMessage(it)
                        }
                    },
                    onUpdateMessage = { newNode ->
                        vm.selectMessageNode(newNode.id, newNode.selectIndex)
                    },
                    onClickSuggestion = { suggestion ->
                        inputState.editingMessage = null
                        inputState.setMessageText(suggestion)
                    },
                    onJumpToMessage = { index ->
                        previewMode = false
                        scope.launch {
                            chatListState.requestScrollToItem(index)
                        }
                    },
                    onToolApproval = { toolCallId, approved, reason ->
                        vm.handleToolApproval(toolCallId, approved, reason)
                    },
                    onToolAnswer = { toolCallId, answer ->
                        vm.handleToolAnswer(toolCallId, answer)
                    },
                    onToggleFavorite = { node ->
                        vm.stashMessage(node, onStart = { toaster.show(it) }) { toaster.show(it) }
                    },
                    onConversationSystemPromptChange = { newPrompt ->
                        vm.updateConversationSystemPrompt(newPrompt)
                    },
                )

                // 小螃蟹桌宠，站在输入框上，会爬到消息顶上
                ClawdPet(
                    innerPadding = innerPadding,
                    listState = chatListState,
                    working = loadingJob != null,
                    typingText = { inputState.textContent.text },
                    mode = setting.displaySetting.clawdPetMode,
                )
            }
        }
        }

        if (showFilesSheet) {
            ChatFilesPickerSheet(
                inputState = inputState,
                setting = setting,
                conversation = conversation,
                assistant = assistant,
                chatModel = currentChatModel,
                vm = vm,
                attachmentPickerActions = attachmentPickerActions,
                onStartVoiceMode = onStartVoiceMode,
                onRollDice = { sendSpecialText("[骰子:${Random.nextInt(1, 7)}]") },
                onDismiss = { showFilesSheet = false },
            )
        }

        if (showPillSheet) {
            me.rerere.rikkahub.ui.components.sticker.PillPickerSheet(
                onDismiss = { showPillSheet = false },
                onPick = { tag ->
                    showPillSheet = false
                    sendSpecialText(tag)
                },
                onInsert = { tag ->
                    showPillSheet = false
                    inputState.appendText(tag)
                },
            )
        }

        if (showStickerSheet) {
            StickerPickerSheet(
                onDismiss = { showStickerSheet = false },
                onPick = { tag ->
                    showStickerSheet = false
                    // 发出去的是文本 [崽崽:名] 或 [表情:名]，显示时才换成图
                    sendSpecialText(tag)
                },
                onInsert = { tag ->
                    showStickerSheet = false
                    inputState.appendText(tag)
                },
            )
        }
    }
}

@Composable
private fun ChatFilesPickerSheet(
    inputState: ChatInputState,
    setting: Settings,
    conversation: Conversation,
    assistant: Assistant,
    chatModel: Model?,
    vm: ChatVM,
    attachmentPickerActions: ChatAttachmentPickerActions,
    onStartVoiceMode: () -> Unit,
    onRollDice: () -> Unit,
    onDismiss: () -> Unit,
) {
    val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showCompressDialog by remember { mutableStateOf(false) }

    fun dismissAll() {
        showCompressDialog = false
        onDismiss()
    }

    val filesSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val c = palaceColors()
    ModalBottomSheet(
        sheetState = filesSheetState,
        onDismissRequest = { dismissAll() },
        containerColor = c.bgTop,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        FilesPicker(
            conversation = conversation,
            state = inputState,
            assistant = assistant,
            chatModel = chatModel,
            mcpManager = vm.mcpManager,
            onCompressContext = vm::handleCompressContext,
            onUpdateChatModel = vm::setChatModel,
            onUpdateAssistant = vm::updateAssistant,
            onUpdateWorkspaceCwd = vm::updateWorkspaceCwd,
            showCompressDialog = showCompressDialog,
            onShowCompressDialogChange = { showCompressDialog = it },
            petMode = setting.displaySetting.clawdPetMode,
            onPetModeChange = { mode ->
                vm.updateSettings { it.copy(displaySetting = it.displaySetting.copy(clawdPetMode = mode)) }
            },
            onDismiss = { dismissAll() },
            onTakePic = attachmentPickerActions.onTakePicture,
            onPickImage = attachmentPickerActions.onPickImage,
            onPickVideo = attachmentPickerActions.onPickVideo,
            onPickAudio = attachmentPickerActions.onPickAudio,
            onPickFile = attachmentPickerActions.onPickFile,
            onSketch = attachmentPickerActions.onSketch,
            onStartVoiceMode = if (
                setting.getSelectedASRProvider()?.supportsServerVadVoiceMode == true &&
                voiceState.phase == VoicePhase.Off
            ) {
                {
                    dismissAll()
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onStartVoiceMode()
                }
            } else null,
            // 骰子直接发出，发完关掉加号面板
            onRollDice = {
                dismissAll()
                onRollDice()
            },
        )
    }
}

@Composable
private fun TopBar(
    settings: Settings,
    assistant: Assistant,
    chatModel: Model?,
    conversation: Conversation,
    drawerState: DrawerState,
    bigScreen: Boolean,
    previewMode: Boolean,
    loading: Boolean,
    hazeState: HazeState,
    mcpManager: McpManager,
    onUpdateAssistant: (Assistant) -> Unit,
    onClickMenu: () -> Unit,
    onNewChat: () -> Unit,
    onUpdateTitle: (String) -> Unit,
    musiShare: ((String, String) -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    // 引言右边原来的 NOTE 换成「MCP: 几个」，点一下直接弹 MCP 选择
    var showMcpSheet by remember { mutableStateOf(false) }
    val mcpCount = settings.mcpServers.count {
        it.commonOptions.enable && assistant.mcpServers.contains(it.id)
    }
    val toaster = LocalToaster.current
    val titleState = useEditState<String> { onUpdateTitle(it) }
    val editTitleWarning = stringResource(R.string.chat_page_edit_title_warning)
    val defaultAssistantName = stringResource(R.string.assistant_page_default_assistant)
    val newChatTitle = stringResource(R.string.chat_page_new_chat)
    val assistantName = assistant.name.ifEmpty { defaultAssistantName }

    // 点头像、点名字那组都走原来的改标题逻辑：有消息才能改，没消息给提示
    val onClickTitle: () -> Unit = {
        if (conversation.messageNodes.isNotEmpty()) {
            titleState.open(conversation.title)
        } else {
            toaster.show(editTitleWarning, type = ToastType.Warning)
        }
    }

    // 每分钟刷新一次时间
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalDateTime.now()
        }
    }
    // 进入顶栏读一次天气，失败是 null，数字处显示 --
    val weather = rememberTopBarWeather()
    val infoText = "${now.format(topBarTimeFormatter)} · No.${conversation.messageNodes.size}"

    val capsuleTop = LocalChatSkin.current?.topBar?.takeIf { it.layout == "capsule" }
    val musiTop = LocalChatSkin.current?.topBar?.takeIf { it.layout == "musi" }
    val bearTop = LocalChatSkin.current?.topBar?.takeIf { it.layout == "bear" }
    if (bearTop != null) {
        val openDrawerB: (() -> Unit)? = if (bigScreen) null else {
            { scope.launch { drawerState.open() }; Unit }
        }
        BearTopBar(
            top = bearTop,
            assistantName = assistantName,
            assistantAvatar = assistant.avatar,
            onMenu = openDrawerB,
            onNewChat = onNewChat,
            onClickAvatar = onClickTitle,
            mcpText = "MCP: $mcpCount",
            onMcp = { showMcpSheet = true },
        )
    } else if (musiTop != null) {
        val openDrawerM: (() -> Unit)? = if (bigScreen) null else {
            { scope.launch { drawerState.open() }; Unit }
        }
        MusiTopBar(
            top = musiTop,
            title = conversation.title.ifBlank { newChatTitle },
            owner = assistant.id.toString(),
            chatId = conversation.id.toString(),
            hour = now.hour,
            loading = loading,
            onMenu = openDrawerM,
            onNewChat = onNewChat,
            onTitle = onClickTitle,
            mcpCount = mcpCount,
            onMcp = { showMcpSheet = true },
            share = musiShare,
        )
    } else if (capsuleTop != null) {
        val openDrawer: (() -> Unit)? = if (bigScreen) null else {
            { scope.launch { drawerState.open() }; Unit }
        }
        SkinCapsuleTopBar(
            top = capsuleTop,
            assistantName = assistantName,
            assistantAvatar = assistant.avatar,
            userName = settings.displaySetting.userNickname.ifBlank { "我" },
            userAvatar = settings.displaySetting.userAvatar,
            onMenu = openDrawer,
            onNewChat = onNewChat,
            onClickAvatar = onClickTitle,
            mcpText = "MCP: $mcpCount",
            onMcp = { showMcpSheet = true },
        )
    } else {
    Box(modifier = Modifier.fillMaxWidth()) {
    // 顶栏玻璃：三段渐变 + 20dp 模糊 + 饱和度 180%，下沿是 SVG 抄来的波浪（横向拉满，纵向固定 65dp/68）。
    // 波浪平均线对齐顶栏原来的底边，波谷画到底边外 7dp，布局高度不变；描边只沿波浪曲线画 1dp 白 0.95
    val skinTop = LocalChatSkin.current?.topBar
    val skinTopFill = skinTop?.fill
    if (skinTop != null && skinTopFill != null) {
        SkinFillLayer(
            fill = skinTopFill,
            modifier = Modifier
                .matchParentSize()
                .extendBottom(WaveExtra)
                .clip(if (skinTop.wave) WaveBottomShape else RectangleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .matchParentSize()
                .extendBottom(WaveExtra)
                .waveBottomEdge()
                .liquidGlass(
                    hazeState = hazeState,
                    shape = WaveBottomShape,
                    fillAlpha = 0f,
                    edgeAlpha = 0f,
                    blurRadius = GlassTopBarBlurRadius,
                    gradient = GlassTopBarGradient,
                    innerHighlight = false,
                )
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            // 第 1 行：信息条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = infoText.uppercase(),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.15.em,
                    color = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFFA0A0A0),
                    maxLines = 1,
                )
                DottedLine(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                )
                if (!bigScreen) {
                    ThinTopIconButton(icon = HugeIcons.Menu03, label = "打开侧边栏") {
                        scope.launch { drawerState.open() }
                    }
                }
                ThinTopIconButton(icon = HugeIcons.MessageAdd01, label = "新建对话") {
                    onNewChat()
                }
            }



            // 第 2 行：头像行，高 56dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopBarAvatar(
                    hazeState = hazeState,
                    name = assistantName,
                    avatar = assistant.avatar,
                    loading = loading,
                    onClick = onClickTitle,
                )
                // clip 只是为了让点击水波纹是圆角。原来 clip 的边正好贴着文字，汉字字形比行框高、
                // 圆角又切掉左上左下两个角，名字和副标题被切掉一截。现在 clip 往外扩 4dp，
                // 里面补回 4dp，文字位置不变（左边距仍是 11），只是不再被切。
                Column(
                    modifier = Modifier
                        .padding(start = 7.dp)
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClickTitle)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = assistantName,
                        style = TitleStyle,
                        color = palaceColors().ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 只改显示，模型 ID 不变
                    val modelName = chatModel?.displayName?.let { prettyModelName(it) } ?: "Claude"
                    Text(
                        text = "${conversation.title.ifBlank { newChatTitle }} · $modelName",
                        style = MetaStyle,
                        color = palaceColors().mute,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 右侧：竖向点线 + TEMP 块（右对齐）
                Row(
                    modifier = Modifier.padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DottedLine(
                        modifier = Modifier
                            .width(1.dp)
                            .height(44.dp),
                        vertical = true,
                    )
                    Column(
                        modifier = Modifier.padding(start = 12.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        TopBarLabel(text = "TEMP")
                        Text(
                            text = if (weather != null) "${weather.min}~${weather.max}°" else "--",
                            fontSize = 21.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.ExtraLight,
                            color = skinColor(LocalChatSkin.current?.topBar?.text) ?: Color(0xFF353535),
                            maxLines = 1,
                        )
                        Text(
                            text = "TODAY · ${weather?.updated?.takeIf { it.isNotBlank() } ?: "--"}",
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFFA0A0A0),
                            maxLines = 1,
                        )
                    }
                }
            }

            // 第 4 块：引言，不加灰底。引号自己画，左边缘对齐头像左边缘（左边留 3dp），中文整体比引号低 4dp，引号在文字左上方
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 3.dp, top = 2.dp, bottom = 10.dp),
            ) {
                QuoteMark(modifier = Modifier.padding(top = 1.dp))
                Column(
                    modifier = Modifier
                        .padding(start = 6.dp, top = 4.dp)
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    // 中文必须一行：11sp 起，放不下逐步缩小到 9sp，缩小时字距改 0
                    FitOneLineText(
                        text = "我把我整个的灵魂都给你，连同它的怪癖。",
                        maxSize = 11f,
                        minSize = 9f,
                        maxSizeLetterSpacing = 0.04.em,
                        color = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFF666666),
                        trimFirstLineTop = true,
                    )
                    // 英文同理，8.5sp 起，最小 8sp
                    FitOneLineText(
                        text = "I give you my whole soul, quirks and all.",
                        maxSize = 8.5f,
                        minSize = 8f,
                        maxSizeLetterSpacing = 0.sp,
                        color = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFFB8B8B8),
                    )
                }
                Column(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .align(Alignment.Bottom),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = "MCP: $mcpCount",
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { showMcpSheet = true }
                            .padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.18.em,
                        color = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFFB0B0B0),
                        maxLines = 1,
                        style = LocalTextStyle.current.copy(
                            lineHeight = 10.sp,
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both,
                            ),
                        ),
                    )
                }
            }
        }
        // 原来这里是 0.5dp 的底线，下沿换成波浪后不再画线，留同样高度保持尺寸不变
        Spacer(Modifier.fillMaxWidth().height(0.5.dp))
    }
    }
    }

    if (showMcpSheet) {
        McpPickerSheet(
            assistant = assistant,
            servers = settings.mcpServers,
            mcpManager = mcpManager,
            onUpdateAssistant = onUpdateAssistant,
            onDismiss = { showMcpSheet = false },
        )
    }

    titleState.EditStateContent { title, onUpdate ->
        PalaceDialog(
            title = stringResource(R.string.chat_page_edit_title),
            onDismiss = { titleState.dismiss() },
            confirmText = stringResource(R.string.chat_page_save),
            onConfirm = { titleState.confirm() },
            dismissText = stringResource(R.string.chat_page_cancel),
        ) {
            PalaceField(
                value = title,
                onValueChange = onUpdate,
                singleLine = true,
            )
        }
    }
}

private val topBarTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM.dd · HH:mm")

// 细线图标按钮：没有圆底、没有阴影，图标 18dp，颜色 #666
// 皮肤 capsule 顶栏：条纹 + 波浪下沿 + 中间白胶囊（左助手头像、中间花字、右我的头像），左右两个图标图
@Composable
private fun SkinCapsuleTopBar(
    top: SkinTopBar,
    assistantName: String,
    assistantAvatar: Avatar,
    userName: String,
    userAvatar: Avatar,
    onMenu: (() -> Unit)?,
    onNewChat: () -> Unit,
    onClickAvatar: () -> Unit,
    mcpText: String,
    onMcp: () -> Unit,
) {
    val band = remember { ScallopShape() }
    val iconInk = skinColor(top.subText) ?: Color(0xFF666666)
    Box(modifier = Modifier.fillMaxWidth()) {
        top.fill?.let { fill ->
            SkinFillLayer(
                fill = fill,
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (top.shadow) Modifier.shadow(
                            elevation = top.shadowElevation.dp, shape = if (top.wave) band else RectangleShape, clip = false,
                            ambientColor = Color.Black.copy(alpha = top.shadowAlpha), spotColor = Color.Black.copy(alpha = top.shadowAlpha),
                        ) else Modifier
                    )
                    .clip(if (top.wave) band else RectangleShape),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .height(top.height.dp)
                .padding(horizontal = top.padX.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.align(Alignment.Top).padding(top = top.iconTop.dp).size(top.iconBox.dp), contentAlignment = Alignment.Center) {
                if (onMenu != null) {
                    val left = top.leftIcon
                    if (left != null) {
                        SkinIconImage(left, top.iconSize, "打开侧边栏", onClick = onMenu)
                    } else {
                        ThinTopIconButton(icon = HugeIcons.Menu03, label = "打开侧边栏", onClick = onMenu)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .offset(y = top.capsuleY.dp)
                    .width(top.capsuleWidth.dp)
                    .height(top.capsuleHeight.dp)
                    .shadow(
                        elevation = top.capsuleShadow.dp, shape = CircleShape, clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.10f),
                    )
                    .background(skinColor(top.capsuleColor) ?: Color.White, CircleShape)
                    .border(top.capsuleBorderWidth.dp, skinColor(top.capsuleBorder) ?: Color(0xFFFFF5F8), CircleShape)
                    .padding(horizontal = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UIAvatar(
                    name = assistantName,
                    value = assistantAvatar,
                    modifier = Modifier
                        .size(top.leftAvatarSize.dp)
                        .border(top.avatarBorder.dp, Color.White, CircleShape),
                    shape = CircleShape,
                    onClick = onClickAvatar,
                )
                Text(
                    text = top.capsuleText ?: assistantName,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    fontSize = top.capsuleTextSize.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Clip,
                    color = skinColor(top.capsuleTextColor) ?: iconInk,
                    maxLines = 1,
                )
                UIAvatar(
                    name = userName,
                    value = userAvatar,
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .size(top.rightAvatarSize.dp)
                        .border(top.avatarBorder.dp, Color.White, CircleShape),
                    shape = CircleShape,
                )
            }
            Spacer(Modifier.weight(1f))
            Box(modifier = Modifier.align(Alignment.Top).padding(top = top.iconTop.dp).size(top.iconBox.dp), contentAlignment = Alignment.Center) {
                val right = top.rightIcon
                if (right != null) {
                    SkinIconImage(right, top.iconSize, "新建对话", onClick = onNewChat)
                } else {
                    ThinTopIconButton(icon = HugeIcons.MessageAdd01, label = "新建对话", onClick = onNewChat)
                }
            }
        }
        // 胶囊顶栏把原来那行 MCP 盖掉了，补回来：右下角点一下弹 MCP 选择
        Text(
            text = mcpText,
            fontSize = 10.sp,
            color = iconInk,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = top.padX.dp, bottom = 2.dp)
                .clickable { onMcp() },
        )
    }
}

@Composable
private fun ThinTopIconButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFF666666), modifier = Modifier.size(18.dp))
    }
}

// 8sp 等宽大写小标签（TEMP / NOW / WIND），字距 0.15em
@Composable
private fun TopBarLabel(text: String) {
    Text(
        text = text,
        fontSize = 8.sp,
        lineHeight = 10.sp,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.15.em,
        color = skinColor(LocalChatSkin.current?.topBar?.subText) ?: Color(0xFFA0A0A0),
        maxLines = 1,
    )
}

// 第 3 行数据条，高 40dp：左 NOW（雪花圆 + 天气 · 体感），中间竖点线，右 WIND（风速 + 进度条）
@Composable
private fun TopBarDataStrip(weather: TopBarWeather?) {
    val valueColor = skinColor(LocalChatSkin.current?.topBar?.text) ?: Color(0xFF353535)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(start = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4A4A4A)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ThinSnowflakeIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
            Column(modifier = Modifier.padding(start = 10.dp)) {
                TopBarLabel(text = "NOW")
                Text(
                    text = if (weather != null) "${weather.text} · 体感 ${weather.feels}°" else "--",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Light,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // 中间竖点线，左右两半等宽，所以在整行宽度一半处
        DottedLine(
            modifier = Modifier
                .width(1.dp)
                .height(28.dp),
            vertical = true,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            TopBarLabel(text = "WIND")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (weather != null) "${weather.wind} km/h" else "--",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Light,
                    color = valueColor,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .weight(1f)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE8E8E8)),
                ) {
                    val fraction = if (weather != null) (weather.wind / 40f).coerceIn(0f, 1f) else 0f
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color(0xFF999999)),
                        )
                    }
                }
            }
        }
    }
}

// 引言左上的 “ ：字体里的引号自带留白，位置没法保证，所以自己画。
// 14.5 x 10dp，两个实心「6」：下面是圆点，从圆点左上长出一条渐细的弯尾巴，尖朝右上（像倒过来的逗号）
@Composable
private fun QuoteMark(modifier: Modifier = Modifier) {
    val color = Color(0xFFDCDCDC)
    Canvas(modifier = modifier.size(width = 14.5.dp, height = 10.dp)) {
        fun d(v: Float) = v.dp.toPx()
        listOf(0f, 7.6f).forEach { dx ->
            val cx = dx + 2.4f
            val cy = 7.5f
            drawCircle(color, radius = d(2.4f), center = Offset(d(cx), d(cy)))
            drawPath(
                Path().apply {
                    moveTo(d(cx - 2.35f), d(cy - 0.4f))
                    cubicTo(d(cx - 2.12f), d(cy - 3.47f), d(cx - 0.47f), d(cy - 5.67f), d(cx + 2.6f), d(cy - 7.0f))
                    cubicTo(d(cx + 0.67f), d(cy - 5.4f), d(cx + 0.2f), d(cy - 3.73f), d(cx + 1.2f), d(cy - 2.0f))
                    close()
                },
                color = color,
            )
        }
    }
}

// 单行自适应：maxSize 起，溢出就每次缩 0.5sp 直到 minSize；缩小后字距改 0
@Composable
private fun FitOneLineText(
    text: String,
    maxSize: Float,
    minSize: Float,
    maxSizeLetterSpacing: TextUnit,
    color: Color,
    trimFirstLineTop: Boolean = false,
) {
    var size by remember(text) { mutableFloatStateOf(maxSize) }
    Text(
        text = text,
        fontSize = size.sp,
        letterSpacing = if (size >= maxSize) maxSizeLetterSpacing else 0.sp,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = {
            if (it.hasVisualOverflow && size > minSize) {
                size = (size - 0.5f).coerceAtLeast(minSize)
            }
        },
        style = LocalTextStyle.current.copy(
            lineHeight = (size * 1.25f).sp,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
        ),
    )
}

// 圆点虚线：圆头点，横竖都能画
@Composable
private fun DottedLine(
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    Canvas(modifier = modifier) {
        val stroke = 1.2.dp.toPx()
        val effect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 3.2.dp.toPx()), 0f)
        if (vertical) {
            drawLine(
                color = Color(0xFFCFCFCF),
                start = Offset(size.width / 2, 0f),
                end = Offset(size.width / 2, size.height),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
                pathEffect = effect,
            )
        } else {
            drawLine(
                color = Color(0xFFCFCFCF),
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
                pathEffect = effect,
            )
        }
    }
}

// 助手头像 48dp 圆形，右下角雪花徽章；生成中外圈细弧线转，结束圈消失
// 浮动：5 秒一轮，上下 8dp，旋转 -3.5° ↔ -1.2°，ease-in-out（NOIR charAvatarFloat）；尺寸位置不变
@Composable
private fun TopBarAvatar(
    hazeState: HazeState,
    name: String,
    avatar: Avatar,
    loading: Boolean,
    onClick: () -> Unit,
) {
    val float = rememberInfiniteTransition(label = "TopBarAvatarFloat")
    val phase by float.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "TopBarAvatarFloatPhase",
    )
    Box(
        modifier = Modifier
            .size(54.dp)
            .graphicsLayer {
                translationY = -8.dp.toPx() * phase
                rotationZ = -3.5f + (3.5f - 1.2f) * phase
            },
        contentAlignment = Alignment.Center
    ) {
        // 玻璃衬垫（NOIR 玻璃模式覆盖值）：白 0.18 + 0.5dp 白 1.0 描边 + 两条内高光 + 模糊 12 + 阴影 0 1 3 黑 0.04
        Box(
            modifier = Modifier
                .size(48.dp)
                .liquidGlass(
                    hazeState = hazeState,
                    shape = CircleShape,
                    fillAlpha = 0.18f,
                    edgeAlpha = 1.0f,
                    blurRadius = 12.dp,
                    shadows = listOf(GlassShadow(1.dp, 3.dp, Color.Black.copy(alpha = 0.04f))),
                    gradient = null,
                    innerHighlight = true,
                )
        )
        // 双星轨：后层（上半圈）在头像下面，前层（下半圈）在头像上面、雪花徽章下面；溢出不裁剪，不影响布局
        val orbitPhase = rememberAvatarOrbitPhase()
        AvatarOrbitLayer(front = false, phase = orbitPhase)
        UIAvatar(
            name = name,
            value = avatar,
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            onClick = onClick,
        )
        AvatarOrbitLayer(front = true, phase = orbitPhase)
        if (loading) {
            SpinningRing(modifier = Modifier.matchParentSize())
        }
        // 小雪花徽章：白底圆 16dp，0.5dp 浅灰边，里面细线 ✻
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(16.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(0.5.dp, Color(0xFFE0E0E0), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "✻",
                fontSize = 9.sp,
                fontWeight = FontWeight.Light,
                color = Color(0xFF888888),
                style = LocalTextStyle.current.copy(
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    )
                ),
            )
        }
    }
}

@Composable
private fun SpinningRing(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "TopBarAvatarRing")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1800, easing = LinearEasing)),
        label = "TopBarAvatarRingAngle",
    )
    Canvas(modifier = modifier) {
        val stroke = 1.dp.toPx()
        val topLeft = Offset(stroke / 2, stroke / 2)
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = Color(0xFFE2E2E2),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke),
        )
        drawArc(
            color = Color(0xFF8A8A8A),
            startAngle = angle,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

// 顶栏只改显示：去掉渠道加的 [标签]，claude-opus-5-5 → Opus 5.5
// 模型 ID 和请求都不经过这里
private val modelTagRegex = Regex("""\s*\[[^\]]*\]\s*""")
private val spaceRegex = Regex("""\s+""")
private val claudeNameRegex = Regex(
    """^claude-([a-z]+)-(\d{1,2})(?:-(\d{1,2}))?(?:-\d{8})?(?:-thinking)?$""",
    RegexOption.IGNORE_CASE
)

private fun prettyModelName(raw: String): String {
    // 方括号连同前后空格一起去掉，多出来的空格合并
    val stripped = raw.replace(modelTagRegex, " ").replace(spaceRegex, " ").trim()
    if (stripped.isEmpty()) return "Claude"

    // 认不出来的名字，去掉方括号后原样显示
    val match = claudeNameRegex.matchEntire(stripped) ?: return stripped
    val (family, major, minor) = match.destructured
    val version = if (minor.isEmpty()) major else "$major.$minor"
    return "${family.lowercase().replaceFirstChar { it.uppercase() }} $version"
}
