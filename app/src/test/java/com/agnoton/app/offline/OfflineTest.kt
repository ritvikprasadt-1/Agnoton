package com.agnoton.app.offline

import com.agnoton.app.builder.newProject
import com.agnoton.app.builder.previewMarkup
import com.agnoton.app.builder.writeProjectZip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class OfflineTest {
    @Test
    fun offlineReminderHasABoundedDelay() {
        assertEquals(LocalReminder(5, "stretch"), localReminder("Remind me in 5 minutes to stretch"))
        assertNull(localReminder("remind me in 0 minutes to stretch"))
        assertNull(localReminder("remind me in 1441 minutes to stretch"))
    }

    @Test
    fun websitePreviewHasNoActiveFilesAndZipKeepsAllSource() {
        val project = newProject("<script>test</script>")
        val preview = previewMarkup(project.files)
        assertFalse(preview.contains("<script>"))
        assertTrue(preview.contains("default-src 'none'"))
        val output = ByteArrayOutputStream()
        writeProjectZip(project, output)
        val files =
            ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
                generateSequence { zip.nextEntry }.map { it.name }.toList()
            }
        assertEquals(project.files.keys, files.toSet())
    }
}
