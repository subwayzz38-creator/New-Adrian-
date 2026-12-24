package com.adrian.assistant

import android.net.Uri
import java.util.Locale

data class AdrianDocument(val name: String, val uri: Uri, val mimeType: String)

/** Forgiving file-name search: "go safari" matches "GoSafari_report.pdf". */
object FileSearch {
    private fun norm(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    fun search(docs: List<AdrianDocument>, query: String): List<AdrianDocument> {
        val tokens = query.lowercase(Locale.ROOT).split(Regex("\\s+")).map { norm(it) }.filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        return docs.filter { d -> val n = norm(d.name); tokens.all { n.contains(it) } }
            .sortedWith(compareBy<AdrianDocument>({ !norm(it.name).startsWith(tokens.first()) }, { it.name.length }))
    }
}
