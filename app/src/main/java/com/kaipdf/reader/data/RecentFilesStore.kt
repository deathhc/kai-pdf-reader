package com.kaipdf.reader.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class RecentFilesStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("kai_pdf_prefs", Context.MODE_PRIVATE)
    private val keyRecent = "recent_documents_v1"
    private val keySavedSignature = "saved_signature_png_b64"
    private val keyDarkTheme = "app_dark_theme"

    fun loadRecents(): List<RecentDocument> {
        val raw = prefs.getString(keyRecent, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val bmArr = obj.optJSONArray("bookmarks")
                    val bookmarks = buildList {
                        if (bmArr != null) {
                            for (j in 0 until bmArr.length()) {
                                add(bmArr.getInt(j))
                            }
                        }
                    }
                    val localPath = obj.optString("localPath", "").ifBlank { null }
                    add(
                        RecentDocument(
                            uriString = obj.getString("uriString"),
                            displayName = obj.getString("displayName"),
                            pageCount = obj.optInt("pageCount", 0),
                            lastPage = obj.optInt("lastPage", 0),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            lastOpenedMillis = obj.optLong("lastOpenedMillis", System.currentTimeMillis()),
                            bookmarks = bookmarks,
                            localPath = localPath
                        )
                    )
                }
            }.sortedByDescending { it.lastOpenedMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsertRecent(doc: RecentDocument) {
        val current = loadRecents().toMutableList()
        val existingIdx = current.indexOfFirst {
            it.uriString == doc.uriString || (doc.localPath != null && it.localPath == doc.localPath)
        }
        val merged = if (existingIdx >= 0) {
            val prev = current.removeAt(existingIdx)
            doc.copy(
                bookmarks = if (doc.bookmarks.isEmpty()) prev.bookmarks else doc.bookmarks
            )
        } else {
            doc
        }
        current.add(0, merged)
        saveRecents(current.take(25))
    }

    fun updateProgress(uriString: String, lastPage: Int, bookmarks: List<Int>, pageCount: Int) {
        val current = loadRecents().toMutableList()
        val idx = current.indexOfFirst { it.uriString == uriString }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                lastPage = lastPage,
                bookmarks = bookmarks,
                pageCount = if (pageCount > 0) pageCount else prev.pageCount,
                lastOpenedMillis = System.currentTimeMillis()
            )
            saveRecents(current)
        }
    }

    fun removeRecent(uriString: String) {
        val current = loadRecents().filterNot { it.uriString == uriString }
        saveRecents(current)
    }

    private fun saveRecents(list: List<RecentDocument>) {
        val arr = JSONArray()
        list.forEach { doc ->
            val obj = JSONObject().apply {
                put("uriString", doc.uriString)
                put("displayName", doc.displayName)
                put("pageCount", doc.pageCount)
                put("lastPage", doc.lastPage)
                put("fileSizeBytes", doc.fileSizeBytes)
                put("lastOpenedMillis", doc.lastOpenedMillis)
                put("localPath", doc.localPath ?: "")
                val bmArr = JSONArray()
                doc.bookmarks.distinct().sorted().forEach { bmArr.put(it) }
                put("bookmarks", bmArr)
            }
            arr.put(obj)
        }
        prefs.edit().putString(keyRecent, arr.toString()).apply()
    }

    fun saveSignature(pngBytes: ByteArray) {
        val encoded = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        prefs.edit().putString(keySavedSignature, encoded).apply()
    }

    fun loadSavedSignature(): ByteArray? {
        val encoded = prefs.getString(keySavedSignature, null) ?: return null
        return try {
            Base64.decode(encoded, Base64.DEFAULT)
        } catch (_: Exception) {
            null
        }
    }

    fun isDarkTheme(): Boolean? {
        return if (prefs.contains(keyDarkTheme)) prefs.getBoolean(keyDarkTheme, false) else null
    }

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(keyDarkTheme, enabled).apply()
    }

    fun getDocumentsDir(): File {
        return File(context.filesDir, "kai_docs").apply { mkdirs() }
    }

    fun getThumbnailsDir(): File {
        return File(context.cacheDir, "kai_thumbs").apply { mkdirs() }
    }
}
