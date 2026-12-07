package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing Firestore."
        }
        return uid
    }

    private fun sanitizeDocId(raw: String, fallbackPrefix: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        return cleaned.ifBlank { "${fallbackPrefix}_${System.currentTimeMillis()}" }
    }

    private suspend fun getDocumentFresh(docRef: com.google.firebase.firestore.DocumentReference): DocumentSnapshot {
        return try {
            docRef.get(Source.SERVER).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            docRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            docRef.get().await()
        }
    }

    fun observeUserProfile(userId: String): Flow<UserSyncProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("f20Users").document(uid)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserSyncProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMacroRules(userId: String): Flow<List<MacroRule>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val colRef = db.collection("f20Users").document(uid).collection("macroRules")
        val path = colRef.path
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudMacroRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeValidatedTasks(userId: String): Flow<List<ValidatedTaskRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val query = db.collection("f20Users").document(uid)
            .collection("validatedTasks")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80L)
        val path = "f20Users/$uid/validatedTasks"
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudValidatedTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureAndSyncProfile(
        userId: String,
        email: String,
        displayName: String,
        settings: AppSettings,
        stats: LifetimeStats
    ): Result<Unit> {
        var docPath = "f20Users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("f20Users").document(uid)
            docPath = docRef.path
            val existing = getDocumentFresh(docRef)
            val safeEmail = email.trim().take(254)
            val safeName = displayName.trim().take(120)
            val installedCode = BuildConfig.VERSION_CODE.coerceAtLeast(1).toLong()
            val installedName = BuildConfig.VERSION_NAME.trim().ifBlank { "1.3.0" }.take(40)
            val canPartialUpdate = existing.exists() &&
                existing.getString("userId") == uid &&
                existing.get("createdAt") is Timestamp
            if (!canPartialUpdate) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "totalFollows" to stats.totalFollows.coerceAtLeast(0).toLong(),
                    "totalChecks" to stats.totalChecks.coerceAtLeast(0).toLong(),
                    "totalSkipped" to stats.totalSkipped.coerceAtLeast(0).toLong(),
                    "totalSessionEarningsUsd" to stats.totalSessionEarningsUsd.coerceAtLeast(0.0),
                    "relaunchLinkOnReturn" to settings.relaunchLinkOnReturn,
                    "keepOverlayInBackground" to settings.keepOverlayInBackground,
                    "defaultLinkDelaySeconds" to settings.defaultLinkDelaySeconds.coerceIn(0, 60).toLong(),
                    "defaultVerifyDelaySeconds" to settings.defaultVerifyDelaySeconds.coerceIn(0, 60).toLong(),
                    "overlayTaskClickDelayMs" to settings.overlayTaskClickDelayMs.coerceIn(100, 15000).toLong(),
                    "overlayReturnDelayMs" to settings.overlayReturnDelayMs.coerceIn(500, 30000).toLong(),
                    "installedVersionCode" to installedCode,
                    "installedVersionName" to installedName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "totalFollows" to stats.totalFollows.coerceAtLeast(0).toLong(),
                    "totalChecks" to stats.totalChecks.coerceAtLeast(0).toLong(),
                    "totalSkipped" to stats.totalSkipped.coerceAtLeast(0).toLong(),
                    "totalSessionEarningsUsd" to stats.totalSessionEarningsUsd.coerceAtLeast(0.0),
                    "relaunchLinkOnReturn" to settings.relaunchLinkOnReturn,
                    "keepOverlayInBackground" to settings.keepOverlayInBackground,
                    "defaultLinkDelaySeconds" to settings.defaultLinkDelaySeconds.coerceIn(0, 60).toLong(),
                    "defaultVerifyDelaySeconds" to settings.defaultVerifyDelaySeconds.coerceIn(0, 60).toLong(),
                    "overlayTaskClickDelayMs" to settings.overlayTaskClickDelayMs.coerceIn(100, 15000).toLong(),
                    "overlayReturnDelayMs" to settings.overlayReturnDelayMs.coerceIn(500, 30000).toLong(),
                    "installedVersionCode" to installedCode,
                    "installedVersionName" to installedName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertMacroRule(userId: String, rule: MacroRule): Result<Unit> {
        val docId = sanitizeDocId(rule.id, "rule")
        var docPath = "f20Users/$userId/macroRules/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("f20Users").document(uid).collection("macroRules").document(docId)
            docPath = docRef.path
            val snap = getDocumentFresh(docRef)
            val canPartialUpdate = snap.exists() &&
                snap.getString("userId") == uid &&
                snap.get("createdAt") is Timestamp
            if (!canPartialUpdate) {
                docRef.set(CloudMacroRule.toCreateMap(uid, rule)).await()
            } else {
                docRef.update(CloudMacroRule.toUpdateMap(rule)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchMacroRuleFromServer(userId: String, ruleId: String): Result<MacroRule?> {
        val docId = sanitizeDocId(ruleId, "rule")
        var docPath = "f20Users/$userId/macroRules/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("f20Users").document(uid).collection("macroRules").document(docId)
            docPath = docRef.path
            val snapshot = try {
                docRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                docRef.get().await()
            }
            val parsed = if (snapshot.exists()) {
                snapshot.toObject(
                    CloudMacroRule::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDomain()
            } else {
                null
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchAllMacroRulesFromServer(userId: String): Result<List<MacroRule>> {
        var colPath = "f20Users/$userId/macroRules"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val colRef = db.collection("f20Users").document(uid).collection("macroRules")
            colPath = colRef.path
            val snapshot = try {
                colRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                colRef.get().await()
            }
            val parsed = snapshot.toObjects(
                CloudMacroRule::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).map { it.toDomain() }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    /**
     * Updates or pulls ONLY one specific macro rule for [userId].
     * If [forcePushLocal] is false and Firestore already has this macro, returns the server version;
     * otherwise writes [localRule] to Firestore and returns it. Never touches other macros or appUpdates.
     */
    suspend fun syncSingleMacroRule(
        userId: String,
        localRule: MacroRule,
        forcePushLocal: Boolean = false
    ): Result<Pair<MacroRule, Boolean>> {
        if (!forcePushLocal) {
            val serverResult = fetchMacroRuleFromServer(userId, localRule.id)
            if (serverResult.isFailure) {
                return Result.failure(serverResult.exceptionOrNull() ?: Exception("Erreur Firestore"))
            }
            val remoteRule = serverResult.getOrNull()
            if (remoteRule != null) {
                return Result.success(remoteRule to true)
            }
        }
        val writeResult = upsertMacroRule(userId, localRule)
        return if (writeResult.isSuccess) {
            Result.success(localRule to false)
        } else {
            Result.failure(writeResult.exceptionOrNull() ?: Exception("Erreur écriture macro"))
        }
    }

    suspend fun synchroniserMacroOfficielle(userId: String, ruleId: String): Result<MacroRule> {
        val official = MacroRepository.officialPresetRuleById(ruleId)
            ?: return Result.failure(IllegalArgumentException("Macro officielle inconnue : $ruleId"))
        return upsertMacroRule(userId, official).map { official }
    }

    suspend fun synchroniserMacroTurboAbonnes(userId: String): Result<Unit> {
        return upsertMacroRule(userId, MacroRepository.macroInstagramTurboRule())
    }

    suspend fun deleteMacroRule(userId: String, ruleId: String): Result<Unit> {
        val docId = sanitizeDocId(ruleId, "rule")
        var docPath = "f20Users/$userId/macroRules/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("f20Users").document(uid).collection("macroRules").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logValidatedTask(userId: String, record: ValidatedTaskRecord): Result<Unit> {
        val docId = sanitizeDocId(record.id, "task")
        var docPath = "f20Users/$userId/validatedTasks/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("f20Users").document(uid).collection("validatedTasks").document(docId)
            docPath = docRef.path
            docRef.set(CloudValidatedTask.toCreateMap(uid, record)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeLatestAppUpdate(): Flow<CloudAppUpdate?> = flow {
        val uid = requireUserId()
        val docRef = db.collection("appUpdates").document("latest")
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            CloudAppUpdate::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchLatestAppUpdate(): Result<CloudAppUpdate?> {
        val docRef = db.collection("appUpdates").document("latest")
        val path = docRef.path
        return try {
            requireUserId()
            val snapshot = getDocumentFresh(docRef)
            val parsed = if (snapshot.exists()) {
                snapshot.toObject(
                    CloudAppUpdate::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeUserAppRelease(userId: String): Flow<CloudUserAppRelease?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("f20Users").document(uid)
            .collection("appReleases").document("latest")
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            CloudUserAppRelease::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchUserAppReleaseFromServer(userId: String): Result<CloudUserAppRelease?> {
        var path = "f20Users/$userId/appReleases/latest"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("f20Users").document(uid)
                .collection("appReleases").document("latest")
            path = docRef.path
            val snapshot = getDocumentFresh(docRef)
            val parsed = if (snapshot.exists()) {
                snapshot.toObject(
                    CloudUserAppRelease::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun upsertUserAppRelease(
        userId: String,
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        releaseNotes: String
    ): Result<Unit> {
        var docPath = "f20Users/$userId/appReleases/latest"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val trimmedUrl = downloadUrl.trim()
            require(CloudUserAppRelease.isValidSafeUrl(trimmedUrl)) {
                "URL invalide : utilisez un lien https:// ou market://"
            }
            val docRef = db.collection("f20Users").document(uid)
                .collection("appReleases").document("latest")
            docPath = docRef.path
            val existing = getDocumentFresh(docRef)
            val canPartialUpdate = existing.exists() &&
                existing.getString("userId") == uid &&
                existing.get("createdAt") is Timestamp
            if (!canPartialUpdate) {
                docRef.set(
                    CloudUserAppRelease.toCreateMap(
                        userId = uid,
                        versionCode = versionCode,
                        versionName = versionName,
                        downloadUrl = trimmedUrl,
                        releaseNotes = releaseNotes
                    )
                ).await()
            } else {
                docRef.update(
                    CloudUserAppRelease.toUpdateMap(
                        versionCode = versionCode,
                        versionName = versionName,
                        downloadUrl = trimmedUrl,
                        releaseNotes = releaseNotes
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchMergedAppUpdate(userId: String): Result<Pair<CloudAppUpdate?, String>> {
        val globalRes = fetchLatestAppUpdate()
        val userRes = fetchUserAppReleaseFromServer(userId)
        val globalDoc = globalRes.getOrNull()
        val userDoc = userRes.getOrNull()
        if (globalRes.isFailure && userRes.isFailure) {
            return Result.failure(
                userRes.exceptionOrNull()
                    ?: globalRes.exceptionOrNull()
                    ?: Exception("Impossible de synchroniser les mises à jour")
            )
        }
        return Result.success(selectPreferredAppUpdate(globalDoc, userDoc))
    }
}
