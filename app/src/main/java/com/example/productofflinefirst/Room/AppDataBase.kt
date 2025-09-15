package com.example.productofflinefirst.Room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.productofflinefirst.model.Product

@Database(entities = [Product::class], version = 1)
abstract class AppDataBase : RoomDatabase() {
    abstract fun productDao(): ProductDao


    object DatabaseProvider {
        private var db: AppDataBase? = null

        fun getDatabase(context: Context): AppDataBase {
            return db ?: Room.databaseBuilder(
                context.applicationContext,
                AppDataBase::class.java,
                "product_database"
            ).fallbackToDestructiveMigration()
                .build().also { db = it }
        }
    }
}