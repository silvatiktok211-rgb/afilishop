package com.afilishop.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModelProvider
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.ui.AfiliShopApp
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.theme.AfiliShopTheme

class MainActivity : ComponentActivity() {
    private val repository by lazy { AfiliShopRepository(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AfiliShopTheme {
                val factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return AfiliShopViewModel(repository) as T
                    }
                }
                val viewModel: AfiliShopViewModel = viewModel(factory = factory)
                AfiliShopApp(viewModel = viewModel, initialIntent = intent)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
