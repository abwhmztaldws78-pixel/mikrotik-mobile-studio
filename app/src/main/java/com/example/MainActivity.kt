package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.ui.StudioApp
import com.example.ui.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MikroTikStudioApp
        val viewModel = ViewModelProvider(
            this,
            StudioViewModel.Factory(app.repository)
        )[StudioViewModel::class.java]

        setContent {
            StudioApp(viewModel = viewModel)
        }
    }
}
