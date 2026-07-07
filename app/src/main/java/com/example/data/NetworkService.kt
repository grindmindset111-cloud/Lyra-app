package com.example.data

import android.content.Context
import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.json.JSONObject
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.*
import java.net.URISyntaxException
import java.util.concurrent.TimeUnit

// --- Retrofit Request & Response Models ---

data class RegisterRequest(val email: String, val name: String, val password: String)
data class AuthResponse(val message: String, val token: String, val user: UserDto)
data class UserDto(val id: String, val email: String, val name: String, val avatarUrl: String? = null)

data class LoginRequest(val email: String, val password: String)
data class ResetPasswordRequest(val email: String, val newPassword: String)

data class ConversationDto(val id: String, val title: String, val createdAt: String?, val selectedModel: String, val isPinned: Boolean)
data class ConversationCreateDto(val title: String, val selectedModel: String)
data class ConversationUpdateDto(val title: String? = null, val selectedModel: String? = null, val isPinned: Boolean? = null)

data class MessageDto(
    val id: String,
    val conversationId: String?,
    val groupId: String?,
    val senderId: String,
    val senderName: String,
    val senderAvatar: String? = null,
    val content: String,
    val timestamp: String?,
    val isPending: Boolean? = false,
    val isGroup: Boolean? = false,
    val replyToId: String? = null,
    val reactions: String? = "",
    val fileAttachment: String? = null,
    val voiceAttachment: String? = null,
    val voiceDuration: Int? = 0
)

data class MessageCreateDto(
    val content: String,
    val fileAttachment: String? = null,
    val voiceAttachment: String? = null,
    val voiceDuration: Int? = 0,
    val replyToId: String? = null
)

data class GroupDto(
    val id: String,
    val name: String,
    val description: String,
    val ownerId: String,
    val createdAt: String?,
    val members: List<GroupMemberDto>? = null
)

data class GroupMemberDto(
    val id: String,
    val groupId: String,
    val userId: String,
    val role: String,
    val user: UserDto? = null
)

data class GroupCreateDto(val name: String, val description: String)
data class InviteRequest(val email: String, val role: String? = "Member")

data class TaskDto(
    val id: String,
    val groupId: String,
    val title: String,
    val description: String,
    val status: String,
    val assignedTo: String?,
    val milestoneId: String?,
    val dueDate: String?
)

data class TaskCreateDto(
    val title: String,
    val description: String,
    val assignedTo: String? = null,
    val milestoneId: String? = null,
    val dueDate: Long? = null
)

data class TaskUpdateDto(
    val title: String? = null,
    val description: String? = null,
    val status: String? = null,
    val assignedTo: String? = null,
    val dueDate: Long? = null
)

data class MilestoneDto(
    val id: String,
    val groupId: String,
    val title: String,
    val targetDate: String,
    val isCompleted: Boolean
)

data class MilestoneCreateDto(val title: String, val targetDate: Long)
data class MilestoneUpdateDto(val title: String? = null, val targetDate: Long? = null, val isCompleted: Boolean? = null)

data class DocumentDto(
    val id: String,
    val groupId: String,
    val title: String,
    val content: String,
    val updatedAt: String?
)

data class DocumentCreateDto(val title: String, val content: String)

data class RoadmapItemDto(
    val id: String,
    val groupId: String,
    val quarter: String,
    val title: String,
    val description: String,
    val status: String
)

data class RoadmapCreateDto(val quarter: String, val title: String, val description: String, val status: String? = "Planned")
data class RoadmapUpdateDto(val quarter: String? = null, val title: String? = null, val description: String? = null, val status: String? = null)

data class AiMemoryResponse(val aiMemory: String?)
data class AiMemoryUpdateRequest(val aiMemory: String)
data class AiQueryRequest(val prompt: String)
data class AiQueryResponse(val content: String)

// --- Retrofit API Service ---

interface LyraApiService {

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Map<String, String>

    @GET("api/auth/profile")
    suspend fun getProfile(): UserDto

    @PUT("api/auth/profile")
    suspend fun updateProfile(@Body body: Map<String, String>): AuthResponse

    // Conversations
    @GET("api/conversations")
    suspend fun getConversations(): List<ConversationDto>

    @POST("api/conversations")
    suspend fun createConversation(@Body body: ConversationCreateDto): ConversationDto

    @PUT("api/conversations/{id}")
    suspend fun updateConversation(@Path("id") id: String, @Body body: ConversationUpdateDto): ConversationDto

    @DELETE("api/conversations/{id}")
    suspend fun deleteConversation(@Path("id") id: String): Map<String, String>

    // Messages
    @GET("api/conversations/{conversationId}/messages")
    suspend fun getMessages(@Path("conversationId") conversationId: String): List<MessageDto>

    @POST("api/conversations/{conversationId}/messages")
    suspend fun createMessage(@Path("conversationId") conversationId: String, @Body body: MessageCreateDto): MessageDto

    @PUT("api/messages/{messageId}")
    suspend fun editMessage(@Path("messageId") messageId: String, @Body body: Map<String, String>): MessageDto

    @DELETE("api/messages/{messageId}")
    suspend fun deleteMessage(@Path("messageId") messageId: String): Map<String, String>

    // Groups & Members
    @GET("api/groups")
    suspend fun getGroups(): List<GroupDto>

    @POST("api/groups")
    suspend fun createGroup(@Body body: GroupCreateDto): GroupDto

    @POST("api/groups/{groupId}/invite")
    suspend fun inviteMember(@Path("groupId") groupId: String, @Body body: InviteRequest): Map<String, Any>

    @DELETE("api/groups/{groupId}/members/{memberUserId}")
    suspend fun removeMember(@Path("groupId") groupId: String, @Path("memberUserId") memberUserId: String): Map<String, String>

    // Tasks
    @GET("api/groups/{groupId}/tasks")
    suspend fun getTasks(@Path("groupId") groupId: String): List<TaskDto>

    @POST("api/groups/{groupId}/tasks")
    suspend fun createTask(@Path("groupId") groupId: String, @Body body: TaskCreateDto): TaskDto

    @PUT("api/tasks/{taskId}")
    suspend fun updateTask(@Path("taskId") taskId: String, @Body body: TaskUpdateDto): TaskDto

    @DELETE("api/tasks/{taskId}")
    suspend fun deleteTask(@Path("taskId") taskId: String): Map<String, String>

    // Milestones
    @GET("api/groups/{groupId}/milestones")
    suspend fun getMilestones(@Path("groupId") groupId: String): List<MilestoneDto>

    @POST("api/groups/{groupId}/milestones")
    suspend fun createMilestone(@Path("groupId") groupId: String, @Body body: MilestoneCreateDto): MilestoneDto

    @PUT("api/milestones/{milestoneId}")
    suspend fun updateMilestone(@Path("milestoneId") milestoneId: String, @Body body: MilestoneUpdateDto): MilestoneDto

    @DELETE("api/milestones/{milestoneId}")
    suspend fun deleteMilestone(@Path("milestoneId") milestoneId: String): Map<String, String>

    // Documents
    @GET("api/groups/{groupId}/documents")
    suspend fun getDocuments(@Path("groupId") groupId: String): List<DocumentDto>

    @POST("api/groups/{groupId}/documents")
    suspend fun createDocument(@Path("groupId") groupId: String, @Body body: DocumentCreateDto): DocumentDto

    @PUT("api/documents/{documentId}")
    suspend fun updateDocument(@Path("documentId") documentId: String, @Body body: DocumentCreateDto): DocumentDto

    @DELETE("api/documents/{documentId}")
    suspend fun deleteDocument(@Path("documentId") documentId: String): Map<String, String>

    // Roadmaps
    @GET("api/groups/{groupId}/roadmap")
    suspend fun getRoadmap(@Path("groupId") groupId: String): List<RoadmapItemDto>

    @POST("api/groups/{groupId}/roadmap")
    suspend fun createRoadmapItem(@Path("groupId") groupId: String, @Body body: RoadmapCreateDto): RoadmapItemDto

    @PUT("api/roadmap/{itemId}")
    suspend fun updateRoadmapItem(@Path("itemId") itemId: String, @Body body: RoadmapUpdateDto): RoadmapItemDto

    @DELETE("api/roadmap/{itemId}")
    suspend fun deleteRoadmapItem(@Path("itemId") itemId: String): Map<String, String>

    // AI Space
    @GET("api/groups/{groupId}/ai-memory")
    suspend fun getAiMemory(@Path("groupId") groupId: String): AiMemoryResponse

    @PUT("api/groups/{groupId}/ai-memory")
    suspend fun updateAiMemory(@Path("groupId") groupId: String, @Body body: AiMemoryUpdateRequest): AiMemoryResponse

    @POST("api/groups/{groupId}/query-ai")
    suspend fun queryGroupAi(@Path("groupId") groupId: String, @Body body: AiQueryRequest): AiQueryResponse
}

// --- Network client configuration ---

object NetworkService {
    private const val TAG = "NetworkService"
    
    // Default server address: configured base URL
    var currentServerUrl = "https://ais-dev-vh7xzlc6eivwbtftiqochl-1008367566.europe-west2.run.app/"
        private set

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private var activeToken: String? = null
    private var cachedDao: LyraDao? = null

    fun registerDao(lyraDao: LyraDao) {
        cachedDao = lyraDao
    }

    // Setup network configurations
    fun init(context: Context) {
        val prefs = context.getSharedPreferences("lyra_network_prefs", Context.MODE_PRIVATE)
        val savedUrl = prefs.getString("server_url", "")
        if (!savedUrl.isNullOrBlank()) {
            currentServerUrl = if (savedUrl.endsWith("/")) savedUrl else "$savedUrl/"
        }
        
        val authPrefs = context.getSharedPreferences("lyra_auth_prefs", Context.MODE_PRIVATE)
        activeToken = authPrefs.getString("session_token", null)
    }

    fun updateServerUrl(context: Context, newUrl: String) {
        var cleanUrl = newUrl.trim()
        if (cleanUrl.isNotEmpty()) {
            if (!cleanUrl.endsWith("/")) {
                cleanUrl = "$cleanUrl/"
            }
            currentServerUrl = cleanUrl
            context.getSharedPreferences("lyra_network_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("server_url", cleanUrl)
                .apply()
        }
    }

    fun setAuthToken(token: String?) {
        activeToken = token
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val requestBuilder = chain.request().newBuilder()
                activeToken?.let { token ->
                    requestBuilder.addHeader("Authorization", "Bearer $token")
                }
                chain.proceed(requestBuilder.build())
            }
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val api: LyraApiService by lazy {
        Retrofit.Builder()
            .baseUrl(currentServerUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(LyraApiService::class.java)
    }

    // --- Socket.IO Connection Management ---
    private var socket: Socket? = null

    @Synchronized
    fun getSocket(): Socket? {
        if (socket == null && activeToken != null) {
            try {
                val opts = IO.Options().apply {
                    forceNew = true
                    reconnection = true
                    // Handshake Auth payload
                    auth = mapOf("token" to activeToken)
                }
                // Construct socket pointing to server URL (removing final slash)
                val socketUrl = currentServerUrl.removeSuffix("/")
                val s = IO.socket(socketUrl, opts)
                
                // Set up real-time listener registrations
                s.on("new_message") { args ->
                    val payload = args.getOrNull(0)?.toString() ?: return@on
                    Log.d(TAG, "WS Received new_message payload: $payload")
                    try {
                        val obj = JSONObject(payload)
                        val entity = MessageEntity(
                            id = obj.optString("id"),
                            conversationId = if (obj.isNull("conversationId")) null else obj.optString("conversationId"),
                            groupId = if (obj.isNull("groupId")) null else obj.optString("groupId"),
                            senderId = obj.optString("senderId"),
                            senderName = obj.optString("senderName"),
                            senderAvatar = if (obj.isNull("senderAvatar")) null else obj.optString("senderAvatar"),
                            content = obj.optString("content"),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            isPending = false,
                            isGroup = obj.optBoolean("isGroup", false),
                            replyToId = if (obj.isNull("replyToId")) null else obj.optString("replyToId"),
                            reactions = obj.optString("reactions", ""),
                            fileAttachment = if (obj.isNull("fileAttachment")) null else obj.optString("fileAttachment"),
                            voiceAttachment = if (obj.isNull("voiceAttachment")) null else obj.optString("voiceAttachment"),
                            voiceDuration = obj.optInt("voiceDuration", 0)
                        )
                        CoroutineScope(Dispatchers.IO).launch {
                            cachedDao?.insertMessage(entity)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "WS Parsing error on new_message: ${e.message}")
                    }
                }

                s.on("workspace_item_changed") { args ->
                    val payload = args.getOrNull(0)?.toString() ?: return@on
                    Log.d(TAG, "WS Received workspace_item_changed payload: $payload")
                    try {
                        val obj = JSONObject(payload)
                        val itemType = obj.getString("itemType")
                        val action = obj.getString("action")
                        val itemObj = obj.getJSONObject("item")
                        
                        CoroutineScope(Dispatchers.IO).launch {
                            when (itemType) {
                                "task" -> {
                                    val id = itemObj.getString("id")
                                    if (action == "delete") {
                                        cachedDao?.deleteTaskById(id)
                                    } else {
                                        val entity = TaskEntity(
                                            id = id,
                                            groupId = itemObj.getString("groupId"),
                                            title = itemObj.getString("title"),
                                            description = itemObj.optString("description", ""),
                                            status = itemObj.optString("status", "Pending"),
                                            assignedTo = if (itemObj.isNull("assignedTo")) null else itemObj.optString("assignedTo"),
                                            milestoneId = if (itemObj.isNull("milestoneId")) null else itemObj.optString("milestoneId"),
                                            dueDate = if (itemObj.isNull("dueDate")) null else itemObj.optLong("dueDate")
                                        )
                                        cachedDao?.insertTask(entity)
                                    }
                                }
                                "milestone" -> {
                                    val id = itemObj.getString("id")
                                    if (action == "delete") {
                                        cachedDao?.deleteMilestoneById(id)
                                    } else {
                                        val entity = MilestoneEntity(
                                            id = id,
                                            groupId = itemObj.getString("groupId"),
                                            title = itemObj.getString("title"),
                                            targetDate = itemObj.optLong("targetDate", System.currentTimeMillis()),
                                            isCompleted = itemObj.optBoolean("isCompleted", false)
                                        )
                                        cachedDao?.insertMilestone(entity)
                                    }
                                }
                                "document" -> {
                                    val id = itemObj.getString("id")
                                    if (action == "delete") {
                                        cachedDao?.deleteDocumentById(id)
                                    } else {
                                        val entity = DocumentEntity(
                                            id = id,
                                            groupId = itemObj.getString("groupId"),
                                            title = itemObj.getString("title"),
                                            content = itemObj.optString("content", ""),
                                            updatedAt = itemObj.optLong("updatedAt", System.currentTimeMillis())
                                        )
                                        cachedDao?.insertDocument(entity)
                                    }
                                }
                                "roadmap" -> {
                                    val id = itemObj.getString("id")
                                    if (action == "delete") {
                                        cachedDao?.deleteRoadmapById(id)
                                    } else {
                                        val entity = RoadmapEntity(
                                            id = id,
                                            groupId = itemObj.getString("groupId"),
                                            quarter = itemObj.getString("quarter"),
                                            title = itemObj.getString("title"),
                                            description = itemObj.optString("description", ""),
                                            status = itemObj.optString("status", "Planned")
                                        )
                                        cachedDao?.insertRoadmap(entity)
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "WS Parsing error on workspace_item_changed: ${e.message}")
                    }
                }

                socket = s
                Log.d(TAG, "Socket.IO initialized pointing to: $socketUrl")
            } catch (e: URISyntaxException) {
                Log.e(TAG, "Failed to create Socket instance: ${e.message}")
            }
        }
        return socket
    }

    @Synchronized
    fun connectSocket() {
        getSocket()?.let { s ->
            if (!s.connected()) {
                s.connect()
                Log.d(TAG, "Connecting Socket.IO...")
            }
        }
    }

    @Synchronized
    fun disconnectSocket() {
        socket?.let { s ->
            if (s.connected()) {
                s.disconnect()
                Log.d(TAG, "Disconnected Socket.IO.")
            }
        }
        socket = null
    }
}
