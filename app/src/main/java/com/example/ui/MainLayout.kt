package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.input.PasswordVisualTransformation
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class InAppNotification(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val type: String = "info" // "info", "chat", "success"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainLayout(
    chatViewModel: ChatViewModel,
    groupViewModel: GroupViewModel
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val authManager = remember { LocalAuthManager(context) }
    var isLoggedIn by remember { mutableStateOf(authManager.isLoggedIn()) }
    
    // Theme configuration State
    var isDarkTheme by remember { mutableStateOf(true) }
    
    // Sidebar drawer control
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    
    // Screen routing state
    var currentScreen by remember { mutableStateOf("private_chat") } // "private_chat", "group_workspace", "settings", "search"

    // Search query state
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(SearchResults()) }

    // Modal dialogs
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    // In-app Notification state
    var activeNotification by remember { mutableStateOf<InAppNotification?>(null) }

    // Real-time group message listener for live background notifications
    val groupMessages by groupViewModel.messages.collectAsState()
    LaunchedEffect(groupMessages) {
        val lastMsg = groupMessages.lastOrNull()
        if (lastMsg != null && lastMsg.senderId != "user" && currentScreen != "group_workspace") {
            activeNotification = InAppNotification(
                title = lastMsg.senderName + " (Group Chat)",
                message = lastMsg.content,
                type = "chat"
            )
        }
    }

    // Real-time private chat AI response notifications
    val privateMessages by chatViewModel.messages.collectAsState()
    LaunchedEffect(privateMessages) {
        val lastMsg = privateMessages.lastOrNull()
        if (lastMsg != null && lastMsg.senderId == "lyra" && !lastMsg.isPending && currentScreen != "private_chat") {
            activeNotification = InAppNotification(
                title = "Lyra (AI Co-pilot)",
                message = lastMsg.content,
                type = "chat"
            )
        }
    }

    // Auto-dismiss notifications after 4 seconds
    LaunchedEffect(activeNotification) {
        if (activeNotification != null) {
            delay(4000)
            activeNotification = null
        }
    }

    if (!isLoggedIn) {
        MyApplicationTheme(darkTheme = isDarkTheme) {
            AuthScreen(
                onAuthSuccess = { token, email, name ->
                    isLoggedIn = true
                }
            )
        }
        return
    }

    MyApplicationTheme(darkTheme = isDarkTheme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                SidebarContent(
                    chatViewModel = chatViewModel,
                    groupViewModel = groupViewModel,
                    currentScreen = currentScreen,
                    onScreenSelected = { screen ->
                        currentScreen = screen
                        coroutineScope.launch { drawerState.close() }
                    },
                    onCreateGroupClicked = { showCreateGroupDialog = true },
                    onSearchTriggered = { query ->
                        currentScreen = "search"
                        searchQuery = query
                        coroutineScope.launch {
                            // Run search
                            drawerState.close()
                        }
                    }
                )
            }
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when (currentScreen) {
                                        "private_chat" -> "Lyra Private Chat"
                                        "group_workspace" -> "Team: " + (groupViewModel.activeGroup.collectAsState().value?.name ?: "Workspace")
                                        "settings" -> "Settings"
                                        "search" -> "Search Results"
                                        "profile" -> "Your Profile"
                                        else -> "Lyra"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (currentScreen == "private_chat") {
                                    ModelSelectorDropdown(chatViewModel)
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = { coroutineScope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("menu_button")
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "Open Sidebar")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                            navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                },
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentScreen) {
                        "private_chat" -> PrivateChatScreen(chatViewModel, onShowNotification = { activeNotification = it })
                        "group_workspace" -> GroupWorkspaceScreen(groupViewModel)
                        "settings" -> SettingsScreen(chatViewModel, isDarkTheme, onThemeToggled = { isDarkTheme = it })
                        "profile" -> ProfileScreen(chatViewModel, groupViewModel, onLogout = { isLoggedIn = false })
                        "search" -> SearchScreen(searchQuery, chatViewModel, groupViewModel, onOpenConv = { conv ->
                            chatViewModel.selectConversation(conv)
                            currentScreen = "private_chat"
                        }, onOpenGroup = { group ->
                            groupViewModel.selectGroup(group)
                            currentScreen = "group_workspace"
                        })
                    }

                    // In-app sliding notification banner
                    AnimatedVisibility(
                        visible = activeNotification != null,
                        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(16.dp)
                            .fillMaxWidth()
                            .widthIn(max = 480.dp)
                    ) {
                        activeNotification?.let { notif ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (notif.type == "chat") {
                                            if (notif.title.contains("Lyra")) {
                                                currentScreen = "private_chat"
                                            } else {
                                                currentScreen = "group_workspace"
                                            }
                                        }
                                        activeNotification = null
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (notif.type == "success") Color(0xFF1B3B2B) else Color(0xFF1E1E24)
                                ),
                                border = BorderStroke(1.dp, if (notif.type == "success") EmeraldGreen else Color(0xFF33333F)),
                                shape = RoundedCornerShape(16.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (notif.type == "success") EmeraldGreen else Color(0xFF2E2E3F)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (notif.type == "success") Icons.Default.CheckCircle else Icons.Default.Chat,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = notif.title,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = notif.message,
                                            fontSize = 11.sp,
                                            color = Color.LightGray,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = { activeNotification = null },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close",
                                            tint = Color.Gray,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Create Group Dialog ---
        if (showCreateGroupDialog) {
            var groupName by remember { mutableStateOf("") }
            var groupDesc by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { showCreateGroupDialog = false },
                title = { Text("Create Collaboration Group", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = groupName,
                            onValueChange = { groupName = it },
                            label = { Text("Group Name") },
                            placeholder = { Text("e.g., Nexus Research Project") },
                            modifier = Modifier.fillMaxWidth().testTag("group_name_input")
                        )
                        OutlinedTextField(
                            value = groupDesc,
                            onValueChange = { groupDesc = it },
                            label = { Text("Description") },
                            placeholder = { Text("Goals, tech stack, roadmap...") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (groupName.isNotBlank()) {
                                groupViewModel.createGroup(groupName, groupDesc)
                                showCreateGroupDialog = false
                                currentScreen = "group_workspace"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        modifier = Modifier.testTag("submit_group_button")
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateGroupDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

// ==========================================
//           1. SIDEBAR NAVIGATION
// ==========================================
@Composable
fun SidebarContent(
    chatViewModel: ChatViewModel,
    groupViewModel: GroupViewModel,
    currentScreen: String,
    onScreenSelected: (String) -> Unit,
    onCreateGroupClicked: () -> Unit,
    onSearchTriggered: (String) -> Unit
) {
    val conversations by chatViewModel.conversations.collectAsState()
    val activeConv by chatViewModel.activeConversation.collectAsState()
    val groups by groupViewModel.groups.collectAsState()
    val activeGroup by groupViewModel.activeGroup.collectAsState()
    
    var searchQueryLocal by remember { mutableStateOf("") }

    val pinnedConversations = conversations.filter { it.isPinned }
    val recentConversations = conversations.filter { !it.isPinned }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(290.dp)
            .background(DarkBackground) // Standard dark charcoal theme for sidebar
            .padding(16.dp)
    ) {
        // App header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(EmeraldGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "Lyra Logo",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = "Lyra AI",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = Color.White
                )
                Text(
                    text = "Developer Studio",
                    fontSize = 11.sp,
                    color = EmeraldGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // New Chat Button
        Button(
            onClick = { 
                chatViewModel.createNewConversation()
                onScreenSelected("private_chat")
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SoftCharcoal),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.5f))
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = EmeraldGreen)
            Spacer(Modifier.width(8.dp))
            Text("New Chat", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        // Search inputs
        OutlinedTextField(
            value = searchQueryLocal,
            onValueChange = { 
                searchQueryLocal = it
                if (it.isNotBlank()) onSearchTriggered(it)
            },
            placeholder = { Text("Search chats & code...", fontSize = 13.sp, color = Color.Gray) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", modifier = Modifier.size(16.dp), tint = Color.Gray) },
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SoftCharcoal,
                unfocusedContainerColor = SoftCharcoal,
                focusedBorderColor = EmeraldGreen,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            singleLine = true
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // General Navigation
            item {
                SidebarItem(
                    title = "Private Workspace",
                    icon = Icons.Default.ChatBubbleOutline,
                    isSelected = currentScreen == "private_chat",
                    onClick = { onScreenSelected("private_chat") }
                )
            }

            // Pinned Conversations Section
            if (pinnedConversations.isNotEmpty()) {
                item {
                    Text(
                        text = "PINNED",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 8.dp)
                    )
                }

                items(pinnedConversations) { conv ->
                    SidebarConversationItem(
                        conv = conv,
                        isSelected = currentScreen == "private_chat" && activeConv?.id == conv.id,
                        onSelected = {
                            chatViewModel.selectConversation(conv)
                            onScreenSelected("private_chat")
                        },
                        chatViewModel = chatViewModel
                    )
                }
            }

            // Recent Conversations Section
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 4.dp, start = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECENT CHATS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray
                    )
                }
            }

            if (recentConversations.isEmpty() && pinnedConversations.isEmpty()) {
                item {
                    Text(
                        "No chats yet",
                        fontSize = 12.sp,
                        color = Color.DarkGray,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                items(recentConversations) { conv ->
                    SidebarConversationItem(
                        conv = conv,
                        isSelected = currentScreen == "private_chat" && activeConv?.id == conv.id,
                        onSelected = {
                            chatViewModel.selectConversation(conv)
                            onScreenSelected("private_chat")
                        },
                        chatViewModel = chatViewModel
                    )
                }
            }

            // Groups Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 4.dp, start = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "COLLABORATIVE GROUPS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray
                    )
                    IconButton(
                        onClick = onCreateGroupClicked,
                        modifier = Modifier.size(20.dp)
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = "Create Group", modifier = Modifier.size(16.dp), tint = Color.LightGray)
                    }
                }
            }

            // Groups list
            items(groups) { group ->
                val isSelected = currentScreen == "group_workspace" && activeGroup?.id == group.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) EmeraldGreen.copy(alpha = 0.15f) else Color.Transparent)
                        .clickable {
                            groupViewModel.selectGroup(group)
                            onScreenSelected("group_workspace")
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Groups, 
                        contentDescription = "Group", 
                        tint = if (isSelected) EmeraldGreen else Color.LightGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = group.name,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) Color.White else Color.LightGray,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Divider(color = BorderGray, modifier = Modifier.padding(vertical = 12.dp))

        // Settings option in drawer
        SidebarItem(
            title = "Settings",
            icon = Icons.Default.Settings,
            isSelected = currentScreen == "settings",
            onClick = { onScreenSelected("settings") }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Profile Avatar Card (Navigates to ProfileScreen)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (currentScreen == "profile") EmeraldGreen.copy(alpha = 0.15f) else Color.Transparent)
                .clickable { onScreenSelected("profile") }
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(EmeraldGreen),
                contentAlignment = Alignment.Center
            ) {
                Text("U", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Developer Workspace", 
                    fontWeight = FontWeight.SemiBold, 
                    fontSize = 13.sp,
                    color = Color.White
                )
                Text(
                    "grindmindset111@gmail.com", 
                    fontSize = 11.sp, 
                    color = Color.Gray, 
                    maxLines = 1, 
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = "Open Profile",
                tint = Color.Gray,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SidebarConversationItem(
    conv: ConversationEntity,
    isSelected: Boolean,
    onSelected: () -> Unit,
    chatViewModel: ChatViewModel
) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSelected) SoftCharcoal else Color.Transparent)
                .combinedClickable(
                    onClick = onSelected,
                    onLongClick = { showMenu = true }
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (conv.isPinned) Icons.Default.PushPin else Icons.Default.ChatBubbleOutline, 
                contentDescription = null, 
                tint = if (isSelected) EmeraldGreen else Color.Gray,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = conv.title,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) Color.White else Color.LightGray,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "Options", modifier = Modifier.size(14.dp), tint = Color.Gray)
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            modifier = Modifier.background(SoftCharcoal)
        ) {
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(if (conv.isPinned) "Unpin Chat" else "Pin Chat", color = Color.White)
                    }
                },
                onClick = {
                    chatViewModel.toggleConversationPin(conv)
                    showMenu = false
                }
            )
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Red)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete Chat", color = Color.Red)
                    }
                },
                onClick = {
                    chatViewModel.deleteConversation(conv.id)
                    showMenu = false
                }
            )
        }
    }
}

@Composable
fun SidebarItem(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isSelected) EmeraldGreen else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) EmeraldGreen else MaterialTheme.colorScheme.onSurface
        )
    }
}

// ==========================================
//          MODEL SELECTOR CHIPS
// ==========================================
@Composable
fun ModelSelectorDropdown(chatViewModel: ChatViewModel) {
    val selectedModel by chatViewModel.selectedModel.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    val models = listOf(
        "Gemini 2.5 Flash",
        "Gemini 2.5 Pro",
        "GPT-5",
        "GPT-5 Mini",
        "GPT-4o",
        "GPT-4o Mini"
    )

    Box {
        TextButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.textButtonColors(contentColor = EmeraldGreen),
            modifier = Modifier.testTag("model_selector")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = selectedModel,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = EmeraldGreen
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = EmeraldGreen
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(SoftCharcoal)
        ) {
            models.forEach { model ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = model,
                            fontWeight = if (model == selectedModel) FontWeight.Bold else FontWeight.Normal,
                            color = if (model == selectedModel) EmeraldGreen else Color.White
                        )
                    },
                    onClick = {
                        chatViewModel.selectModel(model)
                        expanded = false
                    }
                )
            }
        }
    }
}

// Helper to allow custom sizing of Icons
@Composable
fun Icon(imageVector: ImageVector, contentDescription: String?, size: androidx.compose.ui.unit.Dp, tint: Color) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size)
    )
}

// ==========================================
//           2. PRIVATE CHAT SCREEN
// ==========================================
@Composable
fun PrivateChatScreen(
    chatViewModel: ChatViewModel,
    onShowNotification: (InAppNotification) -> Unit = {}
) {
    val messages by chatViewModel.messages.collectAsState()
    val isGenerating by chatViewModel.isGenerating.collectAsState()
    val activeConv by chatViewModel.activeConversation.collectAsState()
    
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var textInput by remember { mutableStateOf("") }
    var selectedFileAttachment by remember { mutableStateOf<String?>(null) }
    var showAttachmentDialog by remember { mutableStateOf(false) }
    var showVoiceRecordDialog by remember { mutableStateOf(false) }

    var isUploadingFile by remember { mutableStateOf<String?>(null) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var previewFile by remember { mutableStateOf<String?>(null) }

    // Scroll to latest message on update
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (activeConv == null) {
            // Empty view
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.AutoAwesome, 
                    contentDescription = "AI Assistant", 
                    tint = EmeraldGreen.copy(alpha = 0.3f),
                    modifier = Modifier.size(80.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "How can Lyra help you build today?",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Create software architectures, plan startups, organize tasks, or chat privately with Google & OpenAI models.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { chatViewModel.createNewConversation("Collaborative Venture") },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start New Chat", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Main Message list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { Spacer(modifier = Modifier.height(8.dp)) }

                items(messages) { msg ->
                    MessageBubble(
                        message = msg,
                        chatViewModel = chatViewModel,
                        onEditSubmitted = { updatedContent ->
                            chatViewModel.editMessage(msg.id, updatedContent)
                        },
                        onFileClicked = { previewFile = it }
                    )
                }

                if (isGenerating && messages.lastOrNull()?.senderId == "user") {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .padding(12.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = EmeraldGreen, strokeWidth = 2.dp)
                            Text(
                                "Lyra is typing...",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
                
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }

            // Beautiful ChatGPT Floating capsule input bar
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    // Showing attached file thumbnail if any
                    selectedFileAttachment?.let { file ->
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val icon = when {
                                file.endsWith(".pdf") -> Icons.Default.PictureAsPdf
                                file.endsWith(".zip") -> Icons.Default.FolderZip
                                file.contains("Config") || file.contains("App") -> Icons.Default.Code
                                file.endsWith(".png") || file.endsWith(".jpg") -> Icons.Default.Image
                                else -> Icons.Default.InsertDriveFile
                            }
                            Icon(icon, contentDescription = "Attached File", tint = EmeraldGreen, modifier = Modifier.size(18.dp))
                            Text(file, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                            IconButton(
                                onClick = { selectedFileAttachment = null },
                                modifier = Modifier.size(18.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(12.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Attachment Plus Button
                        IconButton(
                            onClick = { showAttachmentDialog = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach File", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        }

                        // Prompt Input
                        BasicTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("prompt_input"),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            ),
                            cursorBrush = SolidColor(EmeraldGreen),
                            decorationBox = { innerTextField ->
                                if (textInput.isEmpty()) {
                                    Text(
                                        "Message Lyra...",
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                }
                                innerTextField()
                            }
                        )

                        // Headphone/Voice Toggle Button
                        val isVoiceOn by chatViewModel.isVoiceOutputEnabled.collectAsState()
                        IconButton(
                            onClick = { chatViewModel.toggleVoiceOutput() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                if (isVoiceOn) Icons.Default.VolumeUp else Icons.Default.VolumeMute, 
                                contentDescription = "Voice Output",
                                tint = if (isVoiceOn) EmeraldGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }

                        // Audio mic/Send Button
                        if (textInput.isBlank() && selectedFileAttachment == null) {
                            IconButton(
                                onClick = { showVoiceRecordDialog = true },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldGreen.copy(alpha = 0.15f))
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Voice Input", tint = EmeraldGreen, modifier = Modifier.size(20.dp))
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    var msgContent = textInput
                                    var attFile: String? = null
                                    if (selectedFileAttachment != null) {
                                        attFile = selectedFileAttachment
                                    }
                                    chatViewModel.sendMessage(msgContent, fileAttachment = attFile)
                                    textInput = ""
                                    selectedFileAttachment = null
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldGreen)
                                    .testTag("send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Default.Send, contentDescription = "Send Prompt", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // --- Mock Attachment Selection Dialog ---
        if (showAttachmentDialog) {
            val mockFiles = listOf(
                "SystemPRD_v2.pdf",
                "AppIconLogo.png",
                "DatabaseMigrationConfig.kt",
                "ProductRoadmap2026.docx",
                "AlphaBuildSource.zip",
                "SetupInstructions.md"
            )

            Dialog(onDismissRequest = { showAttachmentDialog = false }) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Add Workspace Asset",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            modifier = Modifier.padding(bottom = 12.dp),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Divider(modifier = Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(mockFiles) { file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            showAttachmentDialog = false
                                            isUploadingFile = file
                                            uploadProgress = 0f
                                            coroutineScope.launch {
                                                for (progressVal in 1..100) {
                                                    delay(15)
                                                    uploadProgress = progressVal / 100f
                                                }
                                                isUploadingFile = null
                                                selectedFileAttachment = file
                                                onShowNotification(
                                                    InAppNotification(
                                                        title = "Asset Uploaded Successfully",
                                                        message = "$file uploaded successfully to Lyra Workspace CDN.",
                                                        type = "success"
                                                    )
                                                )
                                            }
                                        }
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val icon = when {
                                        file.endsWith(".pdf") -> Icons.Default.PictureAsPdf
                                        file.endsWith(".zip") -> Icons.Default.FolderZip
                                        file.contains("Config") || file.contains("App") -> Icons.Default.Code
                                        file.endsWith(".png") || file.endsWith(".jpg") -> Icons.Default.Image
                                        else -> Icons.Default.InsertDriveFile
                                    }
                                    Icon(icon, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(24.dp))
                                    Text(file, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Rich Voice Input Recording Dialog with Animated Waves and Real Timer ---
        if (showVoiceRecordDialog) {
            var recordingSeconds by remember { mutableStateOf(0) }
            
            // Increment timer every 1 second
            LaunchedEffect(Unit) {
                while (true) {
                    delay(1000)
                    recordingSeconds++
                }
            }
            
            val formattedTime = String.format("00:%02d", recordingSeconds)

            // Animated wave heights
            val infiniteTransition = rememberInfiniteTransition()
            val wavePulse1 by infiniteTransition.animateFloat(
                initialValue = 12f, targetValue = 42f,
                animationSpec = infiniteRepeatable(animation = tween(450, easing = LinearEasing), repeatMode = RepeatMode.Reverse)
            )
            val wavePulse2 by infiniteTransition.animateFloat(
                initialValue = 8f, targetValue = 54f,
                animationSpec = infiniteRepeatable(animation = tween(350, easing = LinearEasing), repeatMode = RepeatMode.Reverse)
            )
            val wavePulse3 by infiniteTransition.animateFloat(
                initialValue = 14f, targetValue = 30f,
                animationSpec = infiniteRepeatable(animation = tween(550, easing = LinearEasing), repeatMode = RepeatMode.Reverse)
            )
            val wavePulse4 by infiniteTransition.animateFloat(
                initialValue = 6f, targetValue = 48f,
                animationSpec = infiniteRepeatable(animation = tween(400, easing = LinearEasing), repeatMode = RepeatMode.Reverse)
            )

            Dialog(onDismissRequest = { showVoiceRecordDialog = false }) {
                Card(
                    modifier = Modifier.size(260.dp, 300.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Listening to Voice Memo",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            formattedTime,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldGreen,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Animated Waves
                        Row(
                            modifier = Modifier.height(60.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.width(6.dp).height(wavePulse1.dp).clip(CircleShape).background(EmeraldGreen))
                            Box(modifier = Modifier.width(6.dp).height(wavePulse2.dp).clip(CircleShape).background(EmeraldGreen))
                            Box(modifier = Modifier.width(6.dp).height(wavePulse3.dp).clip(CircleShape).background(EmeraldGreen))
                            Box(modifier = Modifier.width(6.dp).height(wavePulse4.dp).clip(CircleShape).background(EmeraldGreen))
                            Box(modifier = Modifier.width(6.dp).height(wavePulse2.dp).clip(CircleShape).background(EmeraldGreen))
                            Box(modifier = Modifier.width(6.dp).height(wavePulse1.dp).clip(CircleShape).background(EmeraldGreen))
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TextButton(
                                onClick = { showVoiceRecordDialog = false }
                            ) {
                                Text("Cancel", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                            Button(
                                onClick = {
                                    // Send real voice attachment
                                    chatViewModel.sendMessage(
                                        content = "",
                                        fileAttachment = null,
                                        voiceAttachment = "voice_memo_${System.currentTimeMillis()}.mp3",
                                        voiceDuration = if (recordingSeconds > 0) recordingSeconds else 8
                                    )
                                    showVoiceRecordDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, size = 16.dp, tint = Color.White)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Send Memo", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // --- Progressive Upload Progress Dialog ---
        if (isUploadingFile != null) {
            Dialog(onDismissRequest = {}) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            progress = { uploadProgress },
                            color = EmeraldGreen,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                            modifier = Modifier.size(64.dp),
                            strokeWidth = 6.dp
                        )
                        Text(
                            "Uploading Workspace Asset...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = isUploadingFile ?: "",
                            fontSize = 13.sp,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${(uploadProgress * 100).toInt()}% • ${String.format("%.1f", uploadProgress * 2.4)} MB / 2.4 MB",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }

        // --- Interactive File Preview Dialog ---
        if (previewFile != null) {
            val file = previewFile!!
            val previewTitle = file
            val previewContent = when {
                file.endsWith(".pdf") -> """
                    # PRODUCT REQUIREMENTS DOCUMENT: LYRA CO-PILOT
                    
                    ## 1. Vision & Strategy
                    To empower modern engineering teams with client-side AI co-creation, collaborative workspaces, and real-time persistent synchronization.
                    
                    ## 2. Core Modules
                    - **Secure Auth Proxy**: Cryptographic HS256 JWT tokens.
                    - **Local Room Caching**: Fully offline-capable persistence layer.
                    - **Advanced Telemetry**: Project spaces with milestones, roadmaps, and tasks.
                """.trimIndent()
                
                file.endsWith(".kt") -> """
                    package com.example.data
                    
                    import androidx.room.migration.Migration
                    import androidx.sqlite.db.SupportSQLiteDatabase
                    
                    object DatabaseMigrationConfig {
                        val MIGRATION_1_2 = object : Migration(1, 2) {
                            override fun migrate(db: SupportSQLiteDatabase) {
                                // Create user session metadata table
                                db.execSQL("CREATE TABLE IF NOT EXISTS `users` (`id` TEXT PRIMARY KEY, `email` TEXT, `token` TEXT)")
                            }
                        }
                    }
                """.trimIndent()
                
                file.endsWith(".docx") -> """
                    # LYRA ROADMAP 2026 (CONFIDENTIAL)
                    
                    * **Q1 2026**: Core client-side room persistence framework and edge-to-edge screens.
                    * **Q2 2026**: Live socket networking abstraction layer and mock server simulations.
                    * **Q3 2026**: High-speed AI generation with streaming responses via Gemini and OpenAI.
                    * **Q4 2026**: Global distribution, encrypted group sharing, and team workspaces.
                """.trimIndent()
                
                file.endsWith(".zip") -> """
                    [ZIP ARCHIVE CONTENTS - 2.8 MB]
                    - app/src/main/java/com/example/MainActivity.kt
                    - app/src/main/java/com/example/data/Entities.kt
                    - app/src/main/java/com/example/data/AppDatabase.kt
                    - app/src/main/java/com/example/ai/AiProvider.kt
                    - app/build.gradle.kts
                """.trimIndent()
                
                file.endsWith(".md") -> """
                    # SETUP INSTRUCTIONS
                    
                    1. Add your `GEMINI_API_KEY` to the Google AI Studio Secrets Panel.
                    2. Create your first group and begin collaborating!
                """.trimIndent()
                
                else -> "File loaded into local workspace context memory successfully."
            }

            Dialog(onDismissRequest = { previewFile = null }) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp)
                        .padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val previewIcon = when {
                                    file.endsWith(".pdf") -> Icons.Default.PictureAsPdf
                                    file.endsWith(".zip") -> Icons.Default.FolderZip
                                    file.contains("Config") -> Icons.Default.Code
                                    file.endsWith(".png") || file.endsWith(".jpg") || file.contains("Logo") -> Icons.Default.Image
                                    else -> Icons.Default.InsertDriveFile
                                }
                                Icon(previewIcon, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(24.dp))
                                Text(
                                    text = previewTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp)
                                )
                            }
                            IconButton(onClick = { previewFile = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(20.dp))
                            }
                        }
                        
                        Divider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                        
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(12.dp)
                        ) {
                            if (file.endsWith(".png") || file.endsWith(".jpg") || file.contains("Logo")) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = "Vector graphics sparkle",
                                        tint = EmeraldGreen,
                                        modifier = Modifier.size(80.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text("Lyra Vector Sparkle Asset", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Gradient Fill: EmeraldGreen to SlateGray", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                }
                            } else {
                                LazyColumn {
                                    item {
                                        Text(
                                            text = previewContent,
                                            fontFamily = if (file.endsWith(".kt") || file.endsWith(".zip")) FontFamily.Monospace else FontFamily.Default,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
//          MESSAGE BUBBLE & MARKDOWN
// ==========================================
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: MessageEntity,
    chatViewModel: ChatViewModel,
    onEditSubmitted: (String) -> Unit,
    onFileClicked: (String) -> Unit = {}
) {
    val isUser = message.senderId == "user"
    var isEditing by remember { mutableStateOf(false) }
    var editTextFieldValue by remember { mutableStateOf(message.content) }
    var showActionsDialog by remember { mutableStateOf(false) }
    
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (message.senderId == "lyra") EmeraldGreen else MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Text(message.senderName.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
        }

        Column(
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            // Sender name and Time
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 3.dp)
            ) {
                Text(message.senderName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                val format = SimpleDateFormat("h:mm a", Locale.getDefault())
                Text(format.format(Date(message.timestamp)), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
            }

            // Message Box
            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isUser) 18.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 18.dp
                        )
                    )
                    .background(
                        if (isUser) EmeraldGreen.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .border(
                        1.dp,
                        if (isUser) EmeraldGreen.copy(alpha = 0.25f) else Color.Transparent,
                        RoundedCornerShape(18.dp)
                    )
                    .combinedClickable(
                        onLongClick = { showActionsDialog = true },
                        onClick = { /* Select */ }
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isEditing) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editTextFieldValue,
                                onValueChange = { editTextFieldValue = it },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 10
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        onEditSubmitted(editTextFieldValue)
                                        isEditing = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Save")
                                }
                                TextButton(onClick = { isEditing = false }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    } else {
                        // 1. Render main content if not empty
                        if (message.content.isNotEmpty()) {
                            MarkdownContent(message.content)
                        }

                        // 2. Render Image Attachment if matches image
                        message.fileAttachment?.let { file ->
                            if (file.endsWith(".png") || file.endsWith(".jpg") || file.contains("Logo")) {
                                Column(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .width(220.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onFileClicked(file) }
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                                ) {
                                    // Simulated Image Graphic
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .background(
                                                brush = Brush.linearGradient(
                                                    colors = listOf(Color(0xFF112233), Color(0xFF0F52BA))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                Icons.Default.Image,
                                                contentDescription = null,
                                                tint = EmeraldGreen,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                "Image Preview",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                file,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.width(130.dp)
                                            )
                                            Text("144 KB • PNG Asset", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                        }
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = null,
                                            tint = EmeraldGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                // Standard File Capsule
                                Row(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onFileClicked(file) }
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val icon = when {
                                        file.endsWith(".pdf") -> Icons.Default.PictureAsPdf
                                        file.endsWith(".zip") -> Icons.Default.FolderZip
                                        else -> Icons.Default.InsertDriveFile
                                    }
                                    Icon(icon, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(24.dp))
                                    Column {
                                        Text(file, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text("1.2 MB • Local Document", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }

                        // 3. Render Voice Playback Wave Player
                        message.voiceAttachment?.let { voice ->
                            val duration = if (message.voiceDuration > 0) message.voiceDuration else 12
                            var isPlaying by remember { mutableStateOf(false) }
                            var currentSecond by remember { mutableStateOf(0) }

                            LaunchedEffect(isPlaying) {
                                if (isPlaying) {
                                    while (currentSecond < duration) {
                                        delay(1000)
                                        currentSecond++
                                    }
                                    isPlaying = false
                                    currentSecond = 0
                                }
                            }

                            Card(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .width(260.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = { isPlaying = !isPlaying },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldGreen),
                                    ) {
                                        Icon(
                                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    
                                    Column(modifier = Modifier.weight(1f)) {
                                        // 15 Bar Waveform
                                        Row(
                                            modifier = Modifier.height(28.dp),
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val barHeights = listOf(8, 12, 18, 14, 8, 16, 24, 20, 14, 8, 12, 18, 12, 8, 6)
                                            barHeights.forEachIndexed { idx, ht ->
                                                val progressFraction = currentSecond.toFloat() / duration
                                                val barFraction = idx.toFloat() / barHeights.size
                                                val isPlayed = barFraction <= progressFraction
                                                
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(ht.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isPlayed) EmeraldGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = String.format("0:%02d / 0:%02d", currentSecond, duration),
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                            Text(
                                                text = "Voice memo",
                                                fontSize = 9.sp,
                                                color = EmeraldGreen,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick interaction reaction tags
            if (message.reactions.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    message.reactions.split(",").distinct().forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), RoundedCornerShape(100.dp))
                        ) {
                            Text(emoji, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (isUser) {
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text("U", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }

    // --- Elegant ChatGPT long press actions dialog ---
    if (showActionsDialog) {
        val emojis = listOf("👍", "❤️", "💡", "👏", "😂", "🔥")
        Dialog(onDismissRequest = { showActionsDialog = false }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Message Actions",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 4.dp),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Reactions Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        emojis.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier
                                    .clickable {
                                        chatViewModel.addReaction(message.id, emoji)
                                        showActionsDialog = false
                                    }
                                    .padding(4.dp)
                            )
                        }
                    }

                    // Options List
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(12.dp))
                                Text("Copy Content", color = MaterialTheme.colorScheme.onSurface)
                            }},
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Lyra Msg", message.content)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Copied content", Toast.LENGTH_SHORT).show()
                                showActionsDialog = false
                            }
                        )
                        if (isUser) {
                            DropdownMenuItem(
                                text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp), tint = EmeraldGreen)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Edit Message", color = EmeraldGreen)
                                }},
                                onClick = {
                                    isEditing = true
                                    showActionsDialog = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.Red)
                                Spacer(Modifier.width(12.dp))
                                Text("Delete Message", color = Color.Red)
                            }},
                            onClick = {
                                chatViewModel.deleteMessage(message.id)
                                showActionsDialog = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MarkdownContent(content: String) {
    // Basic Markdown block compiler:
    // Splitting code blocks ``` from text
    val parts = content.split("```")
    
    Column {
        parts.forEachIndexed { index, part ->
            if (index % 2 == 1) {
                // Code block syntax highlighter representation
                val lines = part.trim().split("\n")
                val language = lines.firstOrNull() ?: "code"
                val codeBody = if (lines.size > 1) lines.drop(1).joinToString("\n") else ""
                
                CodeHighlightCard(language, codeBody)
            } else {
                // Bold/Italic formatting parser
                if (part.isNotEmpty()) {
                    Text(
                        text = buildAnnotatedString {
                            var textState = part
                            val boldPattern = "\\*\\*(.*?)\\*\\*".toRegex()
                            var lastIndex = 0
                            
                            boldPattern.findAll(textState).forEach { match ->
                                append(textState.substring(lastIndex, match.range.first))
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = EmeraldGreen)) {
                                    append(match.groupValues[1])
                                }
                                lastIndex = match.range.last + 1
                            }
                            if (lastIndex < textState.length) {
                                append(textState.substring(lastIndex))
                            }
                        },
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 21.sp
                    )
                }
            }
        }
    }
}

@Composable
fun CodeHighlightCard(language: String, code: String) {
    val context = LocalContext.current
    var isCopied by remember { mutableStateOf(false) }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2000)
            isCopied = false
        }
    }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        border = BorderStroke(0.5.dp, Color(0xFF3F3F3F)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column {
            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2D2D2D))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.uppercase(Locale.getDefault()),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Lyra Code", code)
                        clipboard.setPrimaryClip(clip)
                        isCopied = true
                        Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copy Code",
                        size = 14.dp,
                        tint = if (isCopied) EmeraldGreen else Color.LightGray
                    )
                    Text(
                        text = if (isCopied) "Copied!" else "Copy",
                        fontSize = 11.sp,
                        color = if (isCopied) EmeraldGreen else Color.LightGray,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            // Code block
            Text(
                text = code,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = Color(0xFFD4D4D4),
                modifier = Modifier
                    .padding(12.dp)
                    .fillMaxWidth(),
                overflow = TextOverflow.Clip
            )
        }
    }
}

// ==========================================
//          3. GROUP WORKSPACE SCREEN
// ==========================================
@Composable
fun GroupWorkspaceScreen(groupViewModel: GroupViewModel) {
    val activeGroup by groupViewModel.activeGroup.collectAsState()
    
    if (activeGroup == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = EmeraldGreen)
        }
        return
    }

    var selectedTab by remember { mutableStateOf(0) } // 0: Chat, 1: Tasks, 2: Roadmaps, 3: Docs, 4: Members, 5: AI Memory
    val tabNames = listOf("Group Chat", "Tasks", "Roadmap", "Docs", "Team", "AI Memory")

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = EmeraldGreen,
            edgePadding = 16.dp
        ) {
            tabNames.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, fontWeight = FontWeight.Bold) }
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> GroupChatTab(groupViewModel)
                1 -> TasksTab(groupViewModel)
                2 -> RoadmapTab(groupViewModel)
                3 -> DocumentsTab(groupViewModel)
                4 -> TeamTab(groupViewModel)
                5 -> AiMemoryTab(groupViewModel)
            }
        }
    }
}

@Composable
fun GroupChatTab(groupViewModel: GroupViewModel) {
    val messages by groupViewModel.messages.collectAsState()
    val typingIndicator by groupViewModel.typingIndicator.collectAsState()
    val pinnedMessages by groupViewModel.pinnedMessages.collectAsState()
    
    val listState = rememberLazyListState()
    var textInput by remember { mutableStateOf("") }

    // Scroll to bottom
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned messages bar if any
        if (pinnedMessages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EmeraldGreen.copy(alpha = 0.1f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PushPin, contentDescription = "Pin", tint = EmeraldGreen, modifier = Modifier.size(14.dp))
                Text(
                    text = pinnedMessages.last().content.substringAfter("📌").trim(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Chat list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(8.dp)) }

            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.senderId == "user") Arrangement.End else Arrangement.Start
                ) {
                    GroupMessageBubble(msg, groupViewModel)
                }
            }

            // Typing Indicator
            typingIndicator?.let { indicator ->
                item {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = EmeraldGreen)
                        Text(indicator, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
            }
            
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        // Input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Collaborate here... tag @Lyra to trigger AI", fontSize = 14.sp) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("group_prompt_input"),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedBorderColor = EmeraldGreen,
                    unfocusedBorderColor = Color.Transparent
                )
            )

            IconButton(
                onClick = {
                    groupViewModel.sendGroupMessage(textInput)
                    textInput = ""
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(EmeraldGreen)
                    .testTag("group_send_button")
            ) {
                Icon(Icons.AutoMirrored.Default.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupMessageBubble(message: MessageEntity, groupViewModel: GroupViewModel) {
    val isUser = message.senderId == "user"
    var expandedMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (message.senderId == "lyra") EmeraldGreen else Color.LightGray),
                contentAlignment = Alignment.Center
            ) {
                Text(message.senderName.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
        }

        Column(
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Text(message.senderName, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                val format = SimpleDateFormat("HH:mm", Locale.getDefault())
                Text(format.format(Date(message.timestamp)), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isUser) EmeraldGreen.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant)
                    .combinedClickable(
                        onClick = { },
                        onLongClick = { expandedMenu = true }
                    )
                    .padding(12.dp)
            ) {
                MarkdownContent(message.content)
            }

            // Quick interactions Toolbar below message
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Heart reaction
                Text(
                    "❤️", 
                    modifier = Modifier.clickable { groupViewModel.addReaction(message, "❤️") }.padding(2.dp),
                    fontSize = 11.sp
                )
                // Like reaction
                Text(
                    "👍", 
                    modifier = Modifier.clickable { groupViewModel.addReaction(message, "👍") }.padding(2.dp),
                    fontSize = 11.sp
                )
                // Pin trigger
                IconButton(
                    onClick = { groupViewModel.togglePinMessage(message) },
                    modifier = Modifier.size(16.dp)
                ) {
                    Icon(
                        Icons.Default.PushPin, 
                        contentDescription = "Pin", 
                        tint = if (message.content.startsWith("📌")) EmeraldGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(10.dp)
                    )
                }

                if (message.reactions.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    message.reactions.split(",").forEach { react ->
                        Text(react, fontSize = 11.sp)
                    }
                }
            }
        }
        
        if (isUser) {
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text("U", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

// ==========================================
//          PROJECT TASKS DASHBOARD
// ==========================================
@Composable
fun TasksTab(groupViewModel: GroupViewModel) {
    val tasks by groupViewModel.tasks.collectAsState()
    var showCreateTaskDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tasks Checklist", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Button(
                onClick = { showCreateTaskDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Task", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (tasks.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No tasks assigned yet. Propose one or ask @Lyra to structure a roadmap!", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(tasks) { task ->
                    TaskCard(task, groupViewModel)
                }
            }
        }
    }

    if (showCreateTaskDialog) {
        var taskTitle by remember { mutableStateOf("") }
        var taskDesc by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateTaskDialog = false },
            title = { Text("Propose Project Task", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        label = { Text("Task Title") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = taskDesc,
                        onValueChange = { taskDesc = it },
                        label = { Text("Task Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (taskTitle.isNotBlank()) {
                            groupViewModel.createTask(taskTitle, taskDesc)
                            showCreateTaskDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateTaskDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun TaskCard(task: TaskEntity, groupViewModel: GroupViewModel) {
    val isCompleted = task.status == "Completed"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isCompleted) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(0.5.dp, if (isCompleted) Color.Transparent else MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Checkbox(
                checked = isCompleted,
                onCheckedChange = { checked ->
                    val newStatus = if (checked) "Completed" else "Pending"
                    groupViewModel.updateTaskStatus(task.id, newStatus)
                },
                colors = CheckboxDefaults.colors(checkedColor = EmeraldGreen)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    textDecoration = if (isCompleted) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    color = if (isCompleted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                )
                if (task.description.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = task.description,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                // Tag showing state
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            when (task.status) {
                                "Completed" -> EmeraldGreen.copy(alpha = 0.15f)
                                "In Progress" -> Color.Blue.copy(alpha = 0.15f)
                                else -> Color.Gray.copy(alpha = 0.15f)
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        task.status, 
                        fontSize = 10.sp, 
                        color = when (task.status) {
                            "Completed" -> EmeraldGreen
                            "In Progress" -> Color.Cyan
                            else -> Color.Gray
                        }
                    )
                }
            }

            IconButton(onClick = { groupViewModel.deleteTask(task.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red.copy(alpha = 0.6f))
            }
        }
    }
}

// ==========================================
//          PROJECT MILESTONES / ROADMAP
// ==========================================
@Composable
fun RoadmapTab(groupViewModel: GroupViewModel) {
    val roadmap by groupViewModel.roadmap.collectAsState()
    var showCreateRoadmapDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Quarterly Milestones", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Button(
                onClick = { showCreateRoadmapDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Milestone", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (roadmap.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No roadmap goals configured yet.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(roadmap) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.quarter, color = EmeraldGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                IconButton(onClick = { groupViewModel.deleteRoadmapItem(item.id) }, modifier = Modifier.size(18.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Delete", modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        }
                    }
                }
            }
        }
    }

    if (showCreateRoadmapDialog) {
        var quarter by remember { mutableStateOf("Q3 2026") }
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateRoadmapDialog = false },
            title = { Text("Propose Roadmap Goal", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = quarter,
                        onValueChange = { quarter = it },
                        label = { Text("Quarter") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            groupViewModel.createRoadmapItem(quarter, title, desc)
                            showCreateRoadmapDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRoadmapDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// ==========================================
//          PROJECT DOCUMENTS / WIKI
// ==========================================
@Composable
fun DocumentsTab(groupViewModel: GroupViewModel) {
    val docs by groupViewModel.documents.collectAsState()
    var showEditor by remember { mutableStateOf(false) }
    var activeDocId by remember { mutableStateOf<String?>(null) }
    
    var titleInput by remember { mutableStateOf("") }
    var contentInput by remember { mutableStateOf("") }

    if (showEditor) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showEditor = false }) {
                    Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = "Back")
                }
                Button(
                    onClick = {
                        groupViewModel.createOrUpdateDocument(activeDocId, titleInput, contentInput)
                        showEditor = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Text("Save Wiki")
                }
            }

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("Document Title") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = contentInput,
                onValueChange = { contentInput = it },
                label = { Text("Document Body (supports Markdown)") },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                maxLines = 100
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Project Documents", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Button(
                    onClick = {
                        activeDocId = null
                        titleInput = ""
                        contentInput = ""
                        showEditor = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Page", color = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (docs.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No project wikis compiled yet.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(docs) { doc ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeDocId = doc.id
                                    titleInput = doc.title
                                    contentInput = doc.content
                                    showEditor = true
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(doc.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    IconButton(onClick = { groupViewModel.deleteDocument(doc.id) }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(16.dp), tint = Color.Red.copy(alpha = 0.6f))
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = doc.content.take(120) + if (doc.content.length > 120) "..." else "",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
//          GROUP TEAM MEMBERS
// ==========================================
@Composable
fun TeamTab(groupViewModel: GroupViewModel) {
    val members by groupViewModel.members.collectAsState()
    var showInviteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Team Members", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Button(
                onClick = { showInviteDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Invite", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(members) { member ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (member.name.contains("AI")) EmeraldGreen else Color.Gray),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(member.name.take(1), color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(member.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(member.role, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        var inviteName by remember { mutableStateOf("") }
        var inviteRole by remember { mutableStateOf("Member") }

        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invite Team Member", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = inviteName,
                        onValueChange = { inviteName = it },
                        label = { Text("Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = inviteRole,
                        onValueChange = { inviteRole = it },
                        label = { Text("Role (e.g. Developer, Designer, Admin)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (inviteName.isNotBlank()) {
                            groupViewModel.insertMember(
                                MemberEntity(
                                    groupId = groupViewModel.activeGroup.value?.id ?: "",
                                    name = inviteName,
                                    role = inviteRole
                                )
                            )
                            showInviteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Text("Invite")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// ==========================================
//          SHARED AI COLLECTIVE MEMORY
// ==========================================
@Composable
fun AiMemoryTab(groupViewModel: GroupViewModel) {
    val aiMemory by groupViewModel.aiMemory.collectAsState()
    var memoryInput by remember { mutableStateOf("") }
    
    // Sync local input with flow when it updates
    LaunchedEffect(aiMemory) {
        memoryInput = aiMemory
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero / Introduction Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = EmeraldGreen.copy(alpha = 0.08f)),
            border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.25f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "AI Memory",
                        tint = EmeraldGreen,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Shared AI Collective Memory",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Lyra maintains a continuous long-term memory of this workspace. Everything written here is passed to Lyra as custom context during assistant reasoning, allowing you to establish continuous engineering guidelines, project plans, APIs, rules, or core specifications.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }

        // Memory text area
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WORKSPACE MEMORY CONTEXT",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = EmeraldGreen
                    )
                    
                    Text(
                        text = "${memoryInput.length} chars",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }

                OutlinedTextField(
                    value = memoryInput,
                    onValueChange = { memoryInput = it },
                    placeholder = {
                        Text(
                            "e.g.\n- Use modern Material 3 styling exclusively\n- Server port is configured at :5000\n- Primary database is PostgreSQL\n- Use robust constructor injection for ViewModels\n- Keep replies professional and technical.",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedLabelColor = EmeraldGreen
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = {
                        groupViewModel.updateAiMemory(memoryInput)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Save AI Memory",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Update Collective Memory",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

// ==========================================
//           4. SETTINGS PANEL
// ==========================================
@Composable
fun SettingsScreen(
    chatViewModel: ChatViewModel,
    isDarkTheme: Boolean,
    onThemeToggled: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var keyInput by remember { mutableStateOf(chatViewModel.getSavedOpenAiKey()) }
    var serverUrlInput by remember { mutableStateOf(com.example.data.NetworkService.currentServerUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("Lyra System Settings", fontWeight = FontWeight.Bold, fontSize = 20.sp)

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Backend Server URL Integration", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "Configure the targeted server address for real-time WebSockets and REST API collaboration.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = { Text("Server URL") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (serverUrlInput.isNotBlank()) {
                                com.example.data.NetworkService.updateServerUrl(context, serverUrlInput)
                                // Reconnect socket to new URL
                                com.example.data.NetworkService.disconnectSocket()
                                com.example.data.NetworkService.connectSocket()
                                Toast.makeText(context, "Server URL updated successfully!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save", color = Color.White)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Theme Preference", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Force Dark Mode (Recommended)")
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = onThemeToggled,
                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldGreen, checkedTrackColor = EmeraldGreen.copy(alpha = 0.5f))
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("OpenAI API Key Management", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "By default, if an OpenAI key is missing, Lyra automatically emulates GPT models using your pre-configured Google Gemini API key behind the scenes for an integrated working experience.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { 
                        keyInput = it
                        chatViewModel.saveOpenAiKey(it)
                    },
                    label = { Text("OpenAI API Key (Bearer)") },
                    placeholder = { Text("sk-proj-...") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // --- Mandatory Security Warning ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.Red.copy(alpha = 0.05f)),
            border = BorderStroke(1.dp, Color.Red.copy(alpha = 0.2f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = "Warning", tint = Color.Red)
                    Text("Security Notice", fontWeight = FontWeight.Bold, color = Color.Red)
                }
                Text(
                    text = "Security Warning: I have included your API keys in the generated APK file for this prototype. Please be aware that Android APKs can be easily decompiled, and these keys can be extracted by anyone who has access to the file. Do not share this APK file publicly or with unauthorized individuals to prevent potential misuse.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }
}

// ==========================================
//          5. WORKSPACE SEARCH SCREEN
// ==========================================
@Composable
fun SearchScreen(
    query: String,
    chatViewModel: ChatViewModel,
    groupViewModel: GroupViewModel,
    onOpenConv: (ConversationEntity) -> Unit,
    onOpenGroup: (GroupEntity) -> Unit
) {
    // Collect lists to cross reference
    val conversations by chatViewModel.conversations.collectAsState()
    val groups by groupViewModel.groups.collectAsState()

    val filteredChats = conversations.filter { it.title.contains(query, ignoreCase = true) }
    val filteredGroups = groups.filter { it.name.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Workspace Search Results for: \"$query\"", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldGreen)

        if (filteredChats.isEmpty() && filteredGroups.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No conversations or groups match your search query.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredChats.isNotEmpty()) {
                    item {
                        Text("Matched Chats", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    items(filteredChats) { conv ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenConv(conv) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Message, contentDescription = null, tint = EmeraldGreen)
                                Text(conv.title, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (filteredGroups.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Matched Collaboration Groups", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    items(filteredGroups) { group ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenGroup(group) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldGreen)
                                    Text(group.name, fontWeight = FontWeight.SemiBold)
                                }
                                if (group.description.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(group.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    chatViewModel: ChatViewModel,
    groupViewModel: GroupViewModel,
    onLogout: () -> Unit = {}
) {
    val conversations by chatViewModel.conversations.collectAsState()
    val groups by groupViewModel.groups.collectAsState()
    val selectedModel by chatViewModel.selectedModel.collectAsState()
    val context = LocalContext.current
    val authManager = remember { LocalAuthManager(context) }
    var apiKeyInput by remember { mutableStateOf(chatViewModel.getSavedOpenAiKey()) }

    val userEmail = remember { authManager.getActiveUserEmail() ?: "grindmindset111@gmail.com" }
    val userName = remember { authManager.getActiveUserName() ?: "Developer Workspace" }
    val firstChar = remember { userName.trim().take(1).uppercase() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Banner Header
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = EmeraldGreen.copy(alpha = 0.1f)),
                border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(EmeraldGreen, Color(0xFF0D5C46))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = firstChar,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = userName,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = EmeraldGreen),
                                shape = RoundedCornerShape(100.dp)
                            ) {
                                Text(
                                    text = "PRO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = userEmail,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Text(
                            text = "Member since July 2026",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }

        // Stats Section
        item {
            Text(
                "WORKSPACE STATISTICS",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = EmeraldGreen,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp)
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Chats Stat Card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            tint = EmeraldGreen,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${conversations.size}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Conversations",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }

                // Groups Stat Card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = null,
                            tint = EmeraldGreen,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${groups.size}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Active Groups",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }

        // Configuration Section
        item {
            Text(
                "AI INTEGRATION CONFIGURATION",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = EmeraldGreen,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp)
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Configure your personalized API services for Open AI integrations.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("OpenAI API Key (Optional)") },
                        placeholder = { Text("sk-proj-...") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGreen,
                            focusedLabelColor = EmeraldGreen
                        ),
                        singleLine = true
                    )

                    Button(
                        onClick = {
                            chatViewModel.saveOpenAiKey(apiKeyInput)
                            Toast.makeText(context, "API Key credentials securely stored!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = null,
                            size = 18.dp,
                            tint = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Save Key Credentials", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Membership Info Section
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = null,
                            tint = EmeraldGreen,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            "Lyra Premium Status",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                    Text(
                        "• Unlimited high-speed generation with Gemini 2.5 Flash\n" +
                        "• Advanced reasoning on-demand with Gemini 2.5 Pro\n" +
                        "• Full offline SQLite database backup enabled\n" +
                        "• Real-time multiphase milestone tracking active\n" +
                        "• Cross-group document generation active",
                        fontSize = 12.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // Logout and session clearing action
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        authManager.logout()
                        Toast.makeText(context, "Session logged out, JWT cleared.", Toast.LENGTH_SHORT).show()
                        onLogout()
                    },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ExitToApp,
                        contentDescription = "Logout",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Logout and Terminate Session",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
