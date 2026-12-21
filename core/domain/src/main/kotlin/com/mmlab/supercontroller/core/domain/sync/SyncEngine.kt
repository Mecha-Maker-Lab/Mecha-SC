package com.mmlab.supercontroller.core.domain.sync

/** نتيجة دورة مزامنة واحدة. */
sealed interface SyncOutcome {
    data class Done(val conflicts: Int) : SyncOutcome
    data class Failed(val error: SyncError) : SyncOutcome
}

/**
 * دورة المزامنة: يقرأ الهاتف، يتتبع التغييرات، يقرأ Drive، يدمج، يكتب Drive ذرّيًا، ثم يطبّق على الهاتف.
 * أي فشل قبل الكتابة البعيدة لا يغيّر شيئًا محليًا؛ وبعدها تُعاد الدورة بأمان (النتيجة نفسها).
 */
class SyncEngine(private val sections: Set<SyncSection>, private val remote: RemoteStore, private val state: SyncStateStore, private val clock: () -> Long) {
    suspend fun sync(): SyncOutcome {
        val now = clock()
        val current = sections.associate { it.name to it.read() }
        val shadow = state.shadow() ?: SyncDoc()
        val local = SyncMerge.track(current, shadow, now)
        val raw = when (val r = remote.read()) {
            is Remote.Fail -> return fail(now, r.error)
            is Remote.Ok -> r.value
        }
        // ملف تالف يُعامل كأنه غير موجود: النسخ الثلاث السابقة تبقى في Drive للاستعادة
        val remoteDoc = when (val d = raw?.let(SyncCodec::decode)) {
            null, SyncCodec.Decoded.Invalid -> null
            SyncCodec.Decoded.NeedsUpdate -> return fail(now, SyncError.NEEDS_UPDATE)
            is SyncCodec.Decoded.Ok -> d.doc
        }
        val merged = SyncMerge.merge(local, remoteDoc ?: SyncDoc(), shadow)
        val doc = SyncMerge.purge(merged.doc, now)
        if (doc != remoteDoc) {
            val w = remote.write(SyncCodec.encode(doc))
            if (w is Remote.Fail) return fail(now, w.error)
        }
        val live = SyncMerge.live(doc)
        sections.forEach { s ->
            val after = live[s.name].orEmpty()
            val before = current[s.name].orEmpty()
            if (after != before) s.write(before, after)
        }
        state.saveShadow(doc)
        if (merged.conflicts.isNotEmpty()) state.addConflicts(merged.conflicts)
        state.recordResult(now, null)
        return SyncOutcome.Done(merged.conflicts.size)
    }

    private suspend fun fail(now: Long, error: SyncError): SyncOutcome {
        state.recordResult(now, error)
        return SyncOutcome.Failed(error)
    }
}
