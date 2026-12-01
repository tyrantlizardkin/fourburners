package app.fourburners.data

import java.io.File
import java.io.FileOutputStream

internal class AtomicJsonFile(private val file: File) {
    private val backup = File(file.path + ".bak")
    private val pending = File(file.path + ".new")
    @Synchronized fun read(): String? {
        if (backup.exists()) {
            file.delete()
            check(backup.renameTo(file)) { "Could not recover ${file.name}" }
        }
        pending.delete()
        return if (file.exists()) file.readText() else null
    }
    @Synchronized fun write(text: String) {
        file.parentFile?.mkdirs()
        if (backup.exists()) { file.delete(); check(backup.renameTo(file)) }
        if (file.exists()) check(file.renameTo(backup))
        try {
            FileOutputStream(pending).use { stream ->
                stream.write(text.toByteArray(Charsets.UTF_8))
                stream.fd.sync()
            }
            check(pending.renameTo(file))
            backup.delete()
        } catch (error: Exception) {
            pending.delete(); file.delete(); backup.renameTo(file)
            throw error
        }
    }
    @Synchronized fun delete() { file.delete(); backup.delete(); pending.delete() }
}
