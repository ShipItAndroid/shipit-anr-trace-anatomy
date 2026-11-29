package dev.shipit.demo

import java.io.File

class SettingsRepository(private val file: File) {

    private val lock = Any()

    fun startSync() {
        val worker = Thread(::sync, "settings-sync")
        worker.start()
    }

    private fun sync() {
        synchronized(lock) {
            file.writeText("theme=dark\n")
            repeat(SYNC_STEPS) { step ->
                file.appendText("synced=$step\n")
                // Stand-in for a slow disk or network flush.
                Thread.sleep(STEP_MS)
            }
        }
    }

    fun read(): String {
        synchronized(lock) {
            if (!file.exists()) {
                return ""
            }
            return file.readText()
        }
    }

    private companion object {
        const val SYNC_STEPS = 15
        const val STEP_MS = 1_000L
    }
}
