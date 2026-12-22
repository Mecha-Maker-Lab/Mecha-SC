package com.mmlab.mechasm.core.domain.ads

/** نتيجة أمر واحد: خُصم من الرصيد، أو الرصيد فارغ وحان وقت الإعلان. */
enum class SpendResult { OK, EMPTY }

/**
 * رصيد الأوامر (منطق خالص بلا Android): يبدأ بـ 25 أمرًا، وكل أمر يخصم واحدًا.
 * عند الصفر تفتح استراحة إعلانية تعيده إلى 25، ومن أراد أكثر يشاهد إعلانًا متى شاء فيُضاف له 50.
 */
object BalanceRules {
    /** ما تعيده الاستراحة الإعلانية، وهو الرصيد الأول أيضًا. */
    const val REFILL = 25

    /** ما يضيفه إعلان واحد يشاهده المستخدم باختياره. */
    const val REWARD = 50

    /** سقف يحمي من قيمة محفوظة تالفة؛ لا يصله الاستخدام العادي. */
    const val MAX = 100_000

    fun clean(balance: Int): Int = balance.coerceIn(0, MAX)

    fun spend(balance: Int): Pair<Int, SpendResult> = clean(balance).let { if (it == 0) 0 to SpendResult.EMPTY else it - 1 to SpendResult.OK }

    /** بعد الاستراحة. لا أثر لها إن بقي رصيد (شاشة فُتحت مرتين مثلًا). */
    fun refill(balance: Int): Int = clean(balance).let { if (it == 0) REFILL else it }

    fun reward(balance: Int): Int = clean(clean(balance) + REWARD)

    /** أمر خُصم ولم ينفَّذ: يعود. */
    fun refund(balance: Int): Int = clean(clean(balance) + 1)
}
