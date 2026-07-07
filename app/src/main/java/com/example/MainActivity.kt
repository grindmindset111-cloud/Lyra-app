package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.data.AppDatabase
import com.example.data.LyraRepository
import com.example.ui.ChatViewModel
import com.example.ui.GroupViewModel
import com.example.ui.MainLayout
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Bootstrap App Database and Repository
        val database = AppDatabase.getDatabase(this)
        com.example.data.NetworkService.init(this)
        com.example.data.NetworkService.registerDao(database.lyraDao())
        val repository = LyraRepository(database.lyraDao())

        // Initialize ViewModels manually (simple constructor injection as recommended)
        val chatViewModel = ChatViewModel(application, repository)
        val groupViewModel = GroupViewModel(application, repository)

        setContent {
            MyApplicationTheme {
                MainLayout(
                    chatViewModel = chatViewModel,
                    groupViewModel = groupViewModel
                )
            }
        }
    }
}
