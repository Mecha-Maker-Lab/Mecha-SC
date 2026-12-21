package com.mmlab.supercontroller.core.automation

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import androidx.core.content.IntentCompat
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * نشاط شفاف يستقبل بطاقة NFC (رابط supercontroller://nfc) ويحوّل معرّفها إلى حدث ثم يُغلق فورًا.
 * نقرأ معرّف البطاقة فقط.
 */
class NfcTagActivity : Activity() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun hub(): AutomationHub

        @DefaultDispatcher fun dispatcher(): CoroutineDispatcher
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tag = IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)
        val id = tag?.id?.joinToString("") { "%02X".format(it) }
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val hub = deps.hub()
        if (id != null) {
            // نطاق مستقل عن النشاط لأنه يُغلق فورًا
            CoroutineScope(SupervisorJob() + deps.dispatcher()).launch { hub.dispatch(TriggerEvent.NfcScanned(id)) }
        }
        finish()
    }
}
