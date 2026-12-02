package com.example.data.remote

import com.example.data.local.ActivityLogEntity
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.local.PembelianEntity
import com.example.data.local.StockOpnameEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.UserMemberEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreCloudSync(
    private val firestore: FirebaseFirestore
) {
    private fun requireUserId(): String {
        return Firebase.auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Pengguna harus login dengan Google sebelum mengakses Firestore.")
    }

    private fun userRoot(uid: String) = firestore.collection("users").document(uid)

    private fun <T> observeSubcollection(
        uid: String,
        subcollection: String,
        queryTransform: (Query) -> Query = { it },
        mapper: (com.google.firebase.firestore.QuerySnapshot) -> List<T>
    ): Flow<Result<List<T>>> = flow {
        val currentUid = requireUserId()
        if (currentUid != uid) {
            emit(Result.failure(IllegalStateException("Sesi pengguna berubah.")))
            return@flow
        }
        val path = "users/$uid/$subcollection"
        val baseQuery = queryTransform(userRoot(uid).collection(subcollection))
        emitAll(
            baseQuery.snapshots()
                .map { snapshot -> Result.success(mapper(snapshot)) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && Firebase.auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    emit(Result.failure(firestoreError ?: error))
                }
        )
    }

    fun observeMaterials(uid: String): Flow<Result<List<BahanBakuEntity>>> =
        observeSubcollection(
            uid = uid,
            subcollection = "materials",
            queryTransform = { it.whereEqualTo("deleted", false) }
        ) { snap ->
            snap.toObjects(FsMaterial::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    fun observeMovements(uid: String): Flow<Result<List<MutasiStokEntity>>> =
        observeSubcollection(
            uid = uid,
            subcollection = "movements",
            queryTransform = { it.orderBy("timestampMs", Query.Direction.DESCENDING).limit(200) }
        ) { snap ->
            snap.toObjects(FsMovement::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    fun observeSuppliers(uid: String): Flow<Result<List<SupplierEntity>>> =
        observeSubcollection(uid = uid, subcollection = "suppliers") { snap ->
            snap.toObjects(FsSupplier::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    fun observePurchases(uid: String): Flow<Result<List<PembelianEntity>>> =
        observeSubcollection(
            uid = uid,
            subcollection = "purchases",
            queryTransform = { it.orderBy("tanggalMs", Query.Direction.DESCENDING).limit(200) }
        ) { snap ->
            snap.toObjects(FsPurchase::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    fun observeOpnames(uid: String): Flow<Result<List<StockOpnameEntity>>> =
        observeSubcollection(
            uid = uid,
            subcollection = "opnames",
            queryTransform = { it.orderBy("timestampMs", Query.Direction.DESCENDING).limit(200) }
        ) { snap ->
            snap.toObjects(FsOpname::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    fun observeActivityLogs(uid: String): Flow<Result<List<ActivityLogEntity>>> =
        observeSubcollection(
            uid = uid,
            subcollection = "activity_logs",
            queryTransform = { it.orderBy("timestampMs", Query.Direction.DESCENDING).limit(150) }
        ) { snap ->
            snap.toObjects(FsActivityLog::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    fun observeTeamMembers(uid: String): Flow<Result<List<UserMemberEntity>>> =
        observeSubcollection(uid = uid, subcollection = "team_members") { snap ->
            snap.toObjects(FsTeamMember::class.java, ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
        }

    suspend fun upsertMaterial(item: BahanBakuEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(item.id)
        var path = "users/unauthenticated/materials/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("materials").document(docId)
            path = ref.path
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(item.toFsUpdateMap()).await()
            } else {
                ref.set(item.toFsCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteMaterial(item: BahanBakuEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(item.id)
        var path = "users/unauthenticated/materials/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("materials").document(docId)
            path = ref.path
            if (ref.get().await().exists()) {
                ref.update(item.copy(isDeleted = true).toFsUpdateMap()).await()
            } else {
                ref.set(item.copy(isDeleted = true).toFsCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertMovement(mutasi: MutasiStokEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(mutasi.id)
        var path = "users/unauthenticated/movements/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("movements").document(docId)
            path = ref.path
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(mutasi.toFsApprovalUpdateMap()).await()
            } else {
                ref.set(mutasi.toFsCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSupplier(supplier: SupplierEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(supplier.id)
        var path = "users/unauthenticated/suppliers/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("suppliers").document(docId)
            path = ref.path
            if (ref.get().await().exists()) {
                ref.update(supplier.toFsUpdateMap()).await()
            } else {
                ref.set(supplier.toFsCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(supplierId: String): Result<Unit> {
        val docId = sanitizeFirestoreId(supplierId)
        var path = "users/unauthenticated/suppliers/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("suppliers").document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addPurchase(purchase: PembelianEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(purchase.id)
        var path = "users/unauthenticated/purchases/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("purchases").document(docId)
            path = ref.path
            ref.set(purchase.toFsCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addOpname(opname: StockOpnameEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(opname.id)
        var path = "users/unauthenticated/opnames/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("opnames").document(docId)
            path = ref.path
            ref.set(opname.toFsCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addActivityLog(log: ActivityLogEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(log.id)
        var path = "users/unauthenticated/activity_logs/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("activity_logs").document(docId)
            path = ref.path
            ref.set(log.toFsCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertTeamMember(member: UserMemberEntity): Result<Unit> {
        val docId = sanitizeFirestoreId(member.email.lowercase())
        var path = "users/unauthenticated/team_members/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("team_members").document(docId)
            path = ref.path
            if (ref.get().await().exists()) {
                ref.update(member.toFsUpdateMap()).await()
            } else {
                ref.set(member.toFsCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMember(email: String): Result<Unit> {
        val docId = sanitizeFirestoreId(email.lowercase())
        var path = "users/unauthenticated/team_members/$docId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("team_members").document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
