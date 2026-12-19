// CineVault modification: serialize native calls and reject invalid or released handles.
package com.k2fsa.sherpa.onnx

class OnlineStream(private var ptr: Long) {
    init { require(ptr != 0L) { "Failed to create OnlineStream" } }

    @Synchronized
    internal fun <T> withPointer(call: (Long) -> T): T = call(handle())

    @Synchronized
    fun acceptWaveform(samples: FloatArray, sampleRate: Int) =
        acceptWaveform(handle(), samples, sampleRate)

    @Synchronized
    fun inputFinished() = inputFinished(handle())

    @Synchronized
    fun setOption(key: String, value: String) = setOption(handle(), key, value)

    @Synchronized
    fun getOption(key: String): String = getOption(handle(), key)

    private fun handle(): Long {
        check(ptr != 0L) { "Native object already released" }
        return ptr
    }

    protected fun finalize() = release()

    @Synchronized
    fun release() {
        val owned = ptr
        ptr = 0L
        if (owned != 0L) delete(owned)
    }

    fun use(block: (OnlineStream) -> Unit) {
        try {
            block(this)
        } finally {
            release()
        }
    }

    private external fun acceptWaveform(ptr: Long, samples: FloatArray, sampleRate: Int)
    private external fun inputFinished(ptr: Long)
    private external fun setOption(ptr: Long, key: String, value: String)
    private external fun getOption(ptr: Long, key: String): String
    private external fun delete(ptr: Long)


    companion object {
        init {
            System.loadLibrary("sherpa-onnx-jni")
        }
    }
}
