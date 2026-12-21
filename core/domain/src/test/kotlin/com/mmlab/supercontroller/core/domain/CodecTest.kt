package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationCodec
import com.mmlab.supercontroller.core.domain.automation.AutomationCodec.ImportResult
import com.mmlab.supercontroller.core.domain.automation.Condition
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.Templates
import com.mmlab.supercontroller.core.domain.automation.Trigger
import java.time.DayOfWeek
import org.junit.Test

class CodecTest {
    private val a = Automation(
        "id1",
        "Night",
        Trigger.TimeOfDay(22, 0, setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)),
        listOf(Condition.BatteryRange(10, 90), Condition.Weekdays(setOf(DayOfWeek.SUNDAY))),
        listOf(ActionStep(Action.Webhook(HttpMethod.POST, "https://example.com/h", mapOf("Authorization" to "Bearer secret"), "{}"), 5)),
        cooldownMinutes = 15,
        oncePerDay = true,
    )

    @Test fun roundTripEveryTemplateAndTrigger() {
        assertThat(AutomationCodec.decode(AutomationCodec.encode(a))).isEqualTo(a)
        Templates.all.forEach { t ->
            val x = t.build("i", "n")
            assertThat(AutomationCodec.decode(AutomationCodec.encode(x))).isEqualTo(x)
        }
        assertThat(AutomationCodec.decode("{broken")).isNull()
    }

    @Test fun exportNeverContainsCredentials() {
        val text = AutomationCodec.export(listOf(a))
        assertThat(text).doesNotContain("secret")
        assertThat(text).doesNotContain("Authorization")
        val r = AutomationCodec.import(text) as ImportResult.Ok
        assertThat((r.automations.single().actions.single().action as Action.Webhook).headers).isEmpty()
    }

    @Test fun newerFormatAsksForUpdateAndJunkIsRejected() {
        assertThat(AutomationCodec.import("""{"format":99,"automations":[]}""")).isEqualTo(ImportResult.NeedsUpdate)
        assertThat(AutomationCodec.import("not json")).isEqualTo(ImportResult.Invalid)
        assertThat(AutomationCodec.import("""{"automations":[]}""")).isEqualTo(ImportResult.Invalid)
        assertThat(AutomationCodec.import("x".repeat(AutomationCodec.MAX_IMPORT_BYTES + 1))).isEqualTo(ImportResult.Invalid)
        // أتمتة غير صالحة (عنوان HTTP عام) تُرفض
        val bad = AutomationCodec.export(listOf(a.copy(actions = listOf(ActionStep(Action.Webhook(HttpMethod.GET, "http://example.com"))))))
        assertThat(AutomationCodec.import(bad)).isEqualTo(ImportResult.Invalid)
        assertThat(AutomationCodec.import("""{"format":1,"automations":[]}""")).isEqualTo(ImportResult.Ok(emptyList()))
    }

    @Test fun unknownFieldsFromNewerAppAreIgnored() {
        val withExtra = AutomationCodec.encode(a).replaceFirst("{", """{"futureField":1,""")
        assertThat(AutomationCodec.decode(withExtra)).isEqualTo(a)
    }
}
