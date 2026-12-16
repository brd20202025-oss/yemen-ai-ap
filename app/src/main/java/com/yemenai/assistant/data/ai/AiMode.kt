package com.yemenai.assistant.data.ai

enum class AiMode(
    val code: String,
    val labelAr: String,
    val descriptionAr: String
) {
    OFFLINE(
        code = "offline",
        labelAr = "محلي",
        descriptionAr = "يعمل محلياً بدون إنترنت بالاعتماد على الذاكرة وقاعدة المعرفة المحفوظة على جهازك."
    ),
    CLOUD(
        code = "cloud",
        labelAr = "سحابي",
        descriptionAr = "يتصل بواجهة Gemini السحابية عبر الإنترنت باستخدام مفتاح API الخاص بك."
    );

    companion object {
        fun fromCode(code: String?): AiMode {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OFFLINE
        }
    }
}
