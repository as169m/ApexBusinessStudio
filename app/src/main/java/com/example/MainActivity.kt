package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.ApexAppShell
import com.example.viewmodel.ApexStudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge and render Apex Business Studio.
        enableEdgeToEdge()
        setContent {
            val studioViewModel: ApexStudioViewModel = viewModel()
            ApexAppShell(viewModel = studioViewModel)
        }
    }
}
