package com.raghu.croptriage.core.ml

import kotlinx.serialization.Serializable

/**
 * A downloadable on-device language model. Pinned by revision and SHA-256 so a changed upload can't
 * silently replace the model the app was tested with. The backend manifest can supply a newer one.
 */
@Serializable
data class SlmSpec(
    val name: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    /** Total phone RAM needed: the model takes about its file size, Android and the app need the rest. */
    val minRamBytes: Long,
) {
    companion object {
        /**
         * Qwen3 1.7B, 4-bit weights (Apache 2.0, not gated). Gemma 3 1B is smaller but gated behind a
         * licence click on Hugging Face, so an app can't download it for the user.
         */
        val DEFAULT = SlmSpec(
            name = "Qwen3 1.7B (4-bit)",
            url = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/c421cc3775575372ac2ca4aa1bebc97300ae36b6/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            fileName = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            sizeBytes = 977_184_032,
            sha256 = "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8",
            minRamBytes = 3_500_000_000,
        )
    }
}
