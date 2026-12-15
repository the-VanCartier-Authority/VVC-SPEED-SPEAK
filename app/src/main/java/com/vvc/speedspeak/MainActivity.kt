package com.vvc.speedspeak

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vvc.speedspeak.ui.DictationScreen
import com.vvc.speedspeak.ui.MainScreen
import com.vvc.speedspeak.ui.theme.VvcSpeedSpeakTheme
import com.vvc.speedspeak.ui.theme.ObsidianBackground
import com.vvc.speedspeak.viewmodel.DictationViewModel
import com.vvc.speedspeak.viewmodel.VvcSpeedSpeakViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VvcSpeedSpeakTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBackground
                ) {
                    val dictation: DictationViewModel = viewModel()
                    val reader: VvcSpeedSpeakViewModel = viewModel()
                    var showReader by rememberSaveable { mutableStateOf(false) }
                    DisposableEffect(dictation) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_STOP) dictation.stop()
                        }
                        lifecycle.addObserver(observer)
                        onDispose { lifecycle.removeObserver(observer) }
                    }
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        TabRow(selectedTabIndex = if (showReader) 1 else 0) {
                            Tab(selected = !showReader, onClick = {
                                reader.stop()
                                showReader = false
                            }, text = { Text("Dictado") })
                            Tab(selected = showReader, onClick = {
                                dictation.stop()
                                showReader = true
                            }, text = { Text("Lector") })
                        }
                        if (showReader) MainScreen(viewModel = reader) else DictationScreen(dictation)
                    }
                }
            }
        }
    }
}
