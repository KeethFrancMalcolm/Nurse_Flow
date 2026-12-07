package com.example.data

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

internal enum class ConnectedAccess { CHECKING, APPROVED, NEEDS_APPROVAL, UNAVAILABLE }

internal fun NurseFlowRepository.observeConnectedAccess(user: FirebaseUser): Flow<ConnectedAccess> {
    if (isBootstrappedAdminUser(user)) return flowOf(ConnectedAccess.APPROVED)
    val administrator = db.collection("admins").document(user.uid).observeAccess { it.exists() }
    val member = db.collection("workspace_access").document(user.uid).observeAccess {
        it.getBoolean("active") == true && !it.getString("teamId").isNullOrBlank()
    }
    return combine(administrator, member, ::combineConnectedAccess)
}

internal fun combineConnectedAccess(admin: ConnectedAccess, member: ConnectedAccess): ConnectedAccess = when {
    admin == ConnectedAccess.APPROVED || member == ConnectedAccess.APPROVED -> ConnectedAccess.APPROVED
    admin == ConnectedAccess.CHECKING || member == ConnectedAccess.CHECKING -> ConnectedAccess.CHECKING
    admin == ConnectedAccess.NEEDS_APPROVAL && member == ConnectedAccess.NEEDS_APPROVAL -> ConnectedAccess.NEEDS_APPROVAL
    else -> ConnectedAccess.UNAVAILABLE
}

private fun DocumentReference.observeAccess(approved: (DocumentSnapshot) -> Boolean): Flow<ConnectedAccess> =
    snapshots(MetadataChanges.INCLUDE).map { snapshot ->
        when {
            snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites() -> ConnectedAccess.UNAVAILABLE
            approved(snapshot) -> ConnectedAccess.APPROVED
            else -> ConnectedAccess.NEEDS_APPROVAL
        }
    }.onStart { emit(ConnectedAccess.CHECKING) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(ConnectedAccess.UNAVAILABLE)
        }
