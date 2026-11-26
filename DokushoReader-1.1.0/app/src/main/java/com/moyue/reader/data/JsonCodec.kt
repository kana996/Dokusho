package com.moyue.reader.data

import org.json.JSONArray
import org.json.JSONObject

object JsonCodec {
    fun chaptersToJson(chapters: List<Chapter>): String {
        val array = JSONArray()
        chapters.forEach {
            array.put(JSONObject().put("title", it.title).put("path", it.path))
        }
        return array.toString()
    }

    fun chaptersFromJson(raw: String?): List<Chapter> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title", "第 ${i + 1} 章")
                    val path = item.optString("path", "")
                    if (path.isNotBlank()) add(Chapter(title, path))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun tocToJson(toc: List<TocItem>): String {
        val array = JSONArray()
        toc.forEach {
            array.put(JSONObject().put("title", it.title).put("chapter", it.chapterIndex))
        }
        return array.toString()
    }

    fun tocFromJson(raw: String?): List<TocItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title", "章节 ${i + 1}")
                    val chapter = item.optInt("chapter", -1)
                    if (chapter >= 0) add(TocItem(title, chapter))
                }
            }
        }.getOrDefault(emptyList())
    }
}
