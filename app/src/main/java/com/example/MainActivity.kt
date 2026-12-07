package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.example.ui.navigation.NovaReadAppScaffold
import com.example.ui.theme.NovaReadTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as NovaReadApplication).container
        setContent {
            NovaReadTheme {
                NovaReadAppScaffold(container = container)
            }
        }
    }
}
