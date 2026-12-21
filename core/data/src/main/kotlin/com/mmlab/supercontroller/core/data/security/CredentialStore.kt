package com.mmlab.supercontroller.core.data.security

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.credentialStore by preferencesDataStore("credentials")

/**
 * بيانات اعتماد الأجهزة والمنصات (رموز، مفاتيح اقتران، كلمات مرور MQTT، ترويسات Webhook):
 * مشفّرة بـ Tink (AES-256-GCM) بمفتاح محمي في Android Keystore، ومستبعدة من النسخ الاحتياطي والمزامنة.
 * كل قيمة مربوطة بمفتاحها (associated data) فلا تُنقل قيمة مشفّرة إلى مفتاح آخر.
 */
@Singleton
class TinkCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : CredentialRepository {
    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(com.google.crypto.tink.KeyTemplate.createFrom(PredefinedAeadParameters.AES256_GCM))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    override suspend fun put(key: String, secret: String) = withContext(io) {
        val sealed = aead.encrypt(secret.toByteArray(), key.toByteArray())
        context.credentialStore.edit { it[stringPreferencesKey(key)] = Base64.encodeToString(sealed, Base64.NO_WRAP) }
        Unit
    }

    override suspend fun get(key: String): String? = withContext(io) {
        val raw = context.credentialStore.data.first()[stringPreferencesKey(key)] ?: return@withContext null
        // قيمة تالفة أو مفتاح Keystore ضاع (استعادة على هاتف جديد): نعيد null ونطلب الاقتران من جديد
        runCatching { String(aead.decrypt(Base64.decode(raw, Base64.NO_WRAP), key.toByteArray())) }.getOrNull()
    }

    override suspend fun remove(key: String) {
        context.credentialStore.edit { it.remove(stringPreferencesKey(key)) }
    }

    override suspend fun removePrefix(prefix: String) {
        context.credentialStore.edit { prefs -> prefs.asMap().keys.filter { it.name.startsWith(prefix) }.forEach { prefs.remove(it) } }
    }

    override suspend fun clear() {
        context.credentialStore.edit { it.clear() }
    }

    companion object {
        const val KEYSET_NAME = "sc_credentials_keyset"
        const val KEYSET_PREFS = "sc_credentials_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://sc_credentials_master"
    }
}
