package com.yemenai.assistant.data.ai

import com.yemenai.assistant.data.local.KnowledgeItemEntity
import com.yemenai.assistant.data.local.MemoryItemEntity

class LocalAiService {

    fun generateOfflineReply(
        prompt: String,
        memories: List<MemoryItemEntity>,
        knowledge: List<KnowledgeItemEntity>
    ): String {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return "اكتب سؤالك أو ملاحظتك وسأبحث لك في الذاكرة وقاعدة المعرفة المحلية."
        }

        val keywords = cleanPrompt
            .lowercase()
            .split(Regex("[\\s،.؟!:\\-_/()\\[\\]]+"))
            .filter { it.length >= 2 }
            .distinct()

        val matchedMemories = memories
            .map { item ->
                val hay = "${item.title} ${item.content}".lowercase()
                val score = keywords.count { kw -> hay.contains(kw) }
                item to score
            }
            .filter { (_, score) -> score > 0 }
            .sortedByDescending { (_, score) -> score }
            .take(3)
            .map { (item, _) -> item }

        val matchedKnowledge = knowledge
            .map { item ->
                val hay = "${item.title} ${item.content} ${item.source}".lowercase()
                val score = keywords.count { kw -> hay.contains(kw) }
                item to score
            }
            .filter { (_, score) -> score > 0 }
            .sortedByDescending { (_, score) -> score }
            .take(3)
            .map { (item, _) -> item }

        val sb = StringBuilder()
        sb.append("[الوضع المحلي - بدون إنترنت]\n")

        if (matchedMemories.isNotEmpty()) {
            sb.append("\nمن ذاكرتك المحفوظة:\n")
            matchedMemories.forEach { mem ->
                sb.append("• ${mem.title}: ${mem.content}\n")
            }
        }

        if (matchedKnowledge.isNotEmpty()) {
            sb.append("\nمن قاعدة المعرفة المحلية:\n")
            matchedKnowledge.forEach { kn ->
                val excerpt = kn.content.take(280).trim()
                sb.append("• ${kn.title} (${kn.source}): $excerpt\n")
            }
        }

        if (matchedMemories.isEmpty() && matchedKnowledge.isEmpty()) {
            sb.append("\nلم أجد تطابقاً مباشراً لكلمات \"$cleanPrompt\" في الذاكرة أو قاعدة المعرفة المحلية بعد.\n")
            sb.append("يمكنك إضافة معلومة في تبويب «الذاكرة» أو حفظ مادة نصية في تبويب «المعرفة» لاستخدامها لاحقاً بدون إنترنت، أو التبديل إلى الوضع «السحابي» إذا كان لديك اتصال بالإنترنت.")
        }

        return sb.toString().trim()
    }
}
