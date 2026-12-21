package com.mmlab.supercontroller.core.data.control

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.BindingKey
import com.mmlab.supercontroller.core.domain.control.BindingRepository
import com.mmlab.supercontroller.core.domain.control.Bindings
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.bindingStore by preferencesDataStore("bindings")

/**
 * تعديلات الربط (وضع التعلّم والمحرر) في DataStore، مع نسخة مدمجة في الذاكرة تُقرأ عند كل ضغطة دون انتظار القرص.
 * القيم التالفة تُتجاهل بدل أن تعطل التحكم.
 */
@Singleton
class DataStoreBindingRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @AppScope scope: CoroutineScope,
) : BindingRepository {
    override val overrides: Flow<Map<BindingKey, Assignment?>> = context.bindingStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (k, v) ->
            val key = Bindings.decodeKey(k.name) ?: return@mapNotNull null
            val (valid, a) = Bindings.decode(v as? String ?: return@mapNotNull null)
            if (valid) key to a else null
        }.toMap()
    }

    private val merged: StateFlow<Map<BindingKey, Assignment>> = overrides.map { Bindings.merge(DefaultBindings.all, it) }
        .stateIn(scope, SharingStarted.Eagerly, DefaultBindings.all)

    override suspend fun bindings(): Map<BindingKey, Assignment> = merged.value

    override suspend fun set(key: BindingKey, assignment: Assignment?) {
        context.bindingStore.edit { it[stringPreferencesKey(Bindings.encodeKey(key))] = Bindings.encode(assignment) }
    }

    override suspend fun reset() {
        context.bindingStore.edit { it.clear() }
    }
}
