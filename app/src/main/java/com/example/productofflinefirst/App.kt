package com.example.productofflinefirst

import android.app.Application
import android.content.Context
import com.example.productofflinefirst.Room.AppDataBase
import com.example.productofflinefirst.api.ApiClient
import com.example.productofflinefirst.repository.ProductsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class App : Application() {
    lateinit var repository: ProductsRepository
        private set

    companion object {
        lateinit var context: Context
            private set
    }

    override fun onCreate() {
        super.onCreate()
        context = this
        val db = AppDataBase.DatabaseProvider.getDatabase(this)
        repository = ProductsRepository(ApiClient.api,db.productDao(), CoroutineScope(Dispatchers.IO))
    }
}