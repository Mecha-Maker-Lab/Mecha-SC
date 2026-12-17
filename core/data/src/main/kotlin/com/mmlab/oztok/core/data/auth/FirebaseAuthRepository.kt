package com.mmlab.oztok.core.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.mmlab.oztok.core.data.CurrentActivity
import com.mmlab.oztok.core.data.FirebaseGate
import com.mmlab.oztok.core.domain.repo.AppResult
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.ErrorKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * الدخول بحساب Google: Credential Manager يعرض اختيار الحساب ويعيد رمز Google،
 * ثم Firebase Auth ينشئ الجلسة. معرّف العميل (Web client ID) يأتي من ملف google-services.json.
 */
@Singleton
class FirebaseAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gate: FirebaseGate,
    private val current: CurrentActivity,
) : AuthRepository {
    private val uid = MutableStateFlow<String?>(null)
    override val userId: StateFlow<String?> = uid

    init {
        if (gate.available) {
            val auth = FirebaseAuth.getInstance()
            uid.value = auth.currentUser?.uid
            auth.addAuthStateListener { uid.value = it.currentUser?.uid }
        }
    }

    override suspend fun signInWithGoogle(): AppResult<Unit> {
        // المورد يولّده إضافة google-services؛ غيابه يعني أن Firebase لم يُعدّ بعد
        @Suppress("DiscouragedApi")
        val clientIdRes = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (!gate.available || clientIdRes == 0) return AppResult.Failure(ErrorKind.NOT_CONFIGURED)
        val activity = current.activity ?: return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        return try {
            val option = GetSignInWithGoogleOption.Builder(context.getString(clientIdRes)).build()
            val response = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option)))
            val cred = response.credential
            if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return AppResult.Failure(ErrorKind.UNKNOWN)
            }
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            AppResult.Success(Unit)
        } catch (_: GetCredentialCancellationException) {
            AppResult.Failure(ErrorKind.CANCELLED)
        } catch (_: NoCredentialException) {
            AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        } catch (_: GetCredentialException) {
            AppResult.Failure(ErrorKind.UNKNOWN)
        } catch (_: FirebaseNetworkException) {
            AppResult.Failure(ErrorKind.NO_NETWORK)
        } catch (_: Exception) {
            AppResult.Failure(ErrorKind.SERVER)
        }
    }

    override suspend fun signOut() {
        if (gate.available) FirebaseAuth.getInstance().signOut()
    }
}
