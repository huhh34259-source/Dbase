package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BahanBakuDao {
    @Query("SELECT * FROM bahan_baku WHERE isDeleted = 0 ORDER BY nama ASC")
    fun observeAllActive(): Flow<List<BahanBakuEntity>>

    @Query("SELECT * FROM bahan_baku WHERE isDeleted = 0")
    suspend fun getAllActiveOnce(): List<BahanBakuEntity>

    @Query("SELECT * FROM bahan_baku WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BahanBakuEntity?

    @Query("SELECT * FROM bahan_baku WHERE barcode = :barcode AND isDeleted = 0 LIMIT 1")
    suspend fun getByBarcode(barcode: String): BahanBakuEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BahanBakuEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<BahanBakuEntity>)

    @Query("DELETE FROM bahan_baku WHERE syncStatus = 'SYNCED' AND isDeleted = 0")
    suspend fun clearSyncedActive()

    @Query("DELETE FROM bahan_baku WHERE id = :id")
    suspend fun hardDelete(id: String)
}

@Dao
interface MutasiStokDao {
    @Query("SELECT * FROM mutasi_stok ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<MutasiStokEntity>>

    @Query("SELECT * FROM mutasi_stok WHERE approvalStatus = 'PENDING_APPROVAL' ORDER BY timestamp DESC")
    fun observePendingApprovals(): Flow<List<MutasiStokEntity>>

    @Query("SELECT * FROM mutasi_stok ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<MutasiStokEntity>

    @Query("SELECT * FROM mutasi_stok WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MutasiStokEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MutasiStokEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MutasiStokEntity>)
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY nama ASC")
    fun observeAll(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers ORDER BY nama ASC")
    suspend fun getAllOnce(): List<SupplierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SupplierEntity>)

    @Query("DELETE FROM suppliers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PembelianDao {
    @Query("SELECT * FROM pembelian ORDER BY tanggal DESC")
    fun observeAll(): Flow<List<PembelianEntity>>

    @Query("SELECT * FROM pembelian ORDER BY tanggal DESC")
    suspend fun getAllOnce(): List<PembelianEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PembelianEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PembelianEntity>)
}

@Dao
interface StockOpnameDao {
    @Query("SELECT * FROM stock_opname ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<StockOpnameEntity>>

    @Query("SELECT * FROM stock_opname ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<StockOpnameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: StockOpnameEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<StockOpnameEntity>)
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeRecent(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<ActivityLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ActivityLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ActivityLogEntity>)
}

@Dao
interface UserMemberDao {
    @Query("SELECT * FROM user_members ORDER BY role ASC, displayName ASC")
    fun observeAll(): Flow<List<UserMemberEntity>>

    @Query("SELECT * FROM user_members")
    suspend fun getAllOnce(): List<UserMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(users: List<UserMemberEntity>)

    @Query("DELETE FROM user_members WHERE email = :email")
    suspend fun deleteByEmail(email: String)
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync_queue ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PendingSyncEntity>>

    @Query("SELECT COUNT(*) FROM pending_sync_queue")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM pending_sync_queue ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<PendingSyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingSyncEntity)

    @Query("DELETE FROM pending_sync_queue WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM pending_sync_queue")
    suspend fun clearAll()
}
