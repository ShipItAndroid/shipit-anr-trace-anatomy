package dev.shipit.demo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Variant {
    const val LABEL = "fixed"
}

object SettingsLoader {

    // The lock wait moves to an IO thread, so main keeps drawing.
    suspend fun load(repository: SettingsRepository): String {
        return withContext(Dispatchers.IO) {
            repository.read()
        }
    }
}
