package com.mmlab.mechasm.core.data.control

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.mechasm.core.data.AppScope
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.BindingRepository
import com.mmlab.mechasm.core.domain.control.Bindings
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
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
 * تعديلات الربط في DataStore، مع نسخة مدمجة في الذاكرة تُقرأ عند كل ضغطة دون انتظار القرص.
 * القيم التالفة تُتجاهل بدل أن تعطل التحكم.
 */
@Singleton
class DataStoreBindingRepository @Inject constructor(@ApplicationContext private val context: Context, @AppScope scope: CoroutineScope) : BindingRepository {
    override val overrides: Flow<Map<BindingKey, Command?>> = context.bindingStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (k, v) ->
            val key = Bindings.decodeKey(k.name) ?: return@mapNotNull null
            val (valid, a) = Bindings.decode(v as? String ?: return@mapNotNull null)
            if (valid) key to a else null
        }.toMap()
    }

    private val merged: StateFlow<Map<BindingKey, Command>> = overrides.map { Bindings.merge(DefaultBindings.all, it) }
        .stateIn(scope, SharingStarted.Eagerly, DefaultBindings.all)

    override suspend fun bindings(): Map<BindingKey, Command> = merged.value

    override suspend fun set(key: BindingKey, command: Command?) {
        context.bindingStore.edit { it[stringPreferencesKey(Bindings.encodeKey(key))] = Bindings.encode(command) }
    }

    override suspend fun reset(method: ControlMethod?) {
        context.bindingStore.edit { prefs ->
            prefs.asMap().keys.filter { method == null || Bindings.decodeKey(it.name)?.method == method }.forEach { prefs.remove(it) }
        }
    }
}
