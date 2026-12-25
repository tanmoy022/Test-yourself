package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.AppContainer

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(MainViewModel::class.java) -> MainViewModel(container) as T
            modelClass.isAssignableFrom(ScannerViewModel::class.java) -> ScannerViewModel(container) as T
            modelClass.isAssignableFrom(AiGeneratorViewModel::class.java) -> AiGeneratorViewModel(container) as T
            modelClass.isAssignableFrom(QuestionBankViewModel::class.java) -> QuestionBankViewModel(container) as T
            modelClass.isAssignableFrom(MockTestViewModel::class.java) -> MockTestViewModel(container) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
