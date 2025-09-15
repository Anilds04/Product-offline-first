package com.example.productofflinefirst.api

import com.example.productofflinefirst.model.Product
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ProductsApi {

    @GET("products")
    suspend fun getProducts() : List<Product>


    @POST("products/{id}/favorite")
    suspend fun updateFavorite(@Path("id") id: String, @Query("favorite") isFavorite: Boolean)
}