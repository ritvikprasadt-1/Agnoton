package com.agnoton.app.builder

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.datastore.dataStore
import com.agnoton.app.data.EncryptedData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jsoup.Jsoup
import org.jsoup.nodes.DataNode
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Serializable
internal data class BuilderProject(
    val id: String,
    val name: String,
    val files: Map<String, String>,
)

@Serializable
internal data class BuilderLibrary(
    val projects: List<BuilderProject> = emptyList(),
)

internal val Context.builderStore by dataStore(
    fileName = "builder.v1.enc",
    serializer = EncryptedData(BuilderLibrary(), BuilderLibrary.serializer(), "builder", LIBRARY_BYTES),
)

internal fun newProject(name: String): BuilderProject {
    val title = name.trim().take(NAME_LIMIT).ifBlank { "New site" }
    val htmlTitle =
        org.jsoup.nodes.Entities
            .escape(title)
    return BuilderProject(
        UUID.randomUUID().toString(),
        title,
        linkedMapOf(
            "index.html" to """<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$htmlTitle</title><link rel="stylesheet" href="styles.css"></head>
<body><main><h1>$htmlTitle</h1><p>Start with a short description of your project.</p></main>
<script src="app.js"></script></body></html>""",
            "styles.css" to
                """
:root { color-scheme: dark; font: 18px system-ui, sans-serif; color: #e4f4eb; background: #121714; }
main { max-width: 42rem; margin: 12vh auto; padding: 2rem; border-radius: 1.25rem; background: #23342a; }
h1 { color: #a7f2c9; font-size: clamp(2rem, 7vw, 4rem); margin: 0; }
p { line-height: 1.55; }
                """.trimIndent(),
            "app.js" to "// Add browser interactions here.\n",
            "main.py" to "def total(values):\n    return sum(values)\n\nprint(total([12, 18, 6]))\n",
        ),
    )
}

internal fun previewMarkup(files: Map<String, String>): String {
    val html = Jsoup.parse(files["index.html"].orEmpty())
    html.select("script, iframe, object, embed, base, link, meta[http-equiv]").remove()
    html
        .head()
        .prependElement("meta")
        .attr("http-equiv", "Content-Security-Policy")
        .attr("content", "default-src 'none'; style-src 'unsafe-inline'; img-src data:; form-action 'none'")
    val css = files["styles.css"].orEmpty().replace(Regex("</style", RegexOption.IGNORE_CASE), "")
    html.head().appendElement("style").appendChild(DataNode(css))
    return html.outerHtml()
}

internal fun writeProjectZip(
    project: BuilderProject,
    output: OutputStream,
) {
    ZipOutputStream(output).use { zip ->
        for ((name, text) in project.files) {
            require(name in PROJECT_FILES && text.length <= FILE_LIMIT)
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.encodeToByteArray())
            zip.closeEntry()
        }
    }
}

internal suspend fun exportProject(
    context: Context,
    project: BuilderProject,
): Intent =
    withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "builder-exports").apply { mkdirs() }
        val file = File.createTempFile("agnoton-project-", ".zip", folder)
        writeProjectZip(project, file.outputStream())
        val uri = FileProvider.getUriForFile(context, context.packageName + ".canvas", file)
        Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

internal val PROJECT_FILES = listOf("index.html", "styles.css", "app.js", "main.py")
internal const val FILE_LIMIT = 16_384
internal const val NAME_LIMIT = 64
internal const val PROJECT_LIMIT = 8
private const val LIBRARY_BYTES = 3_500_000
