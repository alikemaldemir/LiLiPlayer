package com.liliplayer.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.liliplayer.tv.ui.navigation.AppShell
import com.liliplayer.tv.ui.theme.LiLiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LiLiTheme {
                AppShell()
            }
        }
    }
}
