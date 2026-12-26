package app.glimmer.downloader

import android.content.Context
import java.util.Calendar

enum class DaySlot { MORNING, AFTERNOON, EVENING, NIGHT }

/**
 * 首页的暖心问候（MIT 自写）：
 *  - 按时段分早上(5–11) / 下午(12–17) / 傍晚(18–22) / 深夜(23–4)，各有自己的问候；
 *  - 暖心短句 = 时段专属句 + 随时可用的通用句（每时段 14 句，三语），用「洗牌袋」抽取：
 *    一轮里每句出现一次才重新洗牌，重新洗牌时也避开上一句 —— 每次进首页/点泡泡都换，绝不连着重复；
 *  - 「小贴士」一行也从 8 条里用同样的洗牌袋抽（帮小白顺手发现功能）。
 */
object Greetings {
    private var lastLine = ""
    private var lastTip = ""
    private var lineBag = mutableListOf<String>()
    private var lineBagKey = ""
    private var tipBag = mutableListOf<String>()
    private var tipBagKey = ""

    fun slot(nowMs: Long = System.currentTimeMillis()): DaySlot {
        val h = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        return when (h) {
            in 5..11 -> DaySlot.MORNING
            in 12..17 -> DaySlot.AFTERNOON
            in 18..22 -> DaySlot.EVENING
            else -> DaySlot.NIGHT
        }
    }

    fun helloRes(slot: DaySlot): Int = when (slot) {
        DaySlot.MORNING -> R.string.greeting_morning
        DaySlot.AFTERNOON -> R.string.greeting_afternoon
        DaySlot.EVENING -> R.string.greeting_evening
        DaySlot.NIGHT -> R.string.greeting_night
    }

    fun helloNamedRes(slot: DaySlot): Int = when (slot) {
        DaySlot.MORNING -> R.string.greeting_morning_named
        DaySlot.AFTERNOON -> R.string.greeting_afternoon_named
        DaySlot.EVENING -> R.string.greeting_evening_named
        DaySlot.NIGHT -> R.string.greeting_night_named
    }

    private fun linesRes(slot: DaySlot): Int = when (slot) {
        DaySlot.MORNING -> R.array.greeting_lines_morning
        DaySlot.AFTERNOON -> R.array.greeting_lines_afternoon
        DaySlot.EVENING -> R.array.greeting_lines_evening
        DaySlot.NIGHT -> R.array.greeting_lines_night
    }

    private fun pool(ctx: Context, slot: DaySlot): List<String> {
        val a = runCatching { ctx.resources.getStringArray(linesRes(slot)) }.getOrDefault(emptyArray())
        val b = runCatching { ctx.resources.getStringArray(R.array.greeting_lines_any) }.getOrDefault(emptyArray())
        return (a.toList() + b.toList()).filter { it.isNotBlank() }
    }

    /**
     * 洗牌袋抽取（纯逻辑，便于单测）：bag 为空时把 pool 洗牌装袋，然后逐个弹出；
     * 重新洗牌时把「即将第一个被弹出的那句」与别的句子交换，避免和上一次(last)相同。
     * 只要 pool ≥ 2，连续两次抽取一定不同。
     */
    internal fun drawFromBag(pool: List<String>, bag: MutableList<String>, last: String): String {
        if (pool.isEmpty()) return ""
        if (bag.isEmpty()) {
            val shuffled = pool.shuffled().toMutableList()
            if (shuffled.size > 1 && shuffled.last() == last) {
                val tmp = shuffled[0]
                shuffled[0] = shuffled[shuffled.size - 1]
                shuffled[shuffled.size - 1] = tmp
            }
            bag.addAll(shuffled)
        }
        return bag.removeAt(bag.size - 1)
    }

    /** 随机抽一句（洗牌袋，一轮不重复、跨轮不连重） */
    fun nextLine(ctx: Context, slot: DaySlot): String {
        val all = pool(ctx, slot)
        if (all.isEmpty()) return ""
        val key = slot.name + "\u0001" + all.joinToString("\u0002")
        if (key != lineBagKey) {
            lineBagKey = key
            lineBag.clear()
        }
        val s = drawFromBag(all, lineBag, lastLine)
        lastLine = s
        return s
    }

    /** 随机抽一条小贴士（洗牌袋，一轮不重复、跨轮不连重） */
    fun nextTip(ctx: Context): String {
        val arr = runCatching { ctx.resources.getStringArray(R.array.tip_lines) }.getOrDefault(emptyArray()).filter { it.isNotBlank() }
        if (arr.isEmpty()) return ""
        val key = arr.joinToString("\u0002")
        if (key != tipBagKey) {
            tipBagKey = key
            tipBag.clear()
        }
        val s = drawFromBag(arr, tipBag, lastTip)
        lastTip = s
        return s
    }
}
