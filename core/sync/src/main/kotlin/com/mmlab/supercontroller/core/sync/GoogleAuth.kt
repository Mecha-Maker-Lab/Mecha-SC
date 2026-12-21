package com.mmlab.supercontroller.core.sync

import android.accounts.Account
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.sync.AccountLinker
import com.mmlab.supercontroller.core.domain.sync.SyncConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** نتيجة ربط الحساب من الإعدادات. */
sealed interface ConnectResult {
    data class Connected(val account: String?, val linked: Boolean) : ConnectResult
    data object Cancelled : ConnectResult
    data object Failed : ConnectResult
}

/**
 * تسجيل Google الاختياري: Credential Manager لرمز الهوية (ربط Firebase)، وواجهة التفويض لنطاق
 * drive.appdata وحده. رموز الوصول لا تُحفظ عندنا (خدمات Google تديرها)، فلا شيء منها في النسخ الاحتياطي.
 */
@Singleton
class GoogleAuth @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SyncStore,
    private val config: SyncConfig,
    private val linker: AccountLinker,
    private val hint: RestoreHint,
    @IoDispatcher private val io: CoroutineDispatcher,
) : TokenSource {
    private fun request(account: String?): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_APPDATA)))
        .apply { if (account != null) setAccount(Account(account, GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE)) }
        .build()

    /** رمز دون أي واجهة (من العامل في الخلفية)؛ إن احتاج موافقة المستخدم ⇒ NeedsUser. */
    override suspend fun token(): TokenResult {
        val result = try {
            Identity.getAuthorizationClient(context).authorize(request(store.current().account)).await()
        } catch (e: ApiException) {
            return if (e.statusCode == CommonStatusCodes.NETWORK_ERROR) TokenResult.Offline else TokenResult.NeedsUser
        }
        val token = result.accessToken
        return if (result.hasResolution() || token == null) TokenResult.NeedsUser else TokenResult.Token(token)
    }

    override suspend fun invalidate(token: String) {
        withContext(io) { runCatching { GoogleAuthUtil.clearToken(context, token) } }
    }

    /** من الإعدادات: اختيار الحساب، ثم ربط Firebase إن توفر، ثم موافقة Drive. */
    suspend fun connect(activity: ComponentActivity): ConnectResult = try {
        val google = if (config.webClientId.isNotBlank()) signIn(activity) else null
        val linked = google != null && linker.available && runCatching { linker.link(google.idToken) }.getOrDefault(false)
        val result = authorize(activity, google?.id)
        val email = google?.id ?: result.toGoogleSignInAccount()?.email
        store.connect(email)
        hint.hadAccount = true
        ConnectResult.Connected(email, linked)
    } catch (stop: Stop) {
        stop.result
    }

    /**
     * بعد إعادة التثبيت: إن كان المستخدم مرتبطًا من قبل نسجّل دخوله بصمت بحسابه المعتمد سابقًا (بلا قائمة اختيار)،
     * فيعود رصيده وتعود بياناته من Drive. مرة واحدة لكل تثبيت، وأي حاجة لتدخل المستخدم توقف المحاولة بهدوء.
     */
    suspend fun restoreReturning(activity: ComponentActivity) {
        if (!hint.hadAccount || store.current().enabled || !hint.firstTime(RESTORE_KEY)) return
        val google = if (config.webClientId.isNotBlank()) silentSignIn(activity) else null
        if (google != null && linker.available) runCatching { linker.link(google.idToken) }
        val token = runCatching { Identity.getAuthorizationClient(activity).authorize(request(google?.id)).await() }.getOrNull()
        if (token?.accessToken == null || token.hasResolution()) return
        store.connect(google?.id ?: token.toGoogleSignInAccount()?.email)
    }

    // تسجيل صامت بالحساب الذي وافق عليه المستخدم سابقًا فقط، مع الاختيار التلقائي
    private suspend fun silentSignIn(activity: ComponentActivity): GoogleIdTokenCredential? {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(config.webClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()
        val cred = runCatching { CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option))).credential }.getOrNull()
        return (cred as? CustomCredential)?.takeIf { it.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL }
            ?.let { runCatching { GoogleIdTokenCredential.createFrom(it.data) }.getOrNull() }
    }

    /** إيقاف مبكر للربط بنتيجته (إلغاء أو فشل). */
    private class Stop(val result: ConnectResult) : Exception()

    // اختيار الحساب ورمز الهوية عبر Credential Manager
    private suspend fun signIn(activity: ComponentActivity): GoogleIdTokenCredential {
        val option = GetSignInWithGoogleOption.Builder(config.webClientId).build()
        val cred = try {
            CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option))).credential
        } catch (_: GetCredentialCancellationException) {
            throw Stop(ConnectResult.Cancelled)
        } catch (_: GetCredentialException) {
            throw Stop(ConnectResult.Failed)
        }
        val google = (cred as? CustomCredential)?.takeIf { it.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL }
            ?.let { runCatching { GoogleIdTokenCredential.createFrom(it.data) }.getOrNull() }
        return google ?: throw Stop(ConnectResult.Failed)
    }

    // موافقة نطاق drive.appdata (تظهر شاشة Google عند الحاجة فقط)
    private suspend fun authorize(activity: ComponentActivity, account: String?): AuthorizationResult {
        val client = Identity.getAuthorizationClient(activity)
        var result = try {
            client.authorize(request(account)).await()
        } catch (_: ApiException) {
            throw Stop(ConnectResult.Failed)
        }
        if (result.hasResolution()) {
            val data = launchForResult(activity, result) ?: throw Stop(ConnectResult.Cancelled)
            // نتيجة لا تُقرأ تبقى بلا رمز فتُعد فشلًا في السطر التالي
            result = runCatching { client.getAuthorizationResultFromIntent(data) }.getOrNull() ?: result
        }
        return result.takeIf { it.accessToken != null } ?: throw Stop(ConnectResult.Failed)
    }

    // يعرض شاشة موافقة Google ويعيد نتيجتها (null عند الإلغاء)
    private suspend fun launchForResult(activity: ComponentActivity, result: AuthorizationResult): Intent? {
        val pending = result.pendingIntent ?: return null
        return suspendCancellableCoroutine { cont ->
            val key = "drive-auth-${UUID.randomUUID()}"
            var launcher: androidx.activity.result.ActivityResultLauncher<IntentSenderRequest>? = null
            launcher = activity.activityResultRegistry.register(key, ActivityResultContracts.StartIntentSenderForResult()) { r: ActivityResult ->
                launcher?.unregister()
                if (cont.isActive) cont.resume(if (r.resultCode == android.app.Activity.RESULT_OK) r.data else null)
            }
            cont.invokeOnCancellation { launcher.unregister() }
            launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        }
    }

    private companion object {
        const val DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        const val RESTORE_KEY = "account"
    }
}
