package com.mmlab.supercontroller.designsystem.format

import android.content.res.Resources

/** صيغة الجمع الصحيحة للعدد، مع أرقام لاتينية دائمًا (لا نمرر العدد إلى String.format المرتبط باللغة). */
fun Resources.latinQuantity(id: Int, count: Int): String = getQuantityString(id, count).replace("%d", count.toString())
