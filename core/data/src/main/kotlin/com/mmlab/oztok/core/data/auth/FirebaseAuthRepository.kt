package com.mmlab.oztok.core.data.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.mmlab.oztok.core.data.FirebaseGate
import com.mmlab.oztok.core.domain.repo.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** الدخول بحساب Google عبر Firebase Auth. رمز Google يُجلب في الواجهة عبر Credential Manager. */
@Singleton
class FirebaseAuthRepository @Inject constructor(private val gate: FirebaseGate) : AuthRepository {
    private val uid = MutableStateFlow<String?>(null)
    override val userId: StateFlow<String?> = uid

    init {
        if (gate.available) {
            val auth = FirebaseAuth.getInstance()
            uid.value = auth.currentUser?.uid
            auth.addAuthStateListener { uid.value = it.currentUser?.uid }
        }
    }

    suspend fun signInWithGoogleIdToken(idToken: String): Result<Unit> = runCatching {
        check(gate.available) { "Firebase is not configured" }
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential).await()
        Unit
    }

    fun signOut() {
        if (gate.available) FirebaseAuth.getInstance().signOut()
    }
}
