package com.example.productofflinefirst

import android.content.Context
import android.content.ContextParams
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.impl.model.WorkProgressDao
import androidx.work.workDataOf
import com.example.productofflinefirst.api.ApiClient
import com.example.productofflinefirst.model.Product

class FavoriteSyncWorker(
    context: Context,
    workParams: WorkerParameters
) : CoroutineWorker(context, workParams) {
    override suspend fun doWork(): Result {
        val productId = inputData.getString("productId") ?: return Result.failure()
        val isFavorite = inputData.getBoolean("isFavorite", false)

        return try {
            Log.d("TAG", "doWork: ")
            ApiClient.api.updateFavorite(productId, isFavorite)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }

    }
        companion object {
            fun enqueue(product: Product) {
                val request = OneTimeWorkRequestBuilder<FavoriteSyncWorker>()
                    .setInputData(
                        workDataOf(
                            "productId" to product.id,
                            "isFavorite" to product.isFavorite
                        )
                    )
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build()
                    ).build()

                WorkManager.getInstance(App.context).enqueue(request)
            }
    }
}