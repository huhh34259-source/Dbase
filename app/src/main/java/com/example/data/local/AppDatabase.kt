package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BahanBakuEntity::class,
        MutasiStokEntity::class,
        SupplierEntity::class,
        PembelianEntity::class,
        StockOpnameEntity::class,
        ActivityLogEntity::class,
        UserMemberEntity::class,
        PendingSyncEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bahanBakuDao(): BahanBakuDao
    abstract fun mutasiStokDao(): MutasiStokDao
    abstract fun supplierDao(): SupplierDao
    abstract fun pembelianDao(): PembelianDao
    abstract fun stockOpnameDao(): StockOpnameDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun userMemberDao(): UserMemberDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gudang_bahan_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
