package dev.shipit.demo

object Variant {
    const val LABEL = "broken"
}

object SettingsLoader {

    // No dispatcher switch: this runs on the caller's thread.
    suspend fun load(repository: SettingsRepository): String {
        return repository.read()
    }
}
