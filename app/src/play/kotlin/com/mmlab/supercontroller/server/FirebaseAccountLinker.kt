package com.mmlab.supercontroller.server

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import com.mmlab.supercontroller.core.domain.sync.AccountLinker
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

/**
 * يربط المستخدم المجهول بحساب Google. إن كان الحساب مرتبطًا من قبل (إعادة تثبيت أو هاتف جديد)
 * نسجّل الدخول به فيعود رصيده، ثم نحدّث الاستحقاق من الخادم.
 */
@Singleton
class FirebaseAccountLinker @Inject constructor(private val server: ServerApi, private val sync: EntitlementSync) : AccountLinker {
    override val available: Boolean get() = server.configured

    override suspend fun link(idToken: String): Boolean {
        val auth = FirebaseAuth.getInstance()
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val current = auth.currentUser
        try {
            if (current == null) auth.signInWithCredential(credential).await() else current.linkWithCredential(credential).await()
        } catch (_: FirebaseAuthUserCollisionException) {
            auth.signInWithCredential(credential).await()
        }
        sync.sync()
        return auth.currentUser?.providerData?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
    }
}
