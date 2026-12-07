package com.example.data

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

internal enum class ConnectedAccess { CHECKING, APPROVED, NEEDS_APPROVAL, UNAVAILABLE }

internal fun NurseFlowRepository.observeConnectedAccess(user: FirebaseUser): Flow<ConnectedAccess> = flow {
    if (isBootstrappedAdminUser(user) || db.collection("admins").document(user.uid).get(Source.SERVER).await().exists()) {
        emit(ConnectedAccess.APPROVED)
        return@flow
    }
    // The source document must be provisioned by an authorized backend operator.
    // Personal profiles and self-created staff directory entries never grant entry.
    val gate = db.collection("workspace_access").document(user.uid)
    emitAll(gate.snapshots(MetadataChanges.INCLUDE).map { snapshot ->
        when {
            snapshot.metadata.isFromCache -> ConnectedAccess.UNAVAILABLE
            snapshot.getBoolean("active") == true && !snapshot.getString("teamId").isNullOrBlank() ->
                ConnectedAccess.APPROVED
            else -> ConnectedAccess.NEEDS_APPROVAL
        }
    })
}.catch { error ->
    if (error is CancellationException) throw error
    emit(ConnectedAccess.UNAVAILABLE)
}
