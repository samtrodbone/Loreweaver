package com.example.ui.screens

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FolkTale
import com.example.data.model.LiteraryWorld
import com.example.ui.theme.CormorantDisplayFamily
import com.example.ui.theme.LoreProseFontFamily
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaleReaderScreen(
    world: LiteraryWorld?,
    tale: FolkTale?,
    onSpinAnotherClick: () -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var firesideMode by rememberSaveable { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }

    val tts = remember(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.getDefault()
                engine?.setSpeechRate(0.94f)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                    }
                })
                ttsReady = true
            }
        }
        engine
    }

    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    val pageBackground = if (firesideMode) {
        MaterialTheme.colorScheme.inverseSurface
    } else {
        MaterialTheme.colorScheme.background
    }
    val pageText = if (firesideMode) {
        MaterialTheme.colorScheme.inverseOnSurface
    } else {
        MaterialTheme.colorScheme.onBackground
    }
    val mutedPageText = pageText.copy(alpha = 0.74f)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = pageBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = pageBackground,
                    titleContentColor = pageText,
                    navigationIconContentColor = pageText,
                    actionIconContentColor = pageText
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            tts.stop()
                            isSpeaking = false
                            onBackClick()
                        },
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to world"
                        )
                    }
                },
                title = {
                    Text(
                        text = world?.title ?: "Folk Tale",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(
                        onClick = { firesideMode = !firesideMode },
                        modifier = Modifier.testTag("reader_contrast_toggle")
                    ) {
                        Icon(
                            imageVector = if (firesideMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (firesideMode) "Switch to daylight parchment" else "Switch to fireside night reading"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (tale == null) {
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
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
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
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    if (ttsReady) {
                        FilledTonalButton(
                            onClick = {
                                if (isSpeaking) {
                                    tts.stop()
                                    isSpeaking = false
                                } else {
                                    val spokenText = buildString {
                                        append(tale.title)
                                        append(". ")
                                        if (!tale.epigraph.isNullOrBlank()) {
                                            append(tale.epigraph)
                                            append(". ")
                                        }
                                        append(tale.storyBody)
                                        if (!tale.moralProverb.isNullOrBlank()) {
                                            append(". ")
                                            append(tale.moralProverb)
                                        }
                                    }
                                    tts.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, "tale_${tale.id}")
                                }
                            },
                            modifier = Modifier.testTag("tts_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSpeaking) "Stop" else "Listen")
                        }
                    }
                }

                Text(
                    text = tale.title,
                    style = MaterialTheme.typography.displayMedium,
                    color = pageText
                )

                if (tale.featuredCharacters.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tale.featuredCharacters.forEach { name ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                if (!tale.epigraph.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                        ) {}
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "\"${tale.epigraph}\"",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = LoreProseFontFamily,
                                fontStyle = FontStyle.Italic,
                                lineHeight = 26.sp
                            ),
                            color = mutedPageText
                        )
                    }
                }

                HorizontalDivider(color = pageText.copy(alpha = 0.14f))

                val paragraphs = remember(tale.storyBody) {
                    tale.storyBody
                        .split(Regex("\\n\\s*\\n|\\n"))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                }

                paragraphs.forEachIndexed { index, paragraph ->
                    if (index == 0 && paragraph.length > 1) {
                        val dropCapAnnotated = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontFamily = CormorantDisplayFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 36.sp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                append(paragraph.first())
                            }
                            append(paragraph.drop(1))
                        }
                        Text(
                            text = dropCapAnnotated,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = LoreProseFontFamily,
                                fontSize = 17.sp,
                                lineHeight = 28.sp
                            ),
                            color = pageText
                        )
                    } else {
                        Text(
                            text = paragraph,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = LoreProseFontFamily,
                                fontSize = 17.sp,
                                lineHeight = 28.sp
                            ),
                            color = pageText
                        )
                    }
                }

                if (!tale.moralProverb.isNullOrBlank()) {
                    Surface(
                        color = if (firesideMode) {
                            pageText.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "HEARTHSIDE PROVERB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = tale.moralProverb,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = LoreProseFontFamily,
                                    fontStyle = FontStyle.Italic
                                ),
                                color = pageText
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Button(
                    onClick = {
                        tts.stop()
                        isSpeaking = false
                        onSpinAnotherClick()
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("spin_another_tale_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Spin Another Side Story in This World")
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
