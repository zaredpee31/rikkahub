package me.rerere.rikkahub.ui.components.message

import me.rerere.rikkahub.companion.BearAssistantHead
import kotlinx.datetime.toJavaLocalDateTime
import me.rerere.rikkahub.companion.BearHood
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.runtime.MutableState
import me.rerere.ai.ui.UIMessagePart
import kotlin.time.Clock
import me.rerere.rikkahub.companion.MusiCloudLabel
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.rikkahub.ui.theme.NameStyle
import me.rerere.rikkahub.ui.theme.palaceColors
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.isEmptyUIMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.companion.LocalChatSkin
import me.rerere.rikkahub.companion.MusiPolaroid
import me.rerere.rikkahub.companion.musiFrame
import me.rerere.rikkahub.companion.skinColor
import androidx.compose.ui.text.style.TextAlign

@Composable
fun ChatMessageUserAvatar(
    message: UIMessage,
    avatar: Avatar,
    nickname: String,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current
    val skinB = LocalChatSkin.current?.bubbleMe
    if (message.role == MessageRole.USER && !message.parts.isEmptyUIMessage() && settings.displaySetting.showUserAvatar && skinB?.avatarFrame != "hidden") {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = skinB?.name?.let { skinName(it, message) } ?: nickname.ifEmpty { stringResource(R.string.user_default_name) },
                style = NameStyle,
                color = skinColor(skinB?.nameColor) ?: NameColor,
                maxLines = 2,
                textAlign = if (skinB?.name != null) TextAlign.End else null,
            )
            // 外框保持 28dp 不变：白边 3.3 / 57 按比例缩成 1.5dp，心形角标 20.2 / 57 缩成 10dp
            if (skinB?.avatarFrame == "bearhood") {
                BearHood(nickname, avatar, skinB?.avatarSize ?: 34f, mine = true)
            } else if (skinB?.avatarFrame == "polaroid") {
                MusiPolaroid(nickname, avatar, skinB?.avatarSize ?: 34f, skinB?.avatarLabel.orEmpty(), tilt = 4f, stack = true, badge = true)
            } else
            Box(modifier = (if (skinB?.avatarFrame == "polaroid") Modifier.musiFrame(4f) else Modifier).size((skinB?.avatarSize ?: 28f).dp)) {
                UIAvatar(
                    name = nickname,
                    modifier = Modifier
                        .matchParentSize()
                        .border(1.5.dp, Color.White, if (skinB != null) CircleShape else RoundedCornerShape(9.dp))
                        .padding(1.5.dp),
                    value = avatar,
                    loading = false,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 1.dp, y = 2.dp)
                        .size(10.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.Favourite,
                        contentDescription = null,
                        tint = palaceColors().ink2,
                        modifier = Modifier.size(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChatMessageAssistantAvatar(
    message: UIMessage,
    loading: Boolean,
    model: Model?,
    assistant: Assistant?,
    modifier: Modifier = Modifier,
    musiThink: MutableState<Boolean>? = null,
    musiCaption: String? = null,
    onMusiCaption: (() -> Unit)? = null,
) {
    val settings = LocalSettings.current
    val skinB = LocalChatSkin.current?.bubbleThem
    val showIcon = settings.displaySetting.showModelIcon
    val useAssistantAvatar = assistant?.useAssistantAvatar == true
    // MUSI：不管设置里显不显示助手头像，都画一张叠着的拍立得，旁边是 name
    val bearHeadB = skinB?.takeIf { it.avatarFrame == "bearhood" }
    if (bearHeadB != null && assistant != null && message.role == MessageRole.ASSISTANT) {
        val bearReasons = message.parts.filterIsInstance<UIMessagePart.Reasoning>()
        val bearThinking = bearReasons.any { it.finishedAt == null }
        val bearSecs = bearReasons.sumOf { ((it.finishedAt ?: Clock.System.now()) - it.createdAt).inWholeSeconds }.coerceAtLeast(1)
        BearAssistantHead(
            name = bearHeadB.name?.let { skinName(it, message) } ?: assistant.name,
            avatar = assistant.avatar,
            avatarSize = bearHeadB.avatarSize ?: 40f,
            loading = loading,
            time = java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(message.createdAt.toJavaLocalDateTime()),
            think = if (musiThink != null && bearReasons.isNotEmpty()) (if (bearThinking) "在想…" else "想了想 · ${bearSecs}s") else null,
            expanded = musiThink?.value == true,
            onThink = { musiThink?.let { it.value = !it.value } },
            modifier = modifier,
        )
        return
    }
    val polaroidB = skinB?.takeIf { it.avatarFrame == "polaroid" }
    if (polaroidB != null && assistant != null && message.role == MessageRole.ASSISTANT) {
        Row(modifier = modifier.padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MusiPolaroid(assistant.name, assistant.avatar, polaroidB.avatarSize ?: 30f, polaroidB.avatarLabel.orEmpty(), loading = loading, tilt = -4f, stack = true, badge = true)
            polaroidB.name?.let {
                Text(skinName(it, message), fontSize = 11.sp, color = skinColor(polaroidB.nameColor) ?: NameColor, maxLines = 2)
            }
            // 有思考就在头像旁边飘一朵小云，点了开关 CD 面板
            val reasons = message.parts.filterIsInstance<UIMessagePart.Reasoning>()
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (musiThink != null && reasons.isNotEmpty()) {
                    val thinking = reasons.any { it.finishedAt == null }
                    val secs = reasons.sumOf { ((it.finishedAt ?: Clock.System.now()) - it.createdAt).inWholeSeconds }.coerceAtLeast(1)
                    MusiCloudLabel(if (thinking) "thinking···" else "${secs}s") { musiThink.value = !musiThink.value }
                }
                musiCaption?.let {
                    Text(
                        it,
                        fontSize = polaroidB.captionSize.sp,
                        color = skinColor(polaroidB.captionColor) ?: NameColor,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onMusiCaption?.invoke() },
                    )
                }
            }
        }
        return
    }
    if (message.role == MessageRole.ASSISTANT && (model != null || useAssistantAvatar)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
        ) {
            if (useAssistantAvatar) {
                if (showIcon) {
                    if (skinB?.avatarFrame == "bearhood") {
                        BearHood(assistant.name, assistant.avatar, skinB?.avatarSize ?: 34f, mine = false, loading = loading)
                    } else if (skinB?.avatarFrame == "polaroid") {
                        MusiPolaroid(assistant.name, assistant.avatar, skinB?.avatarSize ?: 34f, skinB?.avatarLabel.orEmpty(), loading = loading, tilt = -4f)
                    } else {
                    UIAvatar(
                        name = assistant.name,
                        modifier = Modifier.size((skinB?.avatarSize ?: 28f).dp),
                        value = assistant.avatar,
                        loading = loading,
                    )
                    }
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (settings.displaySetting.showModelName) {
                        Text(
                            text = skinB?.name?.let { skinName(it, message) } ?: assistant.name.ifEmpty { stringResource(R.string.assistant_page_default_assistant) },
                            style = NameStyle,
                            color = skinColor(skinB?.nameColor) ?: NameColor,
                            maxLines = 2,
                        )
                    }
                }
            } else if (model != null) {
                if (showIcon) {
                    AutoAIIcon(
                        name = model.modelId,
                        modifier = Modifier.size(28.dp),
                        loading = loading
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (settings.displaySetting.showModelName) {
                        Text(
                            text = skinB?.name?.let { skinName(it, message) } ?: model.displayName,
                            style = NameStyle,
                            color = skinColor(skinB?.nameColor) ?: NameColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// 消息里头像旁名字的颜色
private val NameColor = androidx.compose.ui.graphics.Color(0xFF8E8E93)

// 皮肤 name 里写 {time}，换成这条消息的时间（11-25 她要真实时间，不要写死的 13:14）
private fun skinName(name: String, message: UIMessage): String {
    val t = message.createdAt
    return name.replace("{time}", "%02d:%02d".format(t.hour, t.minute))
}
