package com.mmlab.supercontroller.core.automation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// يتحقق من ربط الويدجت بالأتمتة وحذف الربط عند إزالة الويدجت
@RunWith(RobolectricTestRunner::class)
class WidgetStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun putGetRemove() {
        assertThat(WidgetStore.get(context, 7)).isNull()
        WidgetStore.put(context, 7, "a1")
        WidgetStore.put(context, 8, "a2")
        assertThat(WidgetStore.get(context, 7)).isEqualTo("a1")
        WidgetStore.remove(context, 7)
        assertThat(WidgetStore.get(context, 7)).isNull()
        assertThat(WidgetStore.get(context, 8)).isEqualTo("a2")
    }
}
