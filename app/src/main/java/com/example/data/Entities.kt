package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val selectedModel: String = "gemini-3.5-flash",
    val isPinned: Boolean = false
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val conversationId: String?, // Nullable for group chats
    val groupId: String?,        // Nullable for private chats
    val senderId: String,        // "user", "lyra", or group member name
    val senderName: String,
    val senderAvatar: String? = null,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPending: Boolean = false,
    val isGroup: Boolean = false,
    val replyToId: String? = null,
    val reactions: String = "",   // Comma-separated emoji reactions: "👍,❤️"
    val fileAttachment: String? = null,
    val voiceAttachment: String? = null,
    val voiceDuration: Int = 0
)

@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String,
    val ownerId: String = "user",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "members")
data class MemberEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val groupId: String,
    val name: String,
    val role: String = "Member", // "Owner", "Admin", "Member"
    val avatarUrl: String? = null
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val groupId: String,
    val title: String,
    val description: String,
    val status: String = "Pending", // "Pending", "In Progress", "Completed"
    val assignedTo: String? = null,
    val milestoneId: String? = null,
    val dueDate: Long? = null
)

@Entity(tableName = "milestones")
data class MilestoneEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val groupId: String,
    val title: String,
    val targetDate: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val groupId: String,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "roadmap_items")
data class RoadmapEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val groupId: String,
    val quarter: String, // e.g., "Q3 2026"
    val title: String,
    val description: String,
    val status: String = "Planned" // "Planned", "In Progress", "Done"
)
