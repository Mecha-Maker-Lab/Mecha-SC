package com.mmlab.mechasm.links

import android.content.Context
import android.content.Intent
import com.mmlab.mechasm.MainActivity
import com.mmlab.mechasm.core.control.AppLinks
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** نوايا فتح التطبيق من خدمة الجلسة: صريحة ومحصورة في نشاطنا. */
class AppLinksImpl @Inject constructor(@ApplicationContext private val context: Context) : AppLinks {
    override fun adBreakIntent(): Intent = base().putExtra(MainActivity.EXTRA_DESTINATION, MainActivity.DESTINATION_AD_BREAK)

    override fun homeIntent(): Intent = base()

    private fun base() = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
