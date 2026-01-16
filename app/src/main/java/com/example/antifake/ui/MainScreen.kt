package com.example.antifake.ui

import android.app.Activity
import android.net.Uri
import android.view.ViewGroup
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.antifake.analyzer.VideoAnalyzer
import com.example.antifake.model.C2PAResult
import kotlinx.coroutines.launch

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as? Activity

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var playbackError by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<String?>(null) }

    // Лаунчер для выбора видео
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            selectedVideoUri = it
            playbackError = false
            checkResult = null
            checking = true

            scope.launch {
                checkResult = when (val result = VideoAnalyzer.checkVideo(context, it)) {
                    is C2PAResult.Found -> {
                        val src = result.sources.joinToString { it.name }
                        "Обнаружены маркеры C2PA\nИсточник: $src\nКоличество: ${result.count}"
                    }
                    C2PAResult.NotFound -> "Маркеры C2PA не обнаружены"
                    is C2PAResult.Error -> "Ошибка анализа: ${result.message}"
                }




                checking = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Кнопка выбора видео
        Button(onClick = { videoPickerLauncher.launch("video/*") }) {
            Text(text = "Выбрать видео")
        }

        // Видео
        selectedVideoUri?.let { uri ->
            key(uri) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(uri)
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                            setOnErrorListener { _, _, _ ->
                                playbackError = true
                                true
                            }
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                500
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(500.dp)
                )
            }
        }

        if (playbackError) {
            Text(
                text = "Ошибка воспроизведения, попробуйте другое видео",
                color = MaterialTheme.colorScheme.error
            )
        }

        if (checking) {
            Text(
                text = "Идет проверка...",
                style = MaterialTheme.typography.bodyLarge
            )
        }

        checkResult?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyLarge
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Кнопка выхода
        Button(onClick = { activity?.finish() }) {
            Text(text = "Выход из приложения")
        }
    }
}
