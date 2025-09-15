package com.example.productofflinefirst

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.productofflinefirst.model.Product
import com.example.productofflinefirst.repository.ProductsRepository
import kotlinx.coroutines.launch

class ProductViewModel ( private val repository : ProductsRepository): ViewModel() {

    val uiState = repository.uiState

    init {
        viewModelScope.launch {
            repository.refreshProducts()
        }
    }

    fun refresh() {
        viewModelScope.launch { repository.refreshProducts() }
    }

    fun toggleFavorite(product: Product) {
        viewModelScope.launch { repository.toggleFavorite(product) }
    }

}