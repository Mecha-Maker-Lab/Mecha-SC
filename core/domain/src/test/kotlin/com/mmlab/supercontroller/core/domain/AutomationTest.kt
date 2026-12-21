package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionExecutor
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationLimits
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.AutomationRules
import com.mmlab.supercontroller.core.domain.automation.AutomationRunner
import com.mmlab.supercontroller.core.domain.automation.Condition
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.PauseState
import com.mmlab.supercontroller.core.domain.automation.PhoneContext
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.RunRecord
import com.mmlab.supercontroller.core.domain.automation.SunEventType
import com.mmlab.supercontroller.core.domain.automation.Templates
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.automation.TriggerMatcher
import com.mmlab.supercontroller.core.domain.automation.Verdict
import com.mmlab.supercontroller.core.domain.automation.VolumeStream
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.monetization.SpendResult
import com.mmlab.supercontroller.core.domain.monetization.TokenWallet
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AutomationTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, zone) // الأحد
    private val ctx = PhoneContext(now, batteryPercent = 50, connectedDevices = setOf("AA:BB"), currentModeId = "car")
    private val nowMs = now.toInstant().toEpochMilli()
    private fun auto(trigger: Trigger, vararg conditions: Condition, cooldown: Int = 0, once: Boolean = false, enabled: Boolean = true) =
        Automation("a1", "Test", trigger, conditions.toList(), listOf(ActionStep(Action.Vibrate(100))), enabled, cooldown, once)

    /** حدث مطابق لكل مُشغِّل: §3.20 «كل مُشغِّل له اختبار». */
    private val triggerCases: List<Pair<Trigger, TriggerEvent>> = listOf(
        Trigger.TimeOfDay(7, 0) to TriggerEvent.Alarm("a1"),
        Trigger.Sun(SunEventType.SUNSET, "riyadh") to TriggerEvent.Alarm("a1"),
        Trigger.Countdown(5) to TriggerEvent.Alarm("a1"),
        Trigger.BluetoothDevice("aa:bb", "Car", connected = true) to TriggerEvent.BluetoothChanged("AA:BB", true),
        Trigger.WifiNetwork("Home", joined = false) to TriggerEvent.WifiChanged("Home", false),
        Trigger.Charging(started = true) to TriggerEvent.ChargingChanged(true),
        Trigger.Battery(below = true, percent = 20) to TriggerEvent.BatteryChanged(20, 19),
        Trigger.Battery(below = false, percent = 80) to TriggerEvent.BatteryChanged(80, 81),
        Trigger.NfcTag("tag1") to TriggerEvent.NfcScanned("tag1"),
        Trigger.AppEvent("pkg", opened = true) to TriggerEvent.AppChanged("pkg", true),
        Trigger.NotificationFrom("pkg") to TriggerEvent.NotificationPosted("pkg"),
        Trigger.Screen(on = false) to TriggerEvent.ScreenChanged(false),
        Trigger.IncomingCall to TriggerEvent.CallRinging,
        Trigger.DeviceState("d1", "power", "on") to TriggerEvent.DeviceStateChanged("d1", "power", "ON"),
        Trigger.BleProximity("b1", near = true) to TriggerEvent.BeaconChanged("b1", true),
    )

    @Test fun everyTriggerMatchesItsEventOnly() {
        triggerCases.forEach { (t, e) ->
            assertWithMessage(t.toString()).that(TriggerMatcher.matches("a1", t, e)).isTrue()
            assertWithMessage("alarm mismatch $t").that(TriggerMatcher.matches("other", t, TriggerEvent.Alarm("other2"))).isFalse()
        }
        // كل حدث لا يطابق إلا مُشغِّله
        triggerCases.forEachIndexed { i, (t, _) ->
            triggerCases.forEachIndexed { j, (_, e) ->
                if (i != j && t::class != triggerCases[j].first::class &&
                    !(isAlarm(t) && isAlarm(triggerCases[j].first))
                ) {
                    assertWithMessage("$t vs $e").that(TriggerMatcher.matches("a1", t, e)).isFalse()
                }
            }
        }
    }

    private fun isAlarm(t: Trigger) = t is Trigger.TimeOfDay || t is Trigger.Sun || t is Trigger.Countdown

    @Test fun batteryFiresOnceOnCrossingOnly() {
        val t = Trigger.Battery(below = true, percent = 20)
        assertThat(TriggerMatcher.matches("a", t, TriggerEvent.BatteryChanged(19, 18))).isFalse()
        assertThat(TriggerMatcher.matches("a", t, TriggerEvent.BatteryChanged(25, 24))).isFalse()
        val up = Trigger.Battery(below = false, percent = 80)
        assertThat(TriggerMatcher.matches("a", up, TriggerEvent.BatteryChanged(81, 82))).isFalse()
    }

    @Test fun mismatchedValuesDoNotMatch() {
        assertThat(TriggerMatcher.matches("a", Trigger.BluetoothDevice("x", "", true), TriggerEvent.BluetoothChanged("x", false))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.WifiNetwork("A", true), TriggerEvent.WifiChanged("B", true))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.AppEvent("p", true), TriggerEvent.AppChanged("p", false))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.DeviceState("d", "power", "on"), TriggerEvent.DeviceStateChanged("d", "brightness", "on"))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.Charging(true), TriggerEvent.ChargingChanged(false))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.Screen(true), TriggerEvent.ScreenChanged(false))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.NfcTag("1"), TriggerEvent.NfcScanned("2"))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.BleProximity("b", true), TriggerEvent.BeaconChanged("b", false))).isFalse()
        assertThat(TriggerMatcher.matches("a", Trigger.NotificationFrom("p"), TriggerEvent.NotificationPosted("q"))).isFalse()
    }

    @Test fun verdictOrder() {
        val ev = TriggerEvent.ChargingChanged(true)
        val t = Trigger.Charging(true)
        assertThat(AutomationRules.evaluate(auto(t), TriggerEvent.ScreenChanged(true), ctx, PauseState.None, null)).isEqualTo(Verdict.NoMatch)
        assertThat(AutomationRules.evaluate(auto(t), ev, ctx, PauseState.None, null)).isEqualTo(Verdict.Run)
        assertThat(AutomationRules.evaluate(auto(t, enabled = false), ev, ctx, PauseState.None, null)).isEqualTo(Verdict.Skip(RunReason.DISABLED))
        assertThat(AutomationRules.evaluate(auto(t), ev, ctx, PauseState.Indefinite, null)).isEqualTo(Verdict.Skip(RunReason.PAUSED))
        assertThat(AutomationRules.evaluate(auto(t), ev, ctx, PauseState.forOneHour(nowMs - 30 * 60_000), null)).isEqualTo(Verdict.Skip(RunReason.PAUSED))
        assertThat(AutomationRules.evaluate(auto(t), ev, ctx, PauseState.forOneHour(nowMs - 61 * 60_000), null)).isEqualTo(Verdict.Run)
        assertThat(AutomationRules.evaluate(auto(t, cooldown = 10), ev, ctx, PauseState.None, nowMs - 5 * 60_000)).isEqualTo(Verdict.Skip(RunReason.COOLDOWN))
        assertThat(AutomationRules.evaluate(auto(t, cooldown = 10), ev, ctx, PauseState.None, nowMs - 11 * 60_000)).isEqualTo(Verdict.Run)
        assertThat(
            AutomationRules.evaluate(auto(t, once = true), ev, ctx, PauseState.None, nowMs - 2 * 3600_000),
        ).isEqualTo(Verdict.Skip(RunReason.ALREADY_RAN_TODAY))
        assertThat(AutomationRules.evaluate(auto(t, once = true), ev, ctx, PauseState.None, nowMs - 12 * 3600_000)).isEqualTo(Verdict.Run)
    }

    @Test fun everyConditionKind() {
        val c = { cond: Condition -> AutomationRules.conditionHolds(cond, ctx) }
        assertThat(c(Condition.TimeWindow(9 * 60, 11 * 60))).isTrue()
        assertThat(c(Condition.TimeWindow(11 * 60, 12 * 60))).isFalse()
        assertThat(c(Condition.TimeWindow(22 * 60, 11 * 60))).isTrue() // عبر منتصف الليل
        assertThat(c(Condition.TimeWindow(22 * 60, 6 * 60))).isFalse()
        assertThat(c(Condition.Weekdays(setOf(DayOfWeek.SUNDAY)))).isTrue()
        assertThat(c(Condition.Weekdays(setOf(DayOfWeek.MONDAY)))).isFalse()
        assertThat(c(Condition.BatteryRange(40, 60))).isTrue()
        assertThat(c(Condition.BatteryRange(60, 100))).isFalse()
        assertThat(c(Condition.ConnectedDevice("aa:bb"))).isTrue()
        assertThat(c(Condition.ConnectedDevice("cc"))).isFalse()
        assertThat(c(Condition.CurrentMode("car"))).isTrue()
        assertThat(c(Condition.CurrentMode("home"))).isFalse()
        val v = AutomationRules.evaluate(
            auto(Trigger.Charging(true), Condition.CurrentMode("home")),
            TriggerEvent.ChargingChanged(true),
            ctx,
            PauseState.None,
            null,
        )
        assertThat(v).isEqualTo(Verdict.Skip(RunReason.CONDITIONS_NOT_MET))
    }

    @Test fun validation() {
        val ok = auto(Trigger.TimeOfDay(7, 30))
        assertThat(AutomationLimits.validate(ok)).isEmpty()
        assertThat(AutomationLimits.validate(ok.copy(name = " "))).contains("name_blank")
        assertThat(AutomationLimits.validate(ok.copy(name = "x".repeat(41)))).contains("name_too_long")
        assertThat(AutomationLimits.validate(ok.copy(actions = emptyList()))).contains("no_actions")
        assertThat(AutomationLimits.validate(ok.copy(trigger = Trigger.TimeOfDay(24, 0)))).contains("bad_time")
        assertThat(AutomationLimits.validate(ok.copy(trigger = Trigger.TimeOfDay(7, 0, emptySet())))).contains("bad_time")
        assertThat(AutomationLimits.validate(ok.copy(trigger = Trigger.Battery(true, 0)))).contains("bad_battery")
        assertThat(AutomationLimits.validate(ok.copy(trigger = Trigger.Countdown(0)))).contains("bad_countdown")
        assertThat(AutomationLimits.validate(ok.copy(trigger = Trigger.Sun(SunEventType.SUNRISE, "riyadh", 500)))).contains("bad_offset")
        assertThat(AutomationLimits.validate(ok.copy(cooldownMinutes = -1))).contains("bad_cooldown")
        assertThat(AutomationLimits.validate(ok.copy(actions = List(21) { ActionStep(Action.Vibrate(1)) }))).contains("too_many_actions")
        assertThat(AutomationLimits.validate(ok.copy(actions = listOf(ActionStep(Action.Vibrate(1), delaySeconds = -1))))).contains("bad_delay")
        assertThat(AutomationLimits.validate(ok.copy(actions = listOf(ActionStep(Action.Webhook(HttpMethod.POST, "http://example.com")))))).contains("bad_url")
        assertThat(AutomationLimits.validate(ok.copy(actions = listOf(ActionStep(Action.Webhook(HttpMethod.POST, "http://192.168.1.5/x")))))).isEmpty()
        assertThat(AutomationLimits.validate(ok.copy(actions = listOf(ActionStep(Action.SetVolume(VolumeStream.MEDIA, 101)))))).contains("bad_volume")
        assertThat(AutomationLimits.validate(ok.copy(actions = listOf(ActionStep(Action.Vibrate(0)))))).contains("bad_vibrate")
        assertThat(AutomationLimits.validate(ok.copy(actions = listOf(ActionStep(Action.Speak("x".repeat(501))))))).contains("text_too_long")
        assertThat(AutomationLimits.validate(ok.copy(conditions = listOf(Condition.BatteryRange(80, 20))))).contains("bad_battery_range")
        assertThat(AutomationLimits.validate(ok.copy(conditions = listOf(Condition.TimeWindow(0, 1440))))).contains("bad_window")
        assertThat(AutomationLimits.validate(ok.copy(conditions = listOf(Condition.Weekdays(emptySet()))))).contains("bad_weekdays")
    }

    @Test fun historyCutoffIs30Days() {
        assertThat(nowMs - AutomationLimits.historyCutoff(nowMs)).isEqualTo(30L * 24 * 3600_000)
    }

    @Test fun templatesAreValidAfterFilling() {
        assertThat(Templates.all.size).isAtLeast(10)
        Templates.all.forEach { t ->
            val a = t.build("id", "Name")
            // القوالب التي تحتاج إكمالًا تُعلن ذلك؛ الباقي صالح كما هو
            if (t.needs.isEmpty()) assertWithMessage(t.key).that(AutomationLimits.validate(a)).isEmpty()
            assertWithMessage(t.key).that(a.actions).isNotEmpty()
        }
        assertThat(Templates.byKey("car_mode")).isNotNull()
        assertThat(Templates.byKey("nope")).isNull()
    }

    // ===== التشغيل =====

    private class Repo(list: List<Automation>) : AutomationRepository {
        val flow = MutableStateFlow(list)
        override val automations: Flow<List<Automation>> = flow
        override suspend fun all() = flow.value
        override suspend fun get(id: String) = flow.value.firstOrNull { it.id == id }
        override suspend fun save(automation: Automation) {
            flow.value = flow.value.filterNot { it.id == automation.id } + automation
        }
        override suspend fun delete(id: String) = Unit
        override suspend fun restore(id: String) = Unit
    }

    private class History : RunHistoryRepository {
        val records = MutableStateFlow<List<RunRecord>>(emptyList())
        var pauseState = PauseState.None
        override fun history(automationId: String?) = records.map { l -> l.filter { automationId == null || it.automationId == automationId } }
        override suspend fun record(record: RunRecord) {
            records.value += record
        }
        override suspend fun lastSuccessAt(automationId: String) =
            records.value.filter { it.automationId == automationId && it.outcome == RunOutcome.SUCCESS }.maxOfOrNull { it.at }
        override suspend fun purgeOlderThan(utcMs: Long) {
            records.value = records.value.filter { it.at >= utcMs }
        }
        override suspend fun pause() = pauseState
        override suspend fun setPause(state: PauseState) {
            pauseState = state
        }
    }

    private fun runner(
        repo: Repo,
        history: History,
        wallet: TokenWallet = TokenWallet {
            SpendResult.Spent
        },
        executor: ActionExecutor = ActionExecutor { ActionResult.Done },
        delays: MutableList<Int> = mutableListOf(),
    ): AutomationRunner {
        var id = 0
        return AutomationRunner(repo, history, wallet, executor, { delays += it }, { nowMs }, { "r${id++}" })
    }

    @Test fun runsActionsInOrderWithDelays() = runTest {
        val executed = mutableListOf<Action>()
        val delays = mutableListOf<Int>()
        val a = Automation(
            "a1",
            "A",
            Trigger.Charging(true),
            actions = listOf(
                ActionStep(Action.Vibrate(10)),
                ActionStep(Action.DoNotDisturb(true), delaySeconds = 5),
                ActionStep(Action.EnableMethod(ControlMethod.MOTION, true)),
            ),
        )
        val h = History()
        val r = runner(Repo(listOf(a)), h, executor = {
            executed += it
            ActionResult.Done
        }, delays = delays).onEvent(TriggerEvent.ChargingChanged(true), ctx)
        assertThat(r.single().record.outcome).isEqualTo(RunOutcome.SUCCESS)
        assertThat(executed).containsExactly(Action.Vibrate(10), Action.DoNotDisturb(true), Action.EnableMethod(ControlMethod.MOTION, true)).inOrder()
        assertThat(delays).containsExactly(5)
        assertThat(h.records.value).hasSize(1)
    }

    @Test fun failureStopsAndRecordsReason() = runTest {
        val executed = mutableListOf<Action>()
        val a = Automation("a1", "A", Trigger.Charging(true), actions = listOf(ActionStep(Action.ToggleWifi(true)), ActionStep(Action.Vibrate(10))))
        val r = runner(Repo(listOf(a)), History(), executor = {
            executed += it
            if (it is Action.ToggleWifi) ActionResult.Failed(RunReason.SHIZUKU_REQUIRED) else ActionResult.Done
        })
            .onEvent(TriggerEvent.ChargingChanged(true), ctx)
        assertThat(r.single().record.outcome).isEqualTo(RunOutcome.FAILED)
        assertThat(r.single().record.reason).isEqualTo(RunReason.SHIZUKU_REQUIRED)
        assertThat(executed).hasSize(1)
    }

    @Test fun noTokensPausesRun() = runTest {
        val a = Automation("a1", "A", Trigger.Charging(true), actions = listOf(ActionStep(Action.Vibrate(10))))
        val r = runner(Repo(listOf(a)), History(), wallet = { SpendResult.Empty }).onEvent(TriggerEvent.ChargingChanged(true), ctx)
        assertThat(r.single().tokensEmpty).isTrue()
        assertThat(r.single().record.reason).isEqualTo(RunReason.NO_TOKENS)
    }

    @Test fun skippedRunsAreRecordedAndNonMatchingIgnored() = runTest {
        val a = Automation("a1", "A", Trigger.Charging(true), actions = listOf(ActionStep(Action.Vibrate(10))), enabled = false)
        val b = Automation("b1", "B", Trigger.Screen(true), actions = listOf(ActionStep(Action.Vibrate(10))))
        val h = History()
        val r = runner(Repo(listOf(a, b)), h).onEvent(TriggerEvent.ChargingChanged(true), ctx)
        assertThat(r.single().record.reason).isEqualTo(RunReason.DISABLED)
        assertThat(h.records.value.single().automationId).isEqualTo("a1")
    }

    @Test fun runNowBypassesTriggerButNotWallet() = runTest {
        val a = Automation("a1", "A", Trigger.Screen(true), actions = listOf(ActionStep(Action.Vibrate(10))), enabled = false)
        val repo = Repo(listOf(a))
        assertThat(runner(repo, History()).runNow("a1")!!.record.outcome).isEqualTo(RunOutcome.SUCCESS)
        assertThat(runner(repo, History(), wallet = { SpendResult.Empty }).runNow("a1")!!.record.reason).isEqualTo(RunReason.NO_TOKENS)
        assertThat(runner(repo, History()).runNow("missing")).isNull()
    }

    @Test fun cooldownUsesLastSuccess() = runTest {
        val a = Automation("a1", "A", Trigger.Charging(true), actions = listOf(ActionStep(Action.Vibrate(10))), cooldownMinutes = 30)
        val h = History()
        val run = runner(Repo(listOf(a)), h)
        run.onEvent(TriggerEvent.ChargingChanged(true), ctx)
        val second = run.onEvent(TriggerEvent.ChargingChanged(true), ctx).single()
        assertThat(second.record.reason).isEqualTo(RunReason.COOLDOWN)
        h.purgeOlderThan(nowMs + 1)
        assertThat(h.records.value).isEmpty()
    }
}
