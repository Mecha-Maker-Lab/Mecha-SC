package com.mmlab.supercontroller.core.domain.devices

/** جهاز كما تعرضه منصة سحابية عبر الخادم. [kind] اسم من [DeviceKind]. */
data class CloudDevice(val id: String, val name: String, val kind: String, val on: Boolean?)

/** نتيجة طلب سحابي: نجح، أو انتهى الربط ويلزم تسجيل دخول جديد، أو تعذّر الوصول. */
sealed interface CloudReply<out T> {
    data class Ok<T>(val value: T) : CloudReply<T>
    data object Relink : CloudReply<Nothing>
    data object Unreachable : CloudReply<Nothing>
}

/**
 * المنصات السحابية (SmartThings وTuya) عبر خادمنا: الخادم يبادل الرموز ويحفظها مشفّرة،
 * والتطبيق لا يرى أي رمز ولا سر منصة. [available] خطأ في نسخة بلا خادم.
 */
interface CloudApi {
    val available: Boolean

    /** المنصات المهيّأة على الخادم الآن. */
    suspend fun platforms(): Set<Platform>

    /** رابط صفحة تسجيل الدخول لدى المنصة، يُفتح في المتصفح. */
    suspend fun start(platform: Platform): String?

    suspend fun devices(platform: Platform): CloudReply<List<CloudDevice>>

    /** المشاهد: أزواج (المعرّف، الاسم). */
    suspend fun scenes(platform: Platform): CloudReply<List<Pair<String, String>>>

    suspend fun command(platform: Platform, deviceId: String, attribute: String, value: String): CloudReply<Unit>

    suspend fun runScene(platform: Platform, sceneId: String): CloudReply<Unit>

    suspend fun unlink(platform: Platform): Boolean
}

/** نسخة بلا خادم (المالك): لا منصات سحابية. */
object NoCloud : CloudApi {
    override val available = false
    override suspend fun platforms() = emptySet<Platform>()
    override suspend fun start(platform: Platform): String? = null
    override suspend fun devices(platform: Platform): CloudReply<List<CloudDevice>> = CloudReply.Unreachable
    override suspend fun scenes(platform: Platform): CloudReply<List<Pair<String, String>>> = CloudReply.Unreachable
    override suspend fun command(platform: Platform, deviceId: String, attribute: String, value: String): CloudReply<Unit> = CloudReply.Unreachable
    override suspend fun runScene(platform: Platform, sceneId: String): CloudReply<Unit> = CloudReply.Unreachable
    override suspend fun unlink(platform: Platform) = false
}
