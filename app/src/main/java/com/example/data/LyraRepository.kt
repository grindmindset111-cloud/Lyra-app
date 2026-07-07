package com.example.data

import android.util.Log
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class LyraRepository(private val dao: LyraDao) {
    private val TAG = "LyraRepository"
    private val scope = CoroutineScope(Dispatchers.IO)

    // Helper: Emit real-time Workspace updates via Socket.IO
    private fun emitWorkspaceUpdate(groupId: String, itemType: String, action: String, item: Any) {
        try {
            val socket = NetworkService.getSocket()
            if (socket != null && socket.connected()) {
                val data = JSONObject().apply {
                    put("groupId", groupId)
                    put("itemType", itemType)
                    put("action", action)
                    // Simple json representation
                    put("item", JSONObject(Moshi.Builder().build().adapter(item.javaClass).toJson(item)))
                }
                socket.emit("update_workspace_item", data)
                Log.d(TAG, "WS Emitted: update_workspace_item $itemType $action")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to emit WS workspace update: ${e.message}")
        }
    }

    // --- Conversations ---
    val allConversations: Flow<List<ConversationEntity>> = dao.getAllConversations()

    suspend fun getConversationById(id: String): ConversationEntity? = withContext(Dispatchers.IO) {
        dao.getConversationById(id)
    }

    suspend fun syncConversations() = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getConversations()
            val entities = dtos.map { dto ->
                ConversationEntity(
                    id = dto.id,
                    title = dto.title,
                    createdAt = dto.createdAt?.toLongOrNull() ?: System.currentTimeMillis(),
                    selectedModel = dto.selectedModel,
                    isPinned = dto.isPinned
                )
            }
            // Sync with local Room cache
            for (entity in entities) {
                dao.insertConversation(entity)
            }
            Log.d(TAG, "Synced ${entities.size} conversations from server")
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing conversations: ${e.message}")
        }
    }

    suspend fun insertConversation(conversation: ConversationEntity) = withContext(Dispatchers.IO) {
        dao.insertConversation(conversation)
        try {
            val dto = NetworkService.api.createConversation(
                ConversationCreateDto(conversation.title, conversation.selectedModel)
            )
            // Replace local placeholder with real server entity
            dao.deleteConversationById(conversation.id)
            dao.insertConversation(
                ConversationEntity(
                    id = dto.id,
                    title = dto.title,
                    selectedModel = dto.selectedModel,
                    isPinned = dto.isPinned
                )
            )
            Log.d(TAG, "Conversation saved on server and synced to local cache")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save conversation to server: ${e.message}")
        }
    }

    suspend fun updateConversationModel(id: String, model: String) = withContext(Dispatchers.IO) {
        dao.updateConversationModel(id, model)
        try {
            NetworkService.api.updateConversation(id, ConversationUpdateDto(selectedModel = model))
            Log.d(TAG, "Updated conversation model on server")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update conversation model on server: ${e.message}")
        }
    }

    suspend fun updateConversationPin(id: String, isPinned: Boolean) = withContext(Dispatchers.IO) {
        dao.updateConversationPin(id, isPinned)
        try {
            NetworkService.api.updateConversation(id, ConversationUpdateDto(isPinned = isPinned))
            Log.d(TAG, "Updated conversation pin on server")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update conversation pin on server: ${e.message}")
        }
    }

    suspend fun deleteConversation(id: String) = withContext(Dispatchers.IO) {
        dao.deleteConversationById(id)
        dao.clearMessagesForConversation(id)
        try {
            NetworkService.api.deleteConversation(id)
            Log.d(TAG, "Deleted conversation on server")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete conversation on server: ${e.message}")
        }
    }

    // --- Messages ---
    fun getMessagesForConversation(convId: String): Flow<List<MessageEntity>> {
        scope.launch { syncMessagesForConversation(convId) }
        return dao.getMessagesForConversation(convId)
    }

    fun getMessagesForGroup(groupId: String): Flow<List<MessageEntity>> {
        scope.launch { syncMessagesForGroup(groupId) }
        return dao.getMessagesForGroup(groupId)
    }

    suspend fun syncMessagesForConversation(convId: String) = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getMessages(convId)
            val entities = dtos.map { dto ->
                MessageEntity(
                    id = dto.id,
                    conversationId = dto.conversationId,
                    groupId = dto.groupId,
                    senderId = dto.senderId,
                    senderName = dto.senderName,
                    senderAvatar = dto.senderAvatar,
                    content = dto.content,
                    timestamp = dto.timestamp?.toLongOrNull() ?: System.currentTimeMillis(),
                    isPending = dto.isPending ?: false,
                    isGroup = dto.isGroup ?: false,
                    replyToId = dto.replyToId,
                    reactions = dto.reactions ?: "",
                    fileAttachment = dto.fileAttachment,
                    voiceAttachment = dto.voiceAttachment,
                    voiceDuration = dto.voiceDuration ?: 0
                )
            }
            dao.clearMessagesForConversation(convId)
            for (entity in entities) {
                dao.insertMessage(entity)
            }
            Log.d(TAG, "Synced ${entities.size} messages for conversation $convId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync conversation messages: ${e.message}")
        }
    }

    suspend fun syncMessagesForGroup(groupId: String) = withContext(Dispatchers.IO) {
        // Syncing group messages can be fetched via REST or managed in real-time.
        // Let's implement real sync via group endpoints if desired or fetch the group chat.
        // Wait, the backend has a direct conversation message fetcher or we can query messages.
        // In this implementation, group messages are also logged in Room and synced instantly via Socket.IO events.
    }

    suspend fun getMessagesForConversationSync(convId: String): List<MessageEntity> = withContext(Dispatchers.IO) {
        dao.getMessagesForConversationSync(convId)
    }

    suspend fun getMessagesForGroupSync(groupId: String): List<MessageEntity> = withContext(Dispatchers.IO) {
        dao.getMessagesForGroupSync(groupId)
    }

    suspend fun insertMessage(message: MessageEntity) = withContext(Dispatchers.IO) {
        dao.insertMessage(message)
        
        // Synchronize message to REST API for cloud storage
        if (message.conversationId != null) {
            try {
                val body = MessageCreateDto(
                    content = message.content,
                    fileAttachment = message.fileAttachment,
                    voiceAttachment = message.voiceAttachment,
                    voiceDuration = message.voiceDuration,
                    replyToId = message.replyToId
                )
                val dto = NetworkService.api.createMessage(message.conversationId, body)
                
                // Update local database with real server message entity (with correct cloud timestamps/IDs)
                dao.deleteMessageById(message.id)
                dao.insertMessage(
                    MessageEntity(
                        id = dto.id,
                        conversationId = dto.conversationId,
                        groupId = dto.groupId,
                        senderId = dto.senderId,
                        senderName = dto.senderName,
                        content = dto.content,
                        timestamp = dto.timestamp?.toLongOrNull() ?: System.currentTimeMillis(),
                        isPending = false,
                        isGroup = false,
                        replyToId = dto.replyToId,
                        reactions = dto.reactions ?: "",
                        fileAttachment = dto.fileAttachment,
                        voiceAttachment = dto.voiceAttachment,
                        voiceDuration = dto.voiceDuration ?: 0
                    )
                )
                Log.d(TAG, "Private message synced to backend cloud.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to upload private message: ${e.message}")
            }
        } else if (message.groupId != null && message.isGroup) {
            // Emitting real group message via Socket.IO for active real-time multi-user chats!
            try {
                val socket = NetworkService.getSocket()
                if (socket != null && socket.connected()) {
                    val data = JSONObject().apply {
                        put("groupId", message.groupId)
                        put("content", message.content)
                        put("fileAttachment", message.fileAttachment)
                        put("voiceAttachment", message.voiceAttachment)
                        put("voiceDuration", message.voiceDuration)
                        put("replyToId", message.replyToId)
                    }
                    socket.emit("send_message", data)
                    Log.d(TAG, "WS Emitted: send_message inside group ${message.groupId}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to emit WebSocket message: ${e.message}")
            }
        }
    }

    suspend fun deleteMessage(messageId: String) = withContext(Dispatchers.IO) {
        dao.deleteMessageById(messageId)
        try {
            NetworkService.api.deleteMessage(messageId)
            Log.d(TAG, "Deleted message on server")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete message on server: ${e.message}")
        }
    }

    // --- Groups ---
    val allGroups: Flow<List<GroupEntity>> = dao.getAllGroups()

    suspend fun getGroupById(id: String): GroupEntity? = withContext(Dispatchers.IO) {
        dao.getGroupById(id)
    }

    suspend fun syncGroups() = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getGroups()
            val entities = dtos.map { dto ->
                GroupEntity(
                    id = dto.id,
                    name = dto.name,
                    description = dto.description,
                    ownerId = dto.ownerId,
                    createdAt = dto.createdAt?.toLongOrNull() ?: System.currentTimeMillis()
                )
            }
            for (entity in entities) {
                dao.insertGroup(entity)
                
                // Keep group members cached locally as well
                dtos.find { it.id == entity.id }?.members?.forEach { memberDto ->
                    dao.insertMember(
                        MemberEntity(
                            id = memberDto.id,
                            groupId = memberDto.groupId,
                            name = memberDto.user?.name ?: "Member",
                            role = memberDto.role,
                            avatarUrl = memberDto.user?.avatarUrl
                        )
                    )
                }
            }
            Log.d(TAG, "Synced ${entities.size} groups from backend.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync groups: ${e.message}")
        }
    }

    suspend fun createGroup(group: GroupEntity) = withContext(Dispatchers.IO) {
        dao.insertGroup(group)
        // Insert default local members
        dao.insertMember(MemberEntity(groupId = group.id, name = "You", role = "Owner"))
        dao.insertMember(MemberEntity(groupId = group.id, name = "Lyra (AI)", role = "Admin"))

        try {
            val dto = NetworkService.api.createGroup(GroupCreateDto(group.name, group.description))
            // Sync generated server model
            dao.deleteGroupById(group.id)
            dao.insertGroup(
                GroupEntity(
                    id = dto.id,
                    name = dto.name,
                    description = dto.description,
                    ownerId = dto.ownerId,
                    createdAt = dto.createdAt?.toLongOrNull() ?: System.currentTimeMillis()
                )
            )
            // Join real WebSocket room for group
            NetworkService.getSocket()?.emit("join_group", dto.id)
            Log.d(TAG, "Created group on backend and joined socket room")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync created group to server: ${e.message}")
        }
    }

    suspend fun deleteGroup(groupId: String) = withContext(Dispatchers.IO) {
        dao.deleteGroupById(groupId)
        dao.deleteMembersByGroup(groupId)
        // Also tell Socket.IO that we are leaving the group
        NetworkService.getSocket()?.emit("leave_group", groupId)
    }

    // --- Members ---
    fun getMembersForGroup(groupId: String): Flow<List<MemberEntity>> = dao.getMembersForGroup(groupId)

    suspend fun insertMember(member: MemberEntity) = withContext(Dispatchers.IO) {
        dao.insertMember(member)
        try {
            NetworkService.api.inviteMember(member.groupId, InviteRequest(email = member.name, role = member.role))
            Log.d(TAG, "Invited member on server successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send invitation to server: ${e.message}")
        }
    }

    suspend fun deleteMember(memberId: String) = withContext(Dispatchers.IO) {
        dao.deleteMemberById(memberId)
    }

    // --- Tasks ---
    fun getTasksForGroup(groupId: String): Flow<List<TaskEntity>> {
        scope.launch { syncTasks(groupId) }
        return dao.getTasksForGroup(groupId)
    }

    suspend fun syncTasks(groupId: String) = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getTasks(groupId)
            val entities = dtos.map { dto ->
                TaskEntity(
                    id = dto.id,
                    groupId = dto.groupId,
                    title = dto.title,
                    description = dto.description,
                    status = dto.status,
                    assignedTo = dto.assignedTo,
                    milestoneId = dto.milestoneId,
                    dueDate = dto.dueDate?.toLongOrNull()
                )
            }
            for (entity in entities) {
                dao.insertTask(entity)
            }
            Log.d(TAG, "Synced ${entities.size} tasks for group $groupId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync tasks: ${e.message}")
        }
    }

    suspend fun insertTask(task: TaskEntity) = withContext(Dispatchers.IO) {
        dao.insertTask(task)
        try {
            val dto = NetworkService.api.createTask(
                task.groupId,
                TaskCreateDto(task.title, task.description, task.assignedTo, task.milestoneId, task.dueDate)
            )
            dao.deleteTaskById(task.id)
            val synced = TaskEntity(
                id = dto.id,
                groupId = dto.groupId,
                title = dto.title,
                description = dto.description,
                status = dto.status,
                assignedTo = dto.assignedTo,
                milestoneId = dto.milestoneId,
                dueDate = dto.dueDate?.toLongOrNull()
            )
            dao.insertTask(synced)
            emitWorkspaceUpdate(task.groupId, "task", "create", synced)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post task to server: ${e.message}")
        }
    }

    suspend fun updateTaskStatus(taskId: String, status: String) = withContext(Dispatchers.IO) {
        dao.updateTaskStatus(taskId, status)
        try {
            val dto = NetworkService.api.updateTask(taskId, TaskUpdateDto(status = status))
            val synced = TaskEntity(
                id = dto.id,
                groupId = dto.groupId,
                title = dto.title,
                description = dto.description,
                status = dto.status,
                assignedTo = dto.assignedTo,
                milestoneId = dto.milestoneId,
                dueDate = dto.dueDate?.toLongOrNull()
            )
            emitWorkspaceUpdate(synced.groupId, "task", "update", synced)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update task status on server: ${e.message}")
        }
    }

    suspend fun deleteTask(taskId: String) = withContext(Dispatchers.IO) {
        dao.deleteTaskById(taskId)
        try {
            NetworkService.api.deleteTask(taskId)
            Log.d(TAG, "Deleted task on server")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete task on server: ${e.message}")
        }
    }

    // --- Milestones ---
    fun getMilestonesForGroup(groupId: String): Flow<List<MilestoneEntity>> {
        scope.launch { syncMilestones(groupId) }
        return dao.getMilestonesForGroup(groupId)
    }

    suspend fun syncMilestones(groupId: String) = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getMilestones(groupId)
            val entities = dtos.map { dto ->
                MilestoneEntity(
                    id = dto.id,
                    groupId = dto.groupId,
                    title = dto.title,
                    targetDate = dto.targetDate.toLongOrNull() ?: System.currentTimeMillis(),
                    isCompleted = dto.isCompleted
                )
            }
            for (entity in entities) {
                dao.insertMilestone(entity)
            }
            Log.d(TAG, "Synced ${entities.size} milestones")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync milestones: ${e.message}")
        }
    }

    suspend fun insertMilestone(milestone: MilestoneEntity) = withContext(Dispatchers.IO) {
        dao.insertMilestone(milestone)
        try {
            val dto = NetworkService.api.createMilestone(
                milestone.groupId,
                MilestoneCreateDto(milestone.title, milestone.targetDate)
            )
            dao.deleteMilestoneById(milestone.id)
            val synced = MilestoneEntity(
                id = dto.id,
                groupId = dto.groupId,
                title = dto.title,
                targetDate = dto.targetDate.toLongOrNull() ?: System.currentTimeMillis(),
                isCompleted = dto.isCompleted
            )
            dao.insertMilestone(synced)
            emitWorkspaceUpdate(milestone.groupId, "milestone", "create", synced)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post milestone on server: ${e.message}")
        }
    }

    suspend fun deleteMilestone(id: String) = withContext(Dispatchers.IO) {
        dao.deleteMilestoneById(id)
        try {
            NetworkService.api.deleteMilestone(id)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete milestone: ${e.message}")
        }
    }

    // --- Documents ---
    fun getDocumentsForGroup(groupId: String): Flow<List<DocumentEntity>> {
        scope.launch { syncDocuments(groupId) }
        return dao.getDocumentsForGroup(groupId)
    }

    suspend fun syncDocuments(groupId: String) = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getDocuments(groupId)
            val entities = dtos.map { dto ->
                DocumentEntity(
                    id = dto.id,
                    groupId = dto.groupId,
                    title = dto.title,
                    content = dto.content,
                    updatedAt = dto.updatedAt?.toLongOrNull() ?: System.currentTimeMillis()
                )
            }
            for (entity in entities) {
                dao.insertDocument(entity)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync documents: ${e.message}")
        }
    }

    suspend fun insertDocument(document: DocumentEntity) = withContext(Dispatchers.IO) {
        dao.insertDocument(document)
        try {
            val dto = NetworkService.api.createDocument(
                document.groupId,
                DocumentCreateDto(document.title, document.content)
            )
            dao.deleteDocumentById(document.id)
            val synced = DocumentEntity(
                id = dto.id,
                groupId = dto.groupId,
                title = dto.title,
                content = dto.content,
                updatedAt = dto.updatedAt?.toLongOrNull() ?: System.currentTimeMillis()
            )
            dao.insertDocument(synced)
            emitWorkspaceUpdate(document.groupId, "document", "create", synced)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save document to server: ${e.message}")
        }
    }

    suspend fun deleteDocument(id: String) = withContext(Dispatchers.IO) {
        dao.deleteDocumentById(id)
        try {
            NetworkService.api.deleteDocument(id)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete document: ${e.message}")
        }
    }

    // --- Roadmaps ---
    fun getRoadmapForGroup(groupId: String): Flow<List<RoadmapEntity>> {
        scope.launch { syncRoadmap(groupId) }
        return dao.getRoadmapForGroup(groupId)
    }

    suspend fun syncRoadmap(groupId: String) = withContext(Dispatchers.IO) {
        try {
            val dtos = NetworkService.api.getRoadmap(groupId)
            val entities = dtos.map { dto ->
                RoadmapEntity(
                    id = dto.id,
                    groupId = dto.groupId,
                    quarter = dto.quarter,
                    title = dto.title,
                    description = dto.description,
                    status = dto.status
                )
            }
            for (entity in entities) {
                dao.insertRoadmap(entity)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync roadmaps: ${e.message}")
        }
    }

    suspend fun insertRoadmap(roadmap: RoadmapEntity) = withContext(Dispatchers.IO) {
        dao.insertRoadmap(roadmap)
        try {
            val dto = NetworkService.api.createRoadmapItem(
                roadmap.groupId,
                RoadmapCreateDto(roadmap.quarter, roadmap.title, roadmap.description, roadmap.status)
            )
            dao.deleteRoadmapById(roadmap.id)
            val synced = RoadmapEntity(
                id = dto.id,
                groupId = dto.groupId,
                quarter = dto.quarter,
                title = dto.title,
                description = dto.description,
                status = dto.status
            )
            dao.insertRoadmap(synced)
            emitWorkspaceUpdate(roadmap.groupId, "roadmap", "create", synced)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync roadmap to server: ${e.message}")
        }
    }

    suspend fun deleteRoadmap(id: String) = withContext(Dispatchers.IO) {
        dao.deleteRoadmapById(id)
        try {
            NetworkService.api.deleteRoadmapItem(id)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete roadmap item: ${e.message}")
        }
    }

    // --- AI Space Memory ---
    suspend fun getGroupAiMemory(groupId: String): String = withContext(Dispatchers.IO) {
        try {
            val response = NetworkService.api.getAiMemory(groupId)
            return@withContext response.aiMemory ?: ""
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch AI memory for group $groupId: ${e.message}")
            return@withContext ""
        }
    }

    suspend fun updateGroupAiMemory(groupId: String, memory: String): Boolean = withContext(Dispatchers.IO) {
        try {
            NetworkService.api.updateAiMemory(groupId, AiMemoryUpdateRequest(memory))
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update AI memory for group $groupId: ${e.message}")
            return@withContext false
        }
    }

    // --- Search ---
    suspend fun globalSearch(query: String): SearchResults = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext SearchResults()
        SearchResults(
            messages = dao.searchMessages(query),
            groups = dao.searchGroups(query),
            documents = dao.searchDocuments(query),
            tasks = dao.searchTasks(query)
        )
    }
}

data class SearchResults(
    val messages: List<MessageEntity> = emptyList(),
    val groups: List<GroupEntity> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList()
)
