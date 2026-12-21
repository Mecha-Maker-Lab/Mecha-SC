package com.mmlab.supercontroller.core.sync

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.Trigger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

private class FakeAutomations : AutomationRepository {
    val map = linkedMapOf<String, Automation>()
    override val automations = MutableStateFlow<List<Automation>>(emptyList())
    override suspend fun all() = map.values.toList()
    override suspend fun get(id: String) = map[id]
    override suspend fun save(automation: Automation) {
        map[automation.id] = automation
    }
    override suspend fun delete(id: String) {
        map.remove(id)
    }
    override suspend fun restore(id: String) = Unit
}

/** قسم الأتمتة: لا أسرار في المزامنة، والأسرار المحلية لا تضيع عند تطبيق نسخة متزامنة. */
class SectionsTest {
    private val repo = FakeAutomations()
    private val section = AutomationsSection(repo)
    private val hook = Action.Webhook(HttpMethod.POST, "https://example.com/hook", headers = mapOf("Authorization" to "Bearer local-only"))

    private fun automation(name: String) = Automation("a1", name, Trigger.Countdown(5), actions = listOf(ActionStep(hook)), createdAt = 1, updatedAt = 2)

    @Test fun readStripsSecretsAndLocalTimes() = runTest {
        repo.save(automation("Lights"))
        val obj = section.read().getValue("a1")
        assertThat(obj.toString()).doesNotContain("local-only")
        assertThat(obj.keys).containsNoneOf("id", "createdAt", "updatedAt")
    }

    @Test fun syncedEditKeepsLocalHeadersAndDeleteApplies() = runTest {
        repo.save(automation("Lights"))
        val before = section.read()
        val renamed = JsonObject(before.getValue("a1") + ("name" to JsonPrimitive("Porch")))
        section.write(before, mapOf("a1" to renamed))
        val saved = repo.get("a1")!!
        assertThat(saved.name).isEqualTo("Porch")
        assertThat((saved.actions.single().action as Action.Webhook).headers).containsEntry("Authorization", "Bearer local-only")
        section.write(section.read(), emptyMap())
        assertThat(repo.map).isEmpty()
    }

    @Test fun invalidIncomingRecordIsIgnored() = runTest {
        section.write(emptyMap(), mapOf("bad" to JsonObject(mapOf("name" to JsonPrimitive("x")))))
        assertThat(repo.map).isEmpty()
    }
}
