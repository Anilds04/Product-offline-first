package com.example.productofflinefirst.repository

import com.example.productofflinefirst.FavoriteSyncWorker
import com.example.productofflinefirst.Room.ProductDao
import com.example.productofflinefirst.api.ProductsApi
import com.example.productofflinefirst.model.Product
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ProductsRepository(
    val api: ProductsApi,
    val dao: ProductDao,
    val scope : CoroutineScope
) {

    private val _uiState = MutableStateFlow<ProductUiState>(ProductUiState.Loading)
    val uiState : StateFlow<ProductUiState> = _uiState


    init {

        scope.launch {
            dao.getAllProducts().collect{
                list->
                if(list.isEmpty())
                    _uiState.value = ProductUiState.Loading
                else
                    _uiState.value = ProductUiState.Success(list)
            }
        }
    }


    suspend fun refreshProducts(){
        try{
            val fetched = api.getProducts()
            dao.insertAll(fetched)
        }
        catch(e : Exception) {
            _uiState.value = ProductUiState.Error("Failed to load: ${e.message}")
        }

    }


    suspend fun toggleFavorite(product: Product) {
        dao.update(product.copy(isFavorite = !product.isFavorite))
        FavoriteSyncWorker.enqueue(product)
    }
}