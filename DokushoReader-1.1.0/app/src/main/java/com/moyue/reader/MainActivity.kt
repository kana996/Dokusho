package com.moyue.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.moyue.reader.ui.AppRoot
import com.moyue.reader.ui.AppViewModel
import com.moyue.reader.ui.theme.MoYueTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MoYueTheme(themeMode = viewModel.settings.themeMode) {
                AppRoot(viewModel = viewModel, incomingUri = intent?.data)
            }
        }
    }
}
