package com.muteify.app.feature.assistant

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.core.common.asString
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.ai.AiProvider
import com.muteify.app.data.ai.Assistant
import com.muteify.app.data.ai.Chat
import com.muteify.app.data.ai.ChatEntry
import com.muteify.app.data.ai.Endpoint
import com.muteify.app.data.ai.Step
import com.muteify.app.data.ai.localUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Page { SETUP, CONNECT, CHAT }

/** The chat with the model the user connects; [dock] is the mini player, shown above the field. */
@Composable
fun AssistantScreen(onBack: () -> Unit, onOpenPlaylist: (Long) -> Unit, dock: @Composable () -> Unit) {
    val assistant = appContainer().assistant
    val chat by assistant.chat.collectAsStateWithLifecycle()
    var endpoint by remember { mutableStateOf(assistant.settings.endpoint()) }
    var page by rememberSaveable { mutableStateOf(if (endpoint == null) Page.SETUP else Page.CHAT) }
    var choosing by rememberSaveable { mutableStateOf(assistant.settings.provider ?: AiProvider.GEMINI) }

    BackHandler(enabled = page == Page.CONNECT || (page == Page.SETUP && endpoint != null)) {
        page = if (page == Page.CONNECT) Page.SETUP else Page.CHAT
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            // The keyboard covers the navigation bar, so only the taller of the two counts.
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        TopBar(
            model = endpoint?.model,
            onBack = {
                when {
                    page == Page.CONNECT -> page = Page.SETUP
                    page == Page.SETUP && endpoint != null -> page = Page.CHAT
                    else -> onBack()
                }
            },
            onNewChat = assistant::reset.takeIf { page == Page.CHAT && chat.entries.isNotEmpty() },
            onSettings = { page = Page.SETUP }.takeIf { page == Page.CHAT },
        )
        when (page) {
            Page.SETUP -> Setup { provider ->
                choosing = provider
                page = Page.CONNECT
            }
            Page.CONNECT -> Connect(assistant, choosing) {
                endpoint = assistant.settings.endpoint()
                page = if (endpoint == null) Page.SETUP else Page.CHAT
            }
            Page.CHAT -> {
                Conversation(assistant, chat, onOpenPlaylist)
                dock()
                Composer(chat.busy, assistant::send, assistant::stop)
            }
        }
    }
}

@Composable
private fun Orb(size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(MuteifyColors.BrandGradient),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.AutoAwesome, null, tint = MuteifyColors.OnLime, modifier = Modifier.size((size / 2).dp))
    }
}

@Composable
private fun TopBar(model: String?, onBack: () -> Unit, onNewChat: (() -> Unit)?, onSettings: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
        Orb(36)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(stringResource(R.string.ai_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                model ?: stringResource(R.string.ai_not_connected),
                style = MaterialTheme.typography.labelMedium,
                color = MuteifyColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        onNewChat?.let { IconButton(onClick = it) { Icon(Icons.Outlined.AddComment, stringResource(R.string.ai_new_chat)) } }
        onSettings?.let { IconButton(onClick = it) { Icon(Icons.Outlined.Settings, stringResource(R.string.ai_settings)) } }
    }
}

private fun description(provider: AiProvider) = when (provider) {
    AiProvider.GEMINI -> R.string.ai_provider_gemini
    AiProvider.OPENAI -> R.string.ai_provider_openai
    AiProvider.ANTHROPIC -> R.string.ai_provider_anthropic
    AiProvider.OPENROUTER -> R.string.ai_provider_openrouter
    AiProvider.OLLAMA -> R.string.ai_provider_ollama
    AiProvider.LM_STUDIO -> R.string.ai_provider_lmstudio
    AiProvider.CUSTOM -> R.string.ai_provider_custom
}

/** The providers to choose from, services and programs on the network apart. */
@Composable
private fun ColumnScope.Setup(onChoose: (AiProvider) -> Unit) {
    LazyColumn(
        Modifier.weight(1f),
        contentPadding = PaddingValues(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item {
            Text(stringResource(R.string.ai_setup_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.ai_setup_text),
                color = MuteifyColors.TextSecondary,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm),
            )
        }
        for (local in listOf(false, true)) {
            item {
                Text(
                    stringResource(if (local) R.string.ai_group_local else R.string.ai_group_cloud),
                    style = MaterialTheme.typography.labelLarge,
                    color = MuteifyColors.LimeSoft,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
            items(AiProvider.entries.filter { it.local == local }) { provider ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(Corners.Panel)
                        .background(MuteifyColors.Surface)
                        .border(1.dp, MuteifyColors.Outline, Corners.Panel)
                        .clickable { onChoose(provider) }
                        .padding(Spacing.lg),
                ) {
                    Text(provider.label, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(description(provider)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MuteifyColors.TextSecondary,
                    )
                }
            }
        }
        item {
            Text(
                stringResource(R.string.ai_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MuteifyColors.TextTertiary,
                modifier = Modifier.padding(top = Spacing.md),
            )
        }
    }
}

/** The address or key of one provider, then the choice of its model. */
@Composable
private fun ColumnScope.Connect(assistant: Assistant, provider: AiProvider, onDone: () -> Unit) {
    val settings = assistant.settings
    var url by rememberSaveable(provider) { mutableStateOf(if (provider.local) settings.url(provider) else "") }
    var key by remember(provider) { mutableStateOf("") }
    var saved by remember(provider) { mutableStateOf(settings.key(provider) != null) }
    var models by remember(provider) { mutableStateOf<List<String>?>(null) }
    var error by remember(provider) { mutableStateOf<UiText?>(null) }
    var loading by remember(provider) { mutableStateOf(false) }
    var filter by rememberSaveable(provider) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current

    fun connect() {
        val address = if (provider.local) localUrl(url) else provider.url
        if (address == null) {
            error = UiText.of(R.string.ai_error_url)
            return
        }
        val secret = key.trim().ifEmpty { settings.key(provider) }
        if (secret == null && !provider.local) return
        loading = true
        error = null
        scope.launch {
            try {
                val found = assistant.models(Endpoint(provider, address, secret, ""))
                // Kept only once they worked.
                if (provider.local) {
                    settings.setUrl(provider, address)
                    url = address
                }
                if (key.isNotBlank()) {
                    settings.setKey(provider, key)
                    saved = true
                    key = ""
                }
                models = found
                if (found.isEmpty()) error = UiText.of(R.string.ai_error_no_models)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = (e as? UserFacingException)?.text ?: UiText.of(R.string.ai_error_stream)
            }
            loading = false
        }
    }
    LaunchedEffect(provider) { if (saved || (provider.local && url.isNotEmpty())) connect() }

    LazyColumn(
        Modifier.weight(1f),
        contentPadding = PaddingValues(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item {
            Text(provider.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(description(provider)), color = MuteifyColors.TextSecondary)
        }
        if (provider.local) {
            item {
                Text(
                    stringResource(R.string.ai_local_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuteifyColors.TextSecondary,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.ai_url)) },
                    placeholder = { Text("192.168.1.10:${provider.port}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                )
            }
        }
        item {
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = {
                    Text(stringResource(if (provider.local) R.string.ai_key_optional else R.string.ai_key))
                },
                placeholder = { if (saved) Text(stringResource(R.string.ai_key_saved)) },
                visualTransformation = if (key.isEmpty()) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row {
                provider.helpUrl?.let { help ->
                    TextButton(onClick = { uri.openUri(help) }) {
                        Text(stringResource(if (provider.local) R.string.ai_get_program else R.string.ai_get_key))
                    }
                }
                if (saved) {
                    TextButton(onClick = {
                        settings.setKey(provider, "")
                        saved = false
                        models = null
                    }) { Text(stringResource(R.string.ai_forget_key)) }
                }
            }
        }
        item {
            PrimaryButton(
                label = stringResource(if (loading) R.string.ai_connecting else R.string.ai_connect),
                onClick = ::connect,
                enabled = !loading && (if (provider.local) url.isNotBlank() else saved || key.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        error?.let { item { Text(it.asString(), color = MuteifyColors.Error) } }
        val found = models ?: return@LazyColumn
        item {
            Text(
                stringResource(R.string.ai_choose_model),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = Spacing.md),
            )
            if (found.size > 8) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text(stringResource(R.string.ai_filter_models)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(found.filter { it.contains(filter, ignoreCase = true) }, key = { it }) { model ->
            val chosen = model == settings.model(provider)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Corners.Row)
                    .background(if (chosen) MuteifyColors.SurfaceHighest else MuteifyColors.Surface)
                    .clickable {
                        settings.provider = provider
                        settings.setModel(provider, model)
                        onDone()
                    }
                    .padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(model, Modifier.weight(1f))
                if (chosen) Icon(Icons.Filled.Check, null, tint = MuteifyColors.Lime)
            }
        }
    }
}

@Composable
private fun ColumnScope.Conversation(assistant: Assistant, chat: Chat, onOpenPlaylist: (Long) -> Unit) {
    val list = rememberLazyListState()
    val container = appContainer()
    // Follows the newest words, unless the user went up to read.
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(list.isScrollInProgress) { if (!list.isScrollInProgress) follow = !list.canScrollForward }
    LaunchedEffect(chat) {
        // The last item is an empty one: scrolling to it shows the end of the one before.
        if (follow && chat.entries.isNotEmpty()) list.scrollToItem(chat.entries.size + 1)
    }
    if (chat.entries.isEmpty()) {
        Welcome(assistant::send)
        return
    }
    LazyColumn(
        state = list,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        itemsIndexed(chat.entries) { index, entry ->
            when (entry) {
                is ChatEntry.User -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        entry.text,
                        color = MuteifyColors.OnLime,
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                            .background(MuteifyColors.Lime)
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    )
                }
                is ChatEntry.Reply -> Text(markdown(entry.text))
                is ChatEntry.Tool -> StepCard(
                    entry.step,
                    onOpenPlaylist = onOpenPlaylist,
                    onUndo = {
                        assistant.undo(index) { step -> step.removed?.let { container.library.restoreEntries(it) } }
                    },
                )
                is ChatEntry.Error -> Text(
                    entry.message.asString(),
                    color = MuteifyColors.Error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Corners.Panel)
                        .background(MuteifyColors.Error.copy(alpha = 0.12f))
                        .padding(Spacing.md),
                )
            }
        }
        val last = chat.entries.lastOrNull()
        if (chat.busy && last !is ChatEntry.Reply && (last as? ChatEntry.Tool)?.step?.done != false) {
            item { Thinking() }
        }
        item { Spacer(Modifier.height(1.dp)) }
    }
}

@Composable
private fun ColumnScope.Welcome(onSend: (String) -> Unit) {
    val ideas = listOf(R.string.ai_idea_play, R.string.ai_idea_playlist, R.string.ai_idea_taste, R.string.ai_idea_organize)
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item {
            Spacer(Modifier.height(Spacing.xl))
            Orb(72)
        }
        item { Text(stringResource(R.string.ai_welcome_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item { Text(stringResource(R.string.ai_welcome_text), color = MuteifyColors.TextSecondary) }
        items(ideas) { idea ->
            val words = stringResource(idea)
            Text(
                words,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Corners.Panel)
                    .border(1.dp, MuteifyColors.Outline, Corners.Panel)
                    .clickable { onSend(words) }
                    .padding(Spacing.lg),
            )
        }
    }
}

private fun icon(tool: String): ImageVector = when (tool) {
    "search_songs" -> Icons.Filled.Search
    "play" -> Icons.Filled.PlayArrow
    "add_to_queue" -> Icons.AutoMirrored.Filled.QueueMusic
    "player_control" -> Icons.Filled.Tune
    "get_state" -> Icons.Filled.Equalizer
    "list_playlists", "get_playlist" -> Icons.Filled.LibraryMusic
    "get_taste" -> Icons.Filled.Favorite
    "create_playlist" -> Icons.AutoMirrored.Filled.PlaylistAdd
    else -> Icons.Filled.EditNote
}

/** One thing the assistant did: what, how it went, and the songs it touched. */
@Composable
private fun StepCard(step: Step, onOpenPlaylist: (Long) -> Unit, onUndo: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Corners.Panel)
            .background(MuteifyColors.Surface)
            .border(1.dp, MuteifyColors.Outline, Corners.Panel)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon(step.tool), null, tint = MuteifyColors.LimeSoft, modifier = Modifier.size(18.dp))
            Text(
                step.title.asString(),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).padding(horizontal = Spacing.sm),
            )
            when {
                !step.done -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MuteifyColors.Lime)
                step.failed -> Icon(Icons.Filled.Close, stringResource(R.string.ai_failed), tint = MuteifyColors.Error, modifier = Modifier.size(18.dp))
                else -> Icon(Icons.Filled.Check, stringResource(R.string.ai_done), tint = MuteifyColors.Lime, modifier = Modifier.size(18.dp))
            }
        }
        if (step.detail.isNotEmpty()) {
            val words = step.detail.map { it.asString() }.joinToString(" · ")
            Text(
                words,
                style = MaterialTheme.typography.bodySmall,
                color = MuteifyColors.TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (step.songs.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(step.songs.take(12)) { song ->
                    Column(Modifier.width(76.dp)) {
                        AsyncImage(
                            model = song.artworkUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(76.dp).clip(Corners.Compact).background(MuteifyColors.SurfaceHigh),
                        )
                        Text(song.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            song.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = MuteifyColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (step.done && (step.playlistId != null || step.removed != null)) {
            Row {
                step.playlistId?.let { id ->
                    TextButton(onClick = { onOpenPlaylist(id) }) { Text(stringResource(R.string.ai_open_playlist)) }
                }
                if (step.removed != null) TextButton(onClick = onUndo) { Text(stringResource(R.string.ai_undo)) }
            }
        }
    }
}

@Composable
private fun Thinking() {
    val pulse by rememberInfiniteTransition(label = "thinking").animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "thinking",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).alpha(pulse).clip(CircleShape).background(MuteifyColors.Lime))
        Text(
            stringResource(R.string.ai_thinking),
            color = MuteifyColors.TextSecondary,
            modifier = Modifier.padding(start = Spacing.sm),
        )
    }
}

@Composable
private fun Composer(busy: Boolean, onSend: (String) -> Unit, onStop: () -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = { Text(stringResource(R.string.ai_placeholder)) },
            shape = RoundedCornerShape(24.dp),
            maxLines = 5,
            modifier = Modifier.weight(1f),
        )
        val active = busy || draft.isNotBlank()
        Box(
            Modifier
                .padding(start = Spacing.sm)
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) MuteifyColors.Lime else MuteifyColors.SurfaceHigh)
                .clickable(enabled = active) {
                    if (busy) {
                        onStop()
                    } else {
                        onSend(draft)
                        draft = ""
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (busy) Icons.Filled.Stop else Icons.Filled.ArrowUpward,
                contentDescription = stringResource(if (busy) R.string.ai_stop else R.string.ai_send),
                tint = if (active) MuteifyColors.OnLime else MuteifyColors.TextTertiary,
            )
        }
    }
}

/** The little of Markdown that short answers use: bold, bullets and headings. */
internal fun markdown(text: String): AnnotatedString = buildAnnotatedString {
    text.trim().lines().forEachIndexed { i, raw ->
        if (i > 0) append('\n')
        var line = raw.trimStart()
        val heading = line.startsWith("#")
        if (heading) line = line.trimStart('#').trimStart()
        if (line.startsWith("- ") || line.startsWith("* ")) line = "• " + line.drop(2)
        line.split("**").forEachIndexed { part, words ->
            if (part % 2 == 1 || heading) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(words) } else append(words)
        }
    }
}
