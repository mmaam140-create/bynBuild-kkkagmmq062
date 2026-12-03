package com.smartagent.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.smartagent.app.model.ChatMessage
import com.smartagent.app.model.MessageRole

class ChatHistoryDb(context: Context) : SQLiteOpenHelper(context, "smartagent_history.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages (" +
                "id TEXT PRIMARY KEY, " +
                "role TEXT NOT NULL, " +
                "content TEXT NOT NULL, " +
                "thought TEXT NOT NULL DEFAULT '', " +
                "timestamp INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun insert(msg: ChatMessage) {
        val cv = ContentValues().apply {
            put("id", msg.id)
            put("role", msg.role.name)
            put("content", msg.content)
            put("thought", msg.thought)
            put("timestamp", msg.timestamp)
        }
        writableDatabase.insertWithOnConflict("messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadRecent(limit: Int = 100): MutableList<ChatMessage> {
        val result = mutableListOf<ChatMessage>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, role, content, thought, timestamp FROM messages ORDER BY timestamp ASC LIMIT ?",
            arrayOf(limit.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val role = runCatching { MessageRole.valueOf(c.getString(1)) }.getOrDefault(MessageRole.ASSISTANT)
                result.add(
                    ChatMessage(
                        id = c.getString(0),
                        role = role,
                        content = c.getString(2),
                        thought = c.getString(3),
                        timestamp = c.getLong(4)
                    )
                )
            }
        }
        return result
    }

    fun search(query: String): List<ChatMessage> {
        val like = "%${query.trim()}%"
        val result = mutableListOf<ChatMessage>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, role, content, thought, timestamp FROM messages WHERE content LIKE ? OR thought LIKE ? ORDER BY timestamp DESC LIMIT 30",
            arrayOf(like, like)
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val role = runCatching { MessageRole.valueOf(c.getString(1)) }.getOrDefault(MessageRole.ASSISTANT)
                result.add(
                    ChatMessage(
                        id = c.getString(0),
                        role = role,
                        content = c.getString(2),
                        thought = c.getString(3),
                        timestamp = c.getLong(4)
                    )
                )
            }
        }
        return result
    }

    fun clearAll() {
        writableDatabase.delete("messages", null, null)
    }
}
