package com.kargathra.timegrapher

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.kargathra.timegrapher.data.TimegrapherViewModel
import com.kargathra.timegrapher.ui.components.MeasureButton
import com.kargathra.timegrapher.ui.screens.MainScreen
import com.kargathra.timegrapher.ui.theme.KargathraColors
import com.kargathra.timegrapher.ui.theme.KargathraTheme
import com.kargathra.timegrapher.ui.theme.MonoFamily

class MainActivity : ComponentActivity() {

    private val viewModel: TimegrapherViewModel by viewModels()

    private var hasPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        hasPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        setContent {
            KargathraTheme {
                if (hasPermission) {
                    MainScreen(viewModel)
                } else {
                    PermissionScreen(
                        onRequest = {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KargathraColors.Background)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "KARGATHRA & CO",
            fontFamily = MonoFamily,
            fontSize = 20.sp,
            letterSpacing = 3.sp,
            color = KargathraColors.Gold,
            fontWeight = FontWeight.Light
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Precision Timing Analysis",
            fontFamily = MonoFamily,
            fontSize = 12.sp,
            color = KargathraColors.TextSecondary
        )
        Spacer(Modifier.height(48.dp))
        Text(
            "Microphone access is required to\ndetect watch ticks.",
            fontFamily = MonoFamily,
            fontSize = 13.sp,
            color = KargathraColors.TextPrimary,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(32.dp))
        MeasureButton(
            isRunning = false,
            onClick = onRequest,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
