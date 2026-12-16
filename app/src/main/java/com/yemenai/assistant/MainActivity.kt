package com.yemenai.assistant

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yemenai.assistant.data.ai.AiMode
import com.yemenai.assistant.data.ai.CloudAiService
import com.yemenai.assistant.data.ai.KnowledgeImporter
import com.yemenai.assistant.data.ai.LocalAiService
import com.yemenai.assistant.data.local.AppDatabase
import com.yemenai.assistant.data.local.ConversationEntity
import com.yemenai.assistant.data.local.KnowledgeItemEntity
import com.yemenai.assistant.data.local.MemoryItemEntity
import com.yemenai.assistant.data.local.MessageEntity
import kotlinx.coroutines.launch

private const val PREFS_NAME = "yemen_ai_prefs"
private const val KEY_AI_MODE = "ai_mode"
private const val KEY_API_KEY = "gemini_api_key"
private const val KEY_MODEL_NAME = "gemini_model_name"

private enum class AppTab(val titleAr: String) {
    CHAT("المحادثة"),
    MEMORY("الذاكرة"),
    KNOWLEDGE("المعرفة"),
    SETTINGS("الإعدادات")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        YemenAiApp()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YemenAiApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val db = remember { AppDatabase.getInstance(context) }
    val dao = remember { db.appDao() }

    val localAi = remember { LocalAiService() }
    val cloudAi = remember { CloudAiService() }
    val importer = remember { KnowledgeImporter() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(AppTab.CHAT) }
    var aiMode by remember {
        mutableStateOf(AiMode.fromCode(prefs.getString(KEY_AI_MODE, AiMode.OFFLINE.code)))
    }
    var apiKey by remember { mutableStateOf(prefs.getString(KEY_API_KEY, "").orEmpty()) }
    var modelName by remember {
        mutableStateOf(prefs.getString(KEY_MODEL_NAME, "gemini-2.5-flash").orEmpty())
    }

    val conversations by dao.observeConversations().collectAsState(initial = emptyList())
    val memories by dao.observeMemories().collectAsState(initial = emptyList())
    val knowledge by dao.observeKnowledge().collectAsState(initial = emptyList())

    var activeConversationId by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(conversations) {
        if (conversations.isEmpty()) {
            val newId = dao.insertConversation(
                ConversationEntity(
                    title = "جلسة جديدة",
                    mode = aiMode.code
                )
            )
            activeConversationId = newId
        } else if (activeConversationId <= 0L || conversations.none { it.id == activeConversationId }) {
            activeConversationId = conversations.first().id
        }
    }

    val messages by if (activeConversationId > 0L) {
        dao.observeMessages(activeConversationId).collectAsState(initial = emptyList())
    } else {
        remember { mutableStateOf(emptyList<MessageEntity>()) }
    }

    fun updateMode(newMode: AiMode) {
        aiMode = newMode
        prefs.edit().putString(KEY_AI_MODE, newMode.code).apply()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "يمن AI.",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "برمجة وتطوير: عبد الحق الغولي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.CHAT -> Icons.Default.Chat
                        AppTab.MEMORY -> Icons.Default.Memory
                        AppTab.KNOWLEDGE -> Icons.Default.Book
                        AppTab.SETTINGS -> Icons.Default.Settings
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(imageVector = icon, contentDescription = tab.titleAr) },
                        label = { Text(tab.titleAr, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            AppTab.CHAT -> ChatScreen(
                modifier = Modifier.padding(innerPadding),
                aiMode = aiMode,
                onSelectMode = { updateMode(it) },
                messages = messages,
                onNewConversation = {
                    scope.launch {
                        val id = dao.insertConversation(
                            ConversationEntity(title = "محادثة ${conversations.size + 1}", mode = aiMode.code)
                        )
                        activeConversationId = id
                    }
                },
                onSendPrompt = { promptText ->
                    scope.launch {
                        val convId = if (activeConversationId > 0L) {
                            activeConversationId
                        } else {
                            dao.insertConversation(ConversationEntity(title = "جلسة جديدة", mode = aiMode.code))
                        }
                        activeConversationId = convId

                        dao.insertMessage(
                            MessageEntity(
                                conversationId = convId,
                                sender = "user",
                                text = promptText,
                                modeUsed = aiMode.code
                            )
                        )

                        val replyText = when (aiMode) {
                            AiMode.OFFLINE -> localAi.generateOfflineReply(
                                prompt = promptText,
                                memories = memories,
                                knowledge = knowledge
                            )
                            AiMode.CLOUD -> {
                                val memoryContext = memories.take(4).joinToString("\n") {
                                    "- ${it.title}: ${it.content}"
                                }
                                val result = cloudAi.generateCloudReply(
                                    apiKey = apiKey,
                                    modelName = modelName,
                                    prompt = promptText,
                                    contextSnippet = memoryContext
                                )
                                result.fold(
                                    onSuccess = { "[الوضع السحابي]\n$it" },
                                    onFailure = { err ->
                                        "تعذر الحصول على رد سحابي: ${err.message ?: "خطأ غير معروف"}"
                                    }
                                )
                            }
                        }

                        dao.insertMessage(
                            MessageEntity(
                                conversationId = convId,
                                sender = "assistant",
                                text = replyText,
                                modeUsed = aiMode.code
                            )
                        )
                    }
                }
            )

            AppTab.MEMORY -> MemoryScreen(
                modifier = Modifier.padding(innerPadding),
                memories = memories,
                onAddMemory = { title, content ->
                    scope.launch {
                        dao.insertMemory(MemoryItemEntity(title = title.trim(), content = content.trim()))
                    }
                },
                onDeleteMemory = { item ->
                    scope.launch { dao.deleteMemory(item) }
                }
            )

            AppTab.KNOWLEDGE -> KnowledgeScreen(
                modifier = Modifier.padding(innerPadding),
                knowledgeList = knowledge,
                importer = importer,
                onSaveKnowledge = { title, content, source ->
                    scope.launch {
                        dao.insertKnowledge(
                            KnowledgeItemEntity(
                                title = title.trim(),
                                content = content.trim(),
                                source = source.trim().ifEmpty { "يدوي" }
                            )
                        )
                    }
                },
                onDeleteKnowledge = { item ->
                    scope.launch { dao.deleteKnowledge(item) }
                }
            )

            AppTab.SETTINGS -> SettingsScreen(
                modifier = Modifier.padding(innerPadding),
                aiMode = aiMode,
                onSelectMode = { updateMode(it) },
                apiKey = apiKey,
                modelName = modelName,
                onSaveSettings = { newKey, newModel ->
                    val cleanedKey = newKey.trim()
                    val cleanedModel = newModel.trim().ifEmpty { "gemini-2.5-flash" }
                    apiKey = cleanedKey
                    modelName = cleanedModel
                    prefs.edit()
                        .putString(KEY_API_KEY, cleanedKey)
                        .putString(KEY_MODEL_NAME, cleanedModel)
                        .apply()
                }
            )
        }
    }
}

@Composable
private fun ChatScreen(
    modifier: Modifier = Modifier,
    aiMode: AiMode,
    onSelectMode: (AiMode) -> Unit,
    messages: List<MessageEntity>,
    onNewConversation: () -> Unit,
    onSendPrompt: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = aiMode == AiMode.OFFLINE,
                    onClick = { onSelectMode(AiMode.OFFLINE) },
                    label = { Text("محلي") }
                )
                FilterChip(
                    selected = aiMode == AiMode.CLOUD,
                    onClick = { onSelectMode(AiMode.CLOUD) },
                    label = { Text("سحابي") }
                )
            }
            OutlinedButton(onClick = onNewConversation) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("جديدة")
            }
        }

        Text(
            text = aiMode.descriptionAr,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp)
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.sender == "user"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUser) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isUser) "أنت" else "يمن AI. (${msg.modeUsed})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("اكتب رسالتك هنا...") },
                maxLines = 4
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty()) {
                        input = ""
                        onSendPrompt(text)
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "إرسال",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun MemoryScreen(
    modifier: Modifier = Modifier,
    memories: List<MemoryItemEntity>,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (MemoryItemEntity) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "الذاكرة المحلية (تُحفظ على جهازك)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("عنوان المعلومة") },
            singleLine = true
        )
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("تفاصيل المعلومة") },
            maxLines = 3
        )
        Button(
            onClick = {
                if (title.isNotBlank() && content.isNotBlank()) {
                    onAddMemory(title, content)
                    title = ""
                    content = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ في الذاكرة")
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(memories, key = { it.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(item.content, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onDeleteMemory(item) }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeScreen(
    modifier: Modifier = Modifier,
    knowledgeList: List<KnowledgeItemEntity>,
    importer: KnowledgeImporter,
    onSaveKnowledge: (String, String, String) -> Unit,
    onDeleteKnowledge: (KnowledgeItemEntity) -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "قاعدة المعرفة المحلية (للاستخدام بدون إنترنت)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("عنوان المادة المعرفية") },
            singleLine = true
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                modifier = Modifier.weight(1f),
                label = { Text("رابط جلب نص (يتطلب إنترنت)") },
                singleLine = true
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        statusMsg = "جاري جلب النص..."
                        val res = importer.fetchFromUrl(urlInput)
                        res.fold(
                            onSuccess = { fetched ->
                                content = fetched
                                if (title.isBlank()) title = urlInput.trim()
                                statusMsg = "تم جلب النص بنجاح. اضغط حفظ لإضافته محلياً."
                            },
                            onFailure = { err ->
                                statusMsg = err.message ?: "تعذر الجلب"
                            }
                        )
                    }
                }
            ) {
                Text("جلب")
            }
        }
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("النص المعرفي") },
            maxLines = 4
        )
        if (statusMsg.isNotBlank()) {
            Text(
                text = statusMsg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Button(
            onClick = {
                if (title.isNotBlank() && content.isNotBlank()) {
                    val src = urlInput.trim().ifEmpty { "إدخال مباشر" }
                    onSaveKnowledge(title, content, src)
                    title = ""
                    urlInput = ""
                    content = ""
                    statusMsg = "تم حفظ المادة في قاعدة المعرفة المحلية."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ في قاعدة المعرفة")
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(knowledgeList, key = { it.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.Bold)
                            Text("المصدر: ${item.source}", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.content.take(180),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        IconButton(onClick = { onDeleteKnowledge(item) }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier = Modifier,
    aiMode: AiMode,
    onSelectMode: (AiMode) -> Unit,
    apiKey: String,
    modelName: String,
    onSaveSettings: (String, String) -> Unit
) {
    var keyDraft by remember(apiKey) { mutableStateOf(apiKey) }
    var modelDraft by remember(modelName) { mutableStateOf(modelName) }
    var savedNote by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "إعدادات التشغيل والاتصال",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = aiMode == AiMode.OFFLINE,
                onClick = { onSelectMode(AiMode.OFFLINE) },
                label = { Text("محلي بدون إنترنت") }
            )
            FilterChip(
                selected = aiMode == AiMode.CLOUD,
                onClick = { onSelectMode(AiMode.CLOUD) },
                label = { Text("سحابي (يتطلب إنترنت)") }
            )
        }
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("مفتاح Gemini API (للوضع السحابي فقط)") },
            singleLine = true
        )
        OutlinedTextField(
            value = modelDraft,
            onValueChange = { modelDraft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("اسم النموذج (مثال: gemini-2.5-flash)") },
            singleLine = true
        )
        Button(
            onClick = {
                onSaveSettings(keyDraft, modelDraft)
                savedNote = "تم حفظ الإعدادات على الجهاز."
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ الإعدادات")
        }
        if (savedNote.isNotBlank()) {
            Text(
                text = savedNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
