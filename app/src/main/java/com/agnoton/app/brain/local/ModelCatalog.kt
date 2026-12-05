package com.agnoton.app.brain.local

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Serializable
internal enum class Runtime { LITERT_LM, LLAMA_CPP, TFLITE, ONNX }

@Serializable
internal data class ModelFile(
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

@Serializable
internal data class ModelManifest(
    val id: String,
    val family: String,
    val displayName: String,
    val params: String,
    val quant: String,
    val runtime: Runtime,
    val files: List<ModelFile>,
    val licenseSpdx: String,
    val commercialUseOk: Boolean,
    val modalities: Set<String>,
    val contextTokens: Int,
    val recommendedTier: String,
    val minRamGb: Int,
    val sourceRepo: String,
    val experimental: Boolean,
    val notes: String,
) {
    val supported: Boolean
        get() = !experimental && commercialUseOk && runtime == Runtime.LITERT_LM && files.size == 1
}

@Serializable
internal data class ModelCatalog(
    val schemaVersion: Int,
    val models: List<ModelManifest>,
) {
    fun validated(): ModelCatalog {
        require(schemaVersion == 1 && models.map { it.id }.distinct().size == models.size)
        models.forEach(::validateManifest)
        return this
    }

    companion object {
        fun read(context: Context): ModelCatalog =
            context.assets.open("models/resolved-catalog.json").bufferedReader().use {
                Json.decodeFromString<ModelCatalog>(it.readText()).validated()
            }
    }
}

@Suppress("MagicNumber")
internal fun validateManifest(model: ModelManifest) {
    require(model.id.matches(Regex("[a-z0-9][a-z0-9.-]{0,79}")))
    require(model.licenseSpdx.matches(Regex("(Apache-2\\.0|MIT|BSD-[23]-Clause|LicenseRef-Gemma)")))
    require(model.experimental || (model.commercialUseOk && !model.licenseSpdx.startsWith("LicenseRef-")))
    require(model.contextTokens in 128..131_072 && model.minRamGb in 1..64)
    require(
        model.files.isNotEmpty() &&
            model.files
                .map { it.name }
                .distinct()
                .size == model.files.size,
    )
    model.files.forEach { file ->
        require(file.name.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9_.-]{1,126}")))
        val placeholder = file.url == "RESOLVE_AT_BUILD" && file.sha256 == "RESOLVE_AT_BUILD" && file.sizeBytes == 0L
        require((model.experimental && placeholder) || resolved(file))
    }
}

@Suppress("MagicNumber")
private fun resolved(file: ModelFile): Boolean =
    file.url.toHttpUrlOrNull()?.isHttps == true &&
        file.sizeBytes in 1..64_000_000_000L &&
        file.sha256.matches(Regex("[a-f0-9]{64}"))
