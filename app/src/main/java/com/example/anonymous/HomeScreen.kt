package com.example.anonymous

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.anonymous.community.CommunityInvite
import com.example.anonymous.community.createCommunity
import com.example.anonymous.community.joinCommunity
import com.example.anonymous.network.model.Community
import com.example.anonymous.network.model.Contact
import com.example.anonymous.repository.CommunityRepository
import com.example.anonymous.repository.ContactRepository
import com.example.anonymous.ui.components.EmptyState
import com.example.anonymous.ui.components.Monogram
import com.example.anonymous.ui.components.Pill
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    isCommunity: Boolean = false,
    onOpenChat: (Contact) -> Unit,
    onOpenCommunity: (Community) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val contactRepository = remember { ContactRepository(context) }
    val communityRepository = remember { CommunityRepository.getInstance(context) }

    val contacts by contactRepository.getContactsFlow().collectAsState(initial = emptyList())
    val communities by communityRepository.getCommunitiesFlow()
        .collectAsState(initial = emptyList())

    var showNewContactDialog by remember { mutableStateOf(false) }
    var showCreateCommunityDialog by remember { mutableStateOf(false) }
    var showJoinCommunityDialog by remember { mutableStateOf(false) }
    var showCommunityMenu by remember { mutableStateOf(false) }

    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var currentContact by remember { mutableStateOf<Contact?>(null) }
    var tempName by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            Box {
                FloatingActionButton(
                    onClick = {
                        if (isCommunity) showCommunityMenu = true
                        else showNewContactDialog = true
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.surface
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add")
                }
                DropdownMenu(
                    expanded = showCommunityMenu,
                    onDismissRequest = { showCommunityMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Create Community") },
                        onClick = { showCommunityMenu = false; showCreateCommunityDialog = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Join via Invite") },
                        onClick = { showCommunityMenu = false; showJoinCommunityDialog = true }
                    )
                }
            }
        }
    ) { _ ->
        if (isCommunity) {
            CommunityList(communities = communities, onOpenCommunity = onOpenCommunity)
        } else {
            ContactList(
                contacts = contacts,
                onOpenChat = onOpenChat,
                onEditClick = { contact ->
                    currentContact = contact
                    tempName = contact.name
                    showEditDialog = true
                },
                onDeleteClick = { contact ->
                    currentContact = contact
                    showDeleteDialog = true
                },
                onReportClick = { contact ->
                    currentContact = contact
                    showReportDialog = true
                }
            )
        }
    }

    if (showNewContactDialog) {
        NewContactDialog(
            onDismiss = { showNewContactDialog = false },
            onContactAdded = { /* Already handled by flow */ }
        )
    }

    if (showCreateCommunityDialog) {
        CreateCommunityDialog(
            onDismiss = { showCreateCommunityDialog = false },
            onCreate = { name ->
                showCreateCommunityDialog = false
                coroutineScope.launch {
                    val result = createCommunity(context, name)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Community created!", Toast.LENGTH_SHORT).show()
                        onOpenCommunity(result.getOrThrow())
                    } else {
                        Toast.makeText(
                            context,
                            "Failed: ${result.exceptionOrNull()?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (showJoinCommunityDialog) {
        JoinCommunityDialog(
            onDismiss = { showJoinCommunityDialog = false },
            onJoin = { invite ->
                showJoinCommunityDialog = false
                coroutineScope.launch {
                    val parsed = CommunityInvite.parseInviteUri(invite)
                    if (parsed == null) {
                        Toast.makeText(context, "Invalid invite", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val myB32 = contactRepository.getMyIdentity()?.b32Address ?: ""
                    val myName = if (myB32.isNotEmpty()) myB32.take(12) else "Unknown"

                    val result = joinCommunity(
                        context = context,
                        invite = parsed,
                        myB32 = myB32,
                        myName = myName,
                        onMessage = { }
                    )
                    if (result.isSuccess) {
                        val (community, tempClient) = result.getOrThrow()
                        tempClient.disconnect()
                        Toast.makeText(context, "Joined ${community.name}!", Toast.LENGTH_SHORT)
                            .show()
                        onOpenCommunity(community)
                    } else {
                        Toast.makeText(
                            context,
                            "Join failed: ${result.exceptionOrNull()?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (showEditDialog && currentContact != null) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Contact") },
            text = {
                TextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    label = { Text("Contact Name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            contactRepository.updateContact(
                                currentContact!!.copy(name = tempName)
                            )
                        }
                        showEditDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteDialog && currentContact != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Contact") },
            text = { Text("Are you sure you want to delete ${currentContact?.name}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            contactRepository.deleteContact(currentContact!!.b32Address)
                        }
                        showDeleteDialog = false
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReportDialog && currentContact != null) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Contact") },
            text = { Text("Are you sure you want to report ${currentContact?.name}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Handle report logic
                        showReportDialog = false
                    }
                ) {
                    Text("Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CreateCommunityDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String) -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Community") },
        text = {
            Column {
                Text(
                    "Choose a name for your community. You will be the host.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Community Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun JoinCommunityDialog(
    onDismiss: () -> Unit,
    onJoin: (invite: String) -> Unit
) {
    var link by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join Community") },
        text = {
            Column {
                Text("Paste an invite link:", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it.trim() },
                    label = { Text("Invite link") },
                    placeholder = { Text("anonymous-community://...") },
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onJoin(link) },
                enabled = link.startsWith("anonymous-community://")
            ) { Text("Join") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CommunityList(
    communities: List<Community>,
    onOpenCommunity: (Community) -> Unit
) {
    if (communities.isEmpty()) {
        EmptyState(
            icon = Icons.Default.Groups,
            title = "No communities yet",
            message = "Tap + to create one or join via an invite.",
            modifier = Modifier.padding(96.dp)
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(communities, key = { it.b32Address }) { community ->
            CommunityCard(community = community, onClick = { onOpenCommunity(community) })
        }
    }
}

@Composable
private fun CommunityCard(
    community: Community,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = community.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = shortAddress(community.b32Address),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (community.isCreator) {
            Pill(text = "Host", emphasised = true)
        }
    }
}

@Composable
private fun ContactList(
    contacts: List<Contact>,
    onOpenChat: (Contact) -> Unit,
    onEditClick: (Contact) -> Unit,
    onDeleteClick: (Contact) -> Unit,
    onReportClick: (Contact) -> Unit
) {
    if (contacts.isEmpty()) {
        EmptyState(
            icon = Icons.Default.PersonAdd,
            title = "No contact yet",
            message = "Tap + to add your friends.",
            modifier = Modifier.padding(bottom = 96.dp)
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(contacts, key = { it.b32Address }) { contact ->
            ContactRow(
                contact = contact,
                onClick = { onOpenChat(contact) },
                onEdit = { onEditClick(contact) },
                onDelete = { onDeleteClick(contact) },
                onReport = { onReportClick(contact) }
            )
        }
    }
}

@Composable
private fun ContactRow(
    contact: Contact,
    onClick: () -> Unit,
    onEdit: (Contact) -> Unit,
    onDelete: (Contact) -> Unit,
    onReport: (Contact) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Monogram(name = contact.name)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = contact.lastMessage ?: "No messages yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box {
            var expanded by remember { mutableStateOf(false) }
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Options for ${contact.name}")
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Edit Name") },
                    onClick = {
                        onEdit(contact)
                        expanded = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete Contact") },
                    onClick = {
                        onDelete(contact)
                        expanded = false
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            "Report",
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        onReport(contact)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun shortAddress(address: String): String = if (address.length <= 16) address else address.take(8) + "..." + address.takeLast(6)