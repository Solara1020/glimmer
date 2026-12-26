package app.glimmer.downloader

import android.content.Context
import java.util.Calendar

enum class DaySlot { MORNING, AFTERNOON, EVENING, NIGHT }

/**
 * 首页的暖心问候（MIT 自写）：
 *  - 按时段分 早上(5–11) / 下午(12–17) / 傍晚(18–22) / 深夜(23–4)，各有自己的问候和一组暖心短句；
 *  - 同一天同一时段固定一句（不乱跳），点一下泡泡或换时段会换一句；
 *  - 所有文案放在 strings.xml（简中 / 繁體 / English），跟着系统语言走。
 */
object Greetings {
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

    fun linesRes(slot: DaySlot): Int = when (slot) {
        DaySlot.MORNING -> R.array.greeting_lines_morning
        DaySlot.AFTERNOON -> R.array.greeting_lines_afternoon
        DaySlot.EVENING -> R.array.greeting_lines_evening
        DaySlot.NIGHT -> R.array.greeting_lines_night
    }

    fun pick(ctx: Context, slot: DaySlot, salt: Int = 0): String {
        val arr = runCatching { ctx.resources.getStringArray(linesRes(slot)) }.getOrDefault(emptyArray())
        if (arr.isEmpty()) return ""
        val c = Calendar.getInstance()
        val day = c.get(Calendar.YEAR) * 400 + c.get(Calendar.DAY_OF_YEAR)
        val idx = Math.floorMod(day * 31 + slot.ordinal * 7 + salt, arr.size)
        return arr[idx]
    }
}
