package com.emad.handyandroid.engine

data class ModelInfo(
    val id: String,
    val fileName: String,
    val title: String,
    val approxMb: Int,
    val note: String
) {
    val url: String get() = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/$fileName"
}

/** نماذج Whisper متعددة اللغات (تدعم العربية والإنجليزية). الأحجام تقريبية. */
object ModelCatalog {
    val models = listOf(
        ModelInfo("tiny", "ggml-tiny-q5_1.bin", "Tiny", 31,
            "الأسرع والأخف. دقة العربية محدودة؛ مناسب للهواتف الضعيفة."),
        ModelInfo("base", "ggml-base-q5_1.bin", "Base", 57,
            "توازن جيد للإنجليزية، ومقبول للعربية الواضحة."),
        ModelInfo("small", "ggml-small-q5_1.bin", "Small (موصى به)", 181,
            "أفضل خيار عملي للعربية على الهاتف. يحتاج ~1 GB RAM."),
        ModelInfo("turbo", "ggml-large-v3-turbo-q5_0.bin", "Large-v3 Turbo", 547,
            "أعلى دقة، بطيء على الهاتف ويحتاج ~2 GB RAM. للهواتف القوية فقط.")
    )

    fun byFile(fileName: String): ModelInfo? = models.firstOrNull { it.fileName == fileName }
}
