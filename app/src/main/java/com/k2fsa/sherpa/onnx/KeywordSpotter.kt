// CineVault modification: serialize native calls and reject invalid or released handles.
// Copyright (c)  2024  Xiaomi Corporation
package com.k2fsa.sherpa.onnx

import android.content.res.AssetManager

data class KeywordSpotterConfig(
    var featConfig: FeatureConfig = FeatureConfig(),
    var modelConfig: OnlineModelConfig = OnlineModelConfig(),
    var maxActivePaths: Int = 4,
    var keywordsFile: String = "keywords.txt",
    var keywordsScore: Float = 1.5f,
    var keywordsThreshold: Float = 0.25f,
    var numTrailingBlanks: Int = 2,
)

data class KeywordSpotterResult(
    val keyword: String,
    val tokens: Array<String>,
    val timestamps: FloatArray,
    // TODO(fangjun): Add more fields
) {
    override fun toString(): String {
        val tokensStr = tokens.joinToString(", ")
        val timestampsStr = timestamps.joinToString(", ") { "%.2f".format(it) }
        return "Keyword: $keyword\nTokens: [$tokensStr]\nTimestamps: [$timestampsStr]"
    }
}

class KeywordSpotter(
    assetManager: AssetManager? = null,
    val config: KeywordSpotterConfig,
) {
    private var ptr: Long

    init {
        ptr = if (assetManager != null) {
            newFromAsset(assetManager, config)
        } else {
            newFromFile(config)
        }
        require(ptr != 0L) { "Failed to initialize KeywordSpotter" }
    }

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

    @Synchronized
    fun createStream(keywords: String = ""): OnlineStream {
        val p = createStream(handle(), keywords)
        return OnlineStream(p)
    }

    @Synchronized
    fun decode(stream: OnlineStream) = stream.withPointer { decode(handle(), it) }
    @Synchronized
    fun reset(stream: OnlineStream) = stream.withPointer { reset(handle(), it) }
    @Synchronized
    fun isReady(stream: OnlineStream) = stream.withPointer { isReady(handle(), it) }
    @Synchronized
    fun getResult(stream: OnlineStream): KeywordSpotterResult {
        return stream.withPointer { getResult(handle(), it) }
    }

    private external fun delete(ptr: Long)

    private external fun newFromAsset(
        assetManager: AssetManager,
        config: KeywordSpotterConfig,
    ): Long

    private external fun newFromFile(
        config: KeywordSpotterConfig,
    ): Long

    private external fun createStream(ptr: Long, keywords: String): Long
    private external fun isReady(ptr: Long, streamPtr: Long): Boolean
    private external fun decode(ptr: Long, streamPtr: Long)
    private external fun reset(ptr: Long, streamPtr: Long)
    private external fun getResult(ptr: Long, streamPtr: Long): KeywordSpotterResult

    companion object {
        init {
            System.loadLibrary("sherpa-onnx-jni")
        }
    }
}
