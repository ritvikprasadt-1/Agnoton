package com.agnoton.app.extras

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class Passage(
    val label: String,
    val text: String,
)

internal data class SharedMaterial(
    val text: String = "",
    val pdf: Uri? = null,
)

internal fun evidenceFor(
    question: String,
    passages: List<Passage>,
): List<Passage> {
    val terms = recognize(question) - COMMON_WORDS
    if (terms.isEmpty()) return emptyList()
    return passages
        .asSequence()
        .flatMap { page ->
            page.text
                .split(SENTENCES)
                .asSequence()
                .map { Passage(page.label, it.trim().take(QUOTE_LIMIT)) }
        }.filter { it.text.isNotBlank() }
        .map { quote -> quote to recognize(quote.text).intersect(terms).size }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .distinctBy { it.first.text }
        .take(RESULT_LIMIT)
        .map { it.first }
        .toList()
}

private fun recognize(text: String): Set<String> =
    WORD
        .findAll(text.lowercase(Locale.ROOT))
        .map { it.value }
        .filter { it.length >= MIN_WORD }
        .toSet()

internal suspend fun readLocalPdf(
    context: Context,
    uri: Uri,
): List<Passage> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        throw IllegalArgumentException("PDF text extraction requires Android 15 or newer. You can share selected text.")
    }
    require(uri.scheme == "content") { "Choose a PDF from Android’s file picker." }
    return extractPages(context, uri)
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
@Suppress("TooGenericExceptionCaught")
private suspend fun extractPages(
    context: Context,
    uri: Uri,
): List<Passage> =
    withContext(Dispatchers.IO) {
        val file = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Could not open that PDF.")
        val renderer =
            try {
                require(file.statSize in 1..PDF_BYTES) { "Choose a local PDF up to 24 MiB." }
                PdfRenderer(file)
            } catch (error: Exception) {
                file.close()
                throw error
            }
        renderer.use { pdf ->
            (0 until pdf.pageCount.coerceAtMost(PAGE_LIMIT)).mapNotNull { index ->
                ensureActive()
                pdf.openPage(index).use { page ->
                    val text = page.textContents.take(PAGE_BLOCKS).joinToString(" ") { it.text.take(QUOTE_LIMIT) }
                    text.takeIf(String::isNotBlank)?.take(PAGE_CHARS)?.let { Passage("Page ${index + 1}", it) }
                }
            }
        }
    }

internal const val SHARED_TEXT_LIMIT = 24_000
private const val PDF_BYTES = 24L * 1024 * 1024
private const val PAGE_LIMIT = 30
private const val PAGE_BLOCKS = 120
private const val PAGE_CHARS = 6_000
private const val QUOTE_LIMIT = 400
private const val RESULT_LIMIT = 3
private const val MIN_WORD = 3
private val WORD = Regex("""[\p{L}\p{N}][\p{L}\p{N}\p{M}]*""")
private val SENTENCES = Regex("""(?<=[.!?।])\s+|\n+""")
private val COMMON_WORDS =
    setOf("what", "where", "when", "does", "this", "with", "from", "the", "why", "how", "who", "and")
