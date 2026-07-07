package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProvider
import com.example.ai.GeminiProvider
import com.example.data.*
import kotlinx.coroutines.Delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class GroupViewModel(
    application: Application,
    private val repository: LyraRepository
) : AndroidViewModel(application) {

    private val geminiProvider = GeminiProvider()

    // --- Active Group State ---
    private val _activeGroup = MutableStateFlow<GroupEntity?>(null)
    val activeGroup: StateFlow<GroupEntity?> = _activeGroup.asStateFlow()

    private val _aiMemory = MutableStateFlow("")
    val aiMemory: StateFlow<String> = _aiMemory.asStateFlow()

    // --- Reactive Data Streams for Selected Group ---
    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    private val _members = MutableStateFlow<List<MemberEntity>>(emptyList())
    val members: StateFlow<List<MemberEntity>> = _members.asStateFlow()

    private val _tasks = MutableStateFlow<List<TaskEntity>>(emptyList())
    val tasks: StateFlow<List<TaskEntity>> = _tasks.asStateFlow()

    private val _milestones = MutableStateFlow<List<MilestoneEntity>>(emptyList())
    val milestones: StateFlow<List<MilestoneEntity>> = _milestones.asStateFlow()

    private val _documents = MutableStateFlow<List<DocumentEntity>>(emptyList())
    val documents: StateFlow<List<DocumentEntity>> = _documents.asStateFlow()

    private val _roadmap = MutableStateFlow<List<RoadmapEntity>>(emptyList())
    val roadmap: StateFlow<List<RoadmapEntity>> = _roadmap.asStateFlow()

    // --- Interaction States ---
    private val _typingIndicator = MutableStateFlow<String?>(null) // e.g. "Alex is typing..."
    val typingIndicator: StateFlow<String?> = _typingIndicator.asStateFlow()

    private val _pinnedMessages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val pinnedMessages: StateFlow<List<MessageEntity>> = _pinnedMessages.asStateFlow()

    // --- Jobs for cleaning up listeners ---
    private var messagesJob: Job? = null
    private var membersJob: Job? = null
    private var tasksJob: Job? = null
    private var milestonesJob: Job? = null
    private var docsJob: Job? = null
    private var roadmapJob: Job? = null

    val groups: StateFlow<List<GroupEntity>> = repository.allGroups
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        // Automatically synchronize groups from cloud server
        viewModelScope.launch {
            repository.syncGroups()
        }
        // Create a default collaboration group if none exist yet to seed the database
        viewModelScope.launch {
            groups.collectLatest { list ->
                if (list.isEmpty()) {
                    val defaultGroup = GroupEntity(
                        name = "Alpha Startup Incubator",
                        description = "Our collaborative workspace for launching our AI-powered SaaS product."
                    )
                    repository.createGroup(defaultGroup)
                    
                    // Add standard project elements to default group
                    repository.insertMilestone(MilestoneEntity(groupId = defaultGroup.id, title = "Setup Infrastructure", isCompleted = true))
                    repository.insertMilestone(MilestoneEntity(groupId = defaultGroup.id, title = "MVP Launch", isCompleted = false))
                    
                    repository.insertTask(TaskEntity(groupId = defaultGroup.id, title = "Design Room Database", description = "Setup local caching entities and DAO queries.", status = "Completed"))
                    repository.insertTask(TaskEntity(groupId = defaultGroup.id, title = "Implement AI Abstraction", description = "Create AiProvider class and link Gemini REST stream endpoint.", status = "In Progress"))
                    repository.insertTask(TaskEntity(groupId = defaultGroup.id, title = "Conduct User Interviews", description = "Gather visual feedback on ChatGPT style chat views.", status = "Pending"))

                    repository.insertDocument(DocumentEntity(
                        groupId = defaultGroup.id,
                        title = "Product Requirements Document (PRD)",
                        content = "# PRD: Lyra SaaS\nThis document outlines our core engineering architecture, API integration specs, and user experience requirements."
                    ))

                    repository.insertRoadmap(RoadmapEntity(groupId = defaultGroup.id, quarter = "Q3 2026", title = "AI Copilot Integration", description = "Embed collaborative multi-agent code summaries."))
                    repository.insertRoadmap(RoadmapEntity(groupId = defaultGroup.id, quarter = "Q3 2026", title = "Mobile App Launch", description = "Deploy polished Material 3 edge-to-edge Android interface."))
                } else if (_activeGroup.value == null) {
                    selectGroup(list.first())
                }
            }
        }
    }

    fun selectGroup(group: GroupEntity) {
        _activeGroup.value = group
        
        // Fetch AI memory for this group from server
        viewModelScope.launch {
            _aiMemory.value = repository.getGroupAiMemory(group.id)
        }
        
        // Cancel active listen jobs
        messagesJob?.cancel()
        membersJob?.cancel()
        tasksJob?.cancel()
        milestonesJob?.cancel()
        docsJob?.cancel()
        roadmapJob?.cancel()

        // Sync and listen to Room flows for the selected group
        messagesJob = viewModelScope.launch {
            repository.getMessagesForGroup(group.id).collectLatest { list ->
                _messages.value = list
                // Calculate pinned messages (for simplicity, we pretend messages starting with '📌' are pinned)
                _pinnedMessages.value = list.filter { it.content.startsWith("📌") }
            }
        }

        membersJob = viewModelScope.launch {
            repository.getMembersForGroup(group.id).collectLatest { list ->
                _members.value = list
            }
        }

        tasksJob = viewModelScope.launch {
            repository.getTasksForGroup(group.id).collectLatest { list ->
                _tasks.value = list
            }
        }

        milestonesJob = viewModelScope.launch {
            repository.getMilestonesForGroup(group.id).collectLatest { list ->
                _milestones.value = list
            }
        }

        docsJob = viewModelScope.launch {
            repository.getDocumentsForGroup(group.id).collectLatest { list ->
                _documents.value = list
            }
        }

        roadmapJob = viewModelScope.launch {
            repository.getRoadmapForGroup(group.id).collectLatest { list ->
                _roadmap.value = list
            }
        }
    }

    fun createGroup(name: String, description: String) {
        viewModelScope.launch {
            val newGroup = GroupEntity(name = name, description = description)
            repository.createGroup(newGroup)
            selectGroup(newGroup)
        }
    }

    fun deleteGroup(groupId: String) {
        viewModelScope.launch {
            repository.deleteGroup(groupId)
            if (_activeGroup.value?.id == groupId) {
                _activeGroup.value = null
                _messages.value = emptyList()
            }
        }
    }

    // --- Message Interaction ---
    fun sendGroupMessage(content: String) {
        if (content.isBlank()) return
        val currentGroup = _activeGroup.value ?: return

        viewModelScope.launch {
            // Save User message
            val userMsg = MessageEntity(
                conversationId = null,
                groupId = currentGroup.id,
                senderId = "user",
                senderName = "You",
                content = content,
                isGroup = true
            )
            repository.insertMessage(userMsg)

            // Trigger typing effect & simulated response or AI response
            if (content.contains("@Lyra", ignoreCase = true) || content.contains("AI", ignoreCase = true) || content.contains("help", ignoreCase = true)) {
                triggerAiReply(content, currentGroup)
            } else {
                triggerSimulatedMemberReply(content, currentGroup)
            }
        }
    }

    private fun triggerSimulatedMemberReply(userContent: String, group: GroupEntity) {
        viewModelScope.launch {
            // 1. Brief delay, then show a typing indicator
            delay(1500)
            val responderName = if (Math.random() > 0.5) "Alex Chen" else "Sarah Jenkins"
            _typingIndicator.value = "$responderName is typing..."

            delay(2000)
            _typingIndicator.value = null

            // Generate contextual reply
            val simulatedReply = when {
                userContent.contains("hello", ignoreCase = true) -> "Hey! Glad to sync up here. What are we working on today?"
                userContent.contains("task", ignoreCase = true) || userContent.contains("todo", ignoreCase = true) -> "I can help check off some tasks from the Project Space. Let's make sure our milestone is updated!"
                userContent.contains("code", ignoreCase = true) -> "That code logic looks incredibly solid. Should we ask @Lyra to review it?"
                userContent.contains("prd", ignoreCase = true) || userContent.contains("doc", ignoreCase = true) -> "Let's update the PRD in our Project Docs. Sarah, what do you think?"
                else -> "Awesome. Let's keep making progress. I will review the milestones on our roadmap."
            }

            val replyMsg = MessageEntity(
                conversationId = null,
                groupId = group.id,
                senderId = responderName.replace(" ", "").lowercase(),
                senderName = responderName,
                content = simulatedReply,
                isGroup = true
            )
            repository.insertMessage(replyMsg)
        }
    }

    private fun triggerAiReply(userContent: String, group: GroupEntity) {
        viewModelScope.launch {
            delay(1000)
            _typingIndicator.value = "Lyra (AI) is thinking..."

            // Construct context from current tasks, docs, and milestones for full AI memory!
            val activeTasksText = _tasks.value.joinToString("\n") { "- ${it.title} (${it.status})" }
            val activeMilestonesText = _milestones.value.joinToString("\n") { "- ${it.title} (Completed: ${it.isCompleted})" }
            val teamMemory = _aiMemory.value.ifBlank { "No shared guidelines set." }
            val contextPrompt = """
                You are Lyra, the AI group co-pilot and collaboration participant. 
                You are participating in a live team discussion.
                Here is the current state of the Project Space for this group (${group.name}):
                
                SHARED TEAM KNOWLEDGE MEMORY:
                $teamMemory
                
                ACTIVE TASKS:
                $activeTasksText
                
                ACTIVE MILESTONES:
                $activeMilestonesText
                
                Discuss naturally. Help the team build, plan, design, or write code.
                If you want to suggest/propose a new task, format it exactly like this at the end of your response so the app can automatically parse and add it:
                PROPOSED_TASK: Task Title | Task Description
            """.trimIndent()

            val aiMsgId = UUID.randomUUID().toString()
            val aiMsgPlaceholder = MessageEntity(
                id = aiMsgId,
                conversationId = null,
                groupId = group.id,
                senderId = "lyra",
                senderName = "Lyra (AI)",
                content = "",
                isPending = true,
                isGroup = true
            )
            repository.insertMessage(aiMsgPlaceholder)

            var responseAccumulator = ""
            
            geminiProvider.generateResponseStream(
                prompt = userContent,
                history = _messages.value.filter { it.id != aiMsgId },
                modelName = "Gemini 2.5 Flash",
                systemInstruction = contextPrompt
            ).collect { chunk ->
                _typingIndicator.value = null
                responseAccumulator += chunk
                repository.insertMessage(
                    aiMsgPlaceholder.copy(
                        content = responseAccumulator,
                        isPending = false
                    )
                )
            }

            // Parse any auto-proposals from Lyra!
            parseTaskProposals(responseAccumulator, group.id)
        }
    }

    private fun parseTaskProposals(content: String, groupId: String) {
        viewModelScope.launch {
            val lines = content.split("\n")
            for (line in lines) {
                if (line.trim().startsWith("PROPOSED_TASK:", ignoreCase = true)) {
                    val taskPart = line.substringAfter("PROPOSED_TASK:").trim()
                    val parts = taskPart.split("|")
                    if (parts.isNotEmpty()) {
                        val title = parts[0].trim()
                        val desc = if (parts.size > 1) parts[1].trim() else "Proposed by Lyra assistant."
                        if (title.isNotEmpty()) {
                            // Insert task automatically!
                            repository.insertTask(
                                TaskEntity(
                                    groupId = groupId,
                                    title = title,
                                    description = desc,
                                    status = "Pending"
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Message Controls ---
    fun togglePinMessage(message: MessageEntity) {
        viewModelScope.launch {
            val isPinned = message.content.startsWith("📌")
            val newContent = if (isPinned) {
                message.content.substringAfter("📌").trim()
            } else {
                "📌 " + message.content
            }
            repository.insertMessage(message.copy(content = newContent))
        }
    }

    fun addReaction(message: MessageEntity, emoji: String) {
        viewModelScope.launch {
            val reactions = message.reactions
            val newReactions = if (reactions.isBlank()) {
                emoji
            } else if (reactions.contains(emoji)) {
                reactions // Already reacted
            } else {
                "$reactions,$emoji"
            }
            repository.insertMessage(message.copy(reactions = newReactions))
        }
    }

    fun insertMember(member: MemberEntity) {
        viewModelScope.launch {
            repository.insertMember(member)
        }
    }

    // --- Project Space Controls ---
    fun createTask(title: String, description: String) {
        val currentGroup = _activeGroup.value ?: return
        viewModelScope.launch {
            repository.insertTask(
                TaskEntity(
                    groupId = currentGroup.id,
                    title = title,
                    description = description,
                    status = "Pending"
                )
            )
        }
    }

    fun updateTaskStatus(taskId: String, status: String) {
        viewModelScope.launch {
            repository.updateTaskStatus(taskId, status)
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
        }
    }

    fun createMilestone(title: String, targetDate: Long) {
        val currentGroup = _activeGroup.value ?: return
        viewModelScope.launch {
            repository.insertMilestone(
                MilestoneEntity(
                    groupId = currentGroup.id,
                    title = title,
                    targetDate = targetDate,
                    isCompleted = false
                )
            )
        }
    }

    fun toggleMilestoneCompleted(milestone: MilestoneEntity) {
        viewModelScope.launch {
            repository.insertMilestone(
                milestone.copy(isCompleted = !milestone.isCompleted)
            )
        }
    }

    fun deleteMilestone(id: String) {
        viewModelScope.launch {
            repository.deleteMilestone(id)
        }
    }

    fun createOrUpdateDocument(id: String? = null, title: String, content: String) {
        val currentGroup = _activeGroup.value ?: return
        viewModelScope.launch {
            repository.insertDocument(
                DocumentEntity(
                    id = id ?: UUID.randomUUID().toString(),
                    groupId = currentGroup.id,
                    title = title,
                    content = content,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteDocument(id: String) {
        viewModelScope.launch {
            repository.deleteDocument(id)
        }
    }

    fun createRoadmapItem(quarter: String, title: String, description: String) {
        val currentGroup = _activeGroup.value ?: return
        viewModelScope.launch {
            repository.insertRoadmap(
                RoadmapEntity(
                    groupId = currentGroup.id,
                    quarter = quarter,
                    title = title,
                    description = description,
                    status = "Planned"
                )
            )
        }
    }

    fun updateRoadmapStatus(roadmapItem: RoadmapEntity, status: String) {
        viewModelScope.launch {
            repository.insertRoadmap(roadmapItem.copy(status = status))
        }
    }

    fun deleteRoadmapItem(id: String) {
        viewModelScope.launch {
            repository.deleteRoadmap(id)
        }
    }

    fun updateAiMemory(memory: String) {
        val currentGroup = _activeGroup.value ?: return
        viewModelScope.launch {
            val success = repository.updateGroupAiMemory(currentGroup.id, memory)
            if (success) {
                _aiMemory.value = memory
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        messagesJob?.cancel()
        membersJob?.cancel()
        tasksJob?.cancel()
        milestonesJob?.cancel()
        docsJob?.cancel()
        roadmapJob?.cancel()
    }
}
