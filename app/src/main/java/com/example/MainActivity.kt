package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.OkulFotoApp
import com.example.ui.OkulFotoViewModel
import com.example.ui.theme.OkulFotoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OkulFotoTheme {
                val vm: OkulFotoViewModel = viewModel()
                OkulFotoApp(viewModel = vm)
            }
        }
    }
}
