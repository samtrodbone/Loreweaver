package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FolkTale
import com.example.data.model.FolkloreTradition
import com.example.data.model.LiteraryWorld
import com.example.data.model.StoryCharacter
import com.example.ui.TaleWeaveUiState
import com.example.ui.theme.LoreProseFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorldDetailScreen(
    world: LiteraryWorld?,
    tales: List<FolkTale>,
    weaveState: TaleWeaveUiState,
    onWeaveTale: (
        world: LiteraryWorld,
        selectedCharacters: List<StoryCharacter>,
        tradition: FolkloreTradition,
        sideQuestPrompt: String
    ) -> Unit,
    onTaleSavedNavigate: (worldId: String, taleId: String) -> Unit,
    onOpenTale: (FolkTale) -> Unit,
    onDeleteTale: (FolkTale) -> Unit,
    onBackClick: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showWeaverComposer by rememberSaveable { mutableStateOf(false) }
    var selectedCharacterNames by rememberSaveable { mutableStateOf(listOf<String>()) }
    var selectedTradition by rememberSaveable { mutableStateOf(FolkloreTradition.FIRESIDE_FAIRY_TALE) }
    var sideStoryPrompt by rememberSaveable { mutableStateOf("") }
    var pendingDeleteTale by remember { mutableStateOf<FolkTale?>(null) }

    LaunchedEffect(world?.id) {
        if (world != null) {
            selectedTradition = FolkloreTradition.entries.firstOrNull {
                it.label == world.folkloreVoice
            } ?: FolkloreTradition.FIRESIDE_FAIRY_TALE
            if (selectedCharacterNames.isEmpty() && world.characters.isNotEmpty()) {
                selectedCharacterNames = listOf(world.characters.first().name)
            }
        }
    }

    LaunchedEffect(weaveState) {
        if (weaveState is TaleWeaveUiState.Saved) {
            showWeaverComposer = false
            sideStoryPrompt = ""
            onTaleSavedNavigate(weaveState.worldId, weaveState.taleId)
        }
    }

    val isWeaving = weaveState is TaleWeaveUiState.Preparing || weaveState is TaleWeaveUiState.Streaming

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("world_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to library"
                        )
                    }
                },
                title = {
                    Text(
                        text = world?.title ?: "Loading World...",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        },
        floatingActionButton = {
            if (world != null && !showWeaverComposer && !isWeaving) {
                ExtendedFloatingActionButton(
                    onClick = {
                        selectedTab = 2
                        showWeaverComposer = true
                    },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    icon = { Icon(Icons.Rounded.HistoryEdu, contentDescription = null) },
                    text = { Text(stringResource(R.string.weave_folk_tale)) },
                    modifier = Modifier.testTag("open_weaver_fab")
                )
            }
        }
    ) { innerPadding ->
        if (world == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("World Lore") },
                        modifier = Modifier.testTag("tab_world_lore")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Cast (${world.characters.size})") },
                        modifier = Modifier.testTag("tab_characters")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Tales (${tales.size})") },
                        modifier = Modifier.testTag("tab_folk_tales")
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            item {
                                WorldBannerHeader(world)
                            }
                            item {
                                LoreSectionCard(
                                    icon = Icons.Rounded.Public,
                                    heading = "Main Plot Foundation",
                                    body = world.mainPlotBasis
                                )
                            }
                            item {
                                LoreSectionCard(
                                    icon = Icons.Rounded.Landscape,
                                    heading = "Setting & Atmosphere",
                                    body = world.settingAndPlace
                                )
                            }
                            item {
                                LoreSectionCard(
                                    icon = Icons.Rounded.Schedule,
                                    heading = "Time & Era",
                                    body = world.timeAndEra
                                )
                            }
                            if (world.themes.isNotEmpty()) {
                                item {
                                    Card(
                                        shape = MaterialTheme.shapes.large,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(18.dp)) {
                                            Text(
                                                text = "Recurring Motifs & Themes",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                world.themes.forEach { motif ->
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                                        shape = RoundedCornerShape(50)
                                                    ) {
                                                        Text(
                                                            text = motif,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            if (world.characters.isEmpty()) {
                                item {
                                    Text(
                                        text = "No named characters were isolated from this manuscript, though you can still weave a tale from the world's folk.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                items(world.characters) { character ->
                                    val isSelected = character.name in selectedCharacterNames
                                    CharacterLoreCard(
                                        character = character,
                                        isSelected = isSelected,
                                        onToggleSelect = {
                                            selectedCharacterNames = if (isSelected) {
                                                selectedCharacterNames - character.name
                                            } else {
                                                selectedCharacterNames + character.name
                                            }
                                        },
                                        onSpinTaleWithCharacter = {
                                            selectedCharacterNames = listOf(character.name)
                                            showWeaverComposer = true
                                            selectedTab = 2
                                        }
                                    )
                                }
                            }
                        }

                        2 -> {
                            item {
                                AnimatedVisibility(visible = showWeaverComposer || isWeaving) {
                                    TaleWeaverComposer(
                                        world = world,
                                        selectedCharacterNames = selectedCharacterNames,
                                        onToggleCharacter = { name ->
                                            selectedCharacterNames = if (name in selectedCharacterNames) {
                                                selectedCharacterNames - name
                                            } else {
                                                selectedCharacterNames + name
                                            }
                                        },
                                        selectedTradition = selectedTradition,
                                        onSelectTradition = { selectedTradition = it },
                                        sideStoryPrompt = sideStoryPrompt,
                                        onPromptChange = { sideStoryPrompt = it },
                                        weaveState = weaveState,
                                        onWeaveClick = {
                                            val chosen = world.characters.filter { it.name in selectedCharacterNames }
                                            onWeaveTale(world, chosen, selectedTradition, sideStoryPrompt)
                                        },
                                        onCloseComposer = { showWeaverComposer = false }
                                    )
                                }
                            }

                            if (!showWeaverComposer && !isWeaving) {
                                item {
                                    OutlinedButton(
                                        onClick = { showWeaverComposer = true },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("inline_open_weaver_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Spin a New Folk Tale Side Story")
                                    }
                                }
                            }

                            if (tales.isEmpty() && !showWeaverComposer && !isWeaving) {
                                item {
                                    Card(
                                        shape = MaterialTheme.shapes.large,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(22.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoStories,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = "No Folk Tales Woven Yet",
                                                style = MaterialTheme.typography.headlineSmall
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = "Pick characters from the cast and spin an oral-tradition side story set in this world.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(items = tales, key = { it.id }) { tale ->
                                    FolkTaleSummaryCard(
                                        tale = tale,
                                        onClick = { onOpenTale(tale) },
                                        onDeleteClick = { pendingDeleteTale = tale }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteTale?.let { tale ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTale = null },
            title = { Text("Delete Folk Tale?") },
            text = { Text("Remove \"${tale.title}\" from this world's chronicle?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTale(tale)
                    pendingDeleteTale = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTale = null }) {
                    Text("Keep")
                }
            }
        )
    }
}

@Composable
private fun WorldBannerHeader(world: LiteraryWorld) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Source: ${world.sourceName}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = world.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Default Voice: ${world.folkloreVoice}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun LoreSectionCard(
    icon: ImageVector,
    heading: String,
    body: String
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LoreProseFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CharacterLoreCard(
    character: StoryCharacter,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onSpinTaleWithCharacter: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = character.archetype,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                FilterChip(
                    selected = isSelected,
                    onClick = onToggleSelect,
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    label = { Text(if (isSelected) "Cast" else "Include") }
                )
            }

            if (character.roleInMainPlot.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Main Plot Role: ${character.roleInMainPlot}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (character.folkloreTrait.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Folklore Trait: ${character.folkloreTrait}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (character.originHook.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Untold Hook: ${character.originHook}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = LoreProseFontFamily,
                        fontStyle = FontStyle.Italic
                    ),
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSpinTaleWithCharacter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.HistoryEdu, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Spin a Folk Tale Starring ${character.name}")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaleWeaverComposer(
    world: LiteraryWorld,
    selectedCharacterNames: List<String>,
    onToggleCharacter: (String) -> Unit,
    selectedTradition: FolkloreTradition,
    onSelectTradition: (FolkloreTradition) -> Unit,
    sideStoryPrompt: String,
    onPromptChange: (String) -> Unit,
    weaveState: TaleWeaveUiState,
    onWeaveClick: () -> Unit,
    onCloseComposer: () -> Unit
) {
    val isBusy = weaveState is TaleWeaveUiState.Preparing || weaveState is TaleWeaveUiState.Streaming

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hearthside Tale Weaver",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isBusy) {
                    TextButton(onClick = onCloseComposer) {
                        Text("Hide")
                    }
                }
            }

            if (world.characters.isNotEmpty()) {
                Text(
                    text = "Select characters for this side story:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    world.characters.forEach { character ->
                        val active = character.name in selectedCharacterNames
                        FilterChip(
                            selected = active,
                            onClick = { onToggleCharacter(character.name) },
                            enabled = !isBusy,
                            label = { Text(character.name) }
                        )
                    }
                }
            }

            Text(
                text = "Oral Tradition:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FolkloreTradition.entries.forEach { tradition ->
                    FilterChip(
                        selected = selectedTradition == tradition,
                        onClick = { onSelectTradition(tradition) },
                        enabled = !isBusy,
                        label = { Text(tradition.label) }
                    )
                }
            }

            OutlinedTextField(
                value = sideStoryPrompt,
                onValueChange = onPromptChange,
                enabled = !isBusy,
                label = { Text("Side-story prompt or riddle (optional)") },
                placeholder = { Text("e.g., Tell how they crossed the frozen toll-bridge at midnight") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("side_story_prompt_input")
            )

            if (weaveState is TaleWeaveUiState.Preparing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Lighting the hearth and gathering threads...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (weaveState is TaleWeaveUiState.Streaming) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = weaveState.preview.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (weaveState.preview.epigraph.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "\"${weaveState.preview.epigraph}\"",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = LoreProseFontFamily,
                                    fontStyle = FontStyle.Italic
                                ),
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = weaveState.preview.storyBody,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LoreProseFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (weaveState is TaleWeaveUiState.Error) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = weaveState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = onWeaveClick,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("weave_tale_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isBusy) "Spinning Folk Tale..." else "Weave Folk Tale")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolkTaleSummaryCard(
    tale: FolkTale,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("tale_card_${tale.id}")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = tale.traditionStyle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${tale.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = tale.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!tale.epigraph.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "\"${tale.epigraph}\"",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = LoreProseFontFamily,
                        fontStyle = FontStyle.Italic
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = tale.storyBody,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = LoreProseFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (tale.featuredCharacters.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tale.featuredCharacters.forEach { name ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
