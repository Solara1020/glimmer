package app.glimmer.downloader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** 下载历史（文件库）一条记录（MIT 自写） */
data class HistoryItem(
    val id: Long,
    val title: String,
    val platform: String,
    val quality: String,
    val uri: String,
    val size: Long,
    val ts: Long,
    val fav: Boolean,
)

/** 本地 SQLite：只存下载好的文件记录（标题/平台/清晰度/MediaStore URI/大小/时间/收藏）。 */
class LibraryDb(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "glimmer.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, platform TEXT, quality TEXT, " +
                "uri TEXT NOT NULL, size INTEGER DEFAULT 0, ts INTEGER NOT NULL, fav INTEGER DEFAULT 0)",
        )
        db.execSQL("CREATE INDEX idx_history_ts ON history(ts DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun add(title: String, platform: String, quality: String, uri: String, size: Long): HistoryItem {
        val ts = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("title", title)
            put("platform", platform)
            put("quality", quality)
            put("uri", uri)
            put("size", size)
            put("ts", ts)
            put("fav", 0)
        }
        val id = writableDatabase.insert("history", null, cv)
        return HistoryItem(id, title, platform, quality, uri, size, ts, false)
    }

    fun all(): List<HistoryItem> {
        val out = ArrayList<HistoryItem>()
        readableDatabase.rawQuery(
            "SELECT id,title,platform,quality,uri,size,ts,fav FROM history ORDER BY ts DESC, id DESC", null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    HistoryItem(
                        c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "",
                        c.getString(4) ?: "", c.getLong(5), c.getLong(6), c.getInt(7) != 0,
                    ),
                )
            }
        }
        return out
    }

    fun delete(id: Long) {
        writableDatabase.delete("history", "id=?", arrayOf(id.toString()))
    }

    fun setFav(id: Long, fav: Boolean) {
        writableDatabase.execSQL("UPDATE history SET fav=? WHERE id=?", arrayOf(if (fav) 1 else 0, id))
    }
}
