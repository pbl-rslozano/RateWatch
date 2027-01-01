package com.rslozano.ratewatch

import android.util.AtomicFile
import android.util.Log
import com.rslozano.ratewatch.core.AppState
import com.rslozano.ratewatch.core.StateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** Everything the app remembers, in one private JSON file that is replaced whole at each change. */
class FileStateStore(private val file: File) : StateStore {
    private val atomic = AtomicFile(file)
    private val current = MutableStateFlow(load())
    val state: StateFlow<AppState> = current.asStateFlow()

    override fun read() = current.value

    @Synchronized
    override fun update(change: (AppState) -> AppState): AppState {
        val next = change(current.value)
        val out = atomic.startWrite()
        try {
            out.write(JSON.encodeToString(AppState.serializer(), next).toByteArray())
            atomic.finishWrite(out)
        } catch (e: IOException) {
            atomic.failWrite(out)
            throw e
        }
        current.value = next
        return next
    }

    private fun load(): AppState {
        if (!file.exists()) return AppState()
        return try {
            JSON.decodeFromString(AppState.serializer(), atomic.readFully().decodeToString())
        } catch (e: Exception) {
            Log.e("RateWatch", "Saved data could not be read; keeping it aside and starting fresh", e)
            file.copyTo(File(file.path + ".unreadable"), overwrite = true)
            AppState()
        }
    }

    private companion object { val JSON = Json { ignoreUnknownKeys = true } }
}
