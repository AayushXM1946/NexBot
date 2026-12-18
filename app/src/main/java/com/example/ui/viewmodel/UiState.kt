package com.example.ui.viewmodel

import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun <T> Flow<T>.asFirestoreUiState(
    tag: String,
    operationType: OperationType,
    path: String,
    expectedUid: String
): Flow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) {
                throw error
            }
            val rootError = firestoreError ?: error
            if (FirebaseAuth.getInstance().currentUser?.uid == expectedUid) {
                handleFirestoreError(rootError, operationType, path)
                Log.w(tag, "Firestore stream error at $path", rootError)
            }
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load data"))
        }
