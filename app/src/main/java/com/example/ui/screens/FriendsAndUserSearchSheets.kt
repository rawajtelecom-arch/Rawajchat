package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FriendEntry
import com.example.data.model.UiState
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserPresence
import com.example.ui.components.PresenceStatusChip
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.OnlineEmerald
import com.example.ui.viewmodel.UserSearchUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FriendsAndUserSearchBottomSheet(
    initialTab: Int = 0,
    searchQuery: String,
    searchState: UserSearchUiState,
    friendsState: UiState<List<FriendEntry>>,
    friendIds: Set<String>,
    blockedUserIds: Set<String>,
    presenceMap: Map<String, UserPresence>,
    isBusy: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClearSearch: () -> Unit,
    onAddFriend: (UserDirectoryEntry) -> Unit,
    onRemoveFriend: (friendUserId: String, friendHandle: String) -> Unit,
    onStartDirectChat: (UserDirectoryEntry) -> Unit,
    onInspectUser: (UserDirectoryEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val friendsCount = (friendsState as? UiState.Success)?.data?.size ?: 0

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("friends_and_search_sheet")
        ) {
            Text(
                text = stringResource(R.string.friends_and_search_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(12.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            Icons.Default.PersonSearch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("tab_user_search")
                ) {
                    Text(stringResource(R.string.user_search_tab_title), maxLines = 1)
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            Icons.Default.Group,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("tab_friends_list")
                ) {
                    Text(
                        text = if (friendsCount > 0) {
                            "${stringResource(R.string.friends_list_tab_title)} ($friendsCount)"
                        } else {
                            stringResource(R.string.friends_list_tab_title)
                        },
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (selectedTab == 0) {
                UserSearchTabContent(
                    searchQuery = searchQuery,
                    searchState = searchState,
                    friendIds = friendIds,
                    blockedUserIds = blockedUserIds,
                    presenceMap = presenceMap,
                    isBusy = isBusy,
                    onQueryChange = onQueryChange,
                    onSearchSubmit = onSearchSubmit,
                    onClearSearch = onClearSearch,
                    onAddFriend = onAddFriend,
                    onRemoveFriend = onRemoveFriend,
                    onStartDirectChat = onStartDirectChat,
                    onInspectUser = onInspectUser
                )
            } else {
                FriendsListTabContent(
                    friendsState = friendsState,
                    blockedUserIds = blockedUserIds,
                    presenceMap = presenceMap,
                    isBusy = isBusy,
                    onSwitchToSearch = { selectedTab = 0 },
                    onStartDirectChat = { friend -> onStartDirectChat(friend.toDirectoryEntry()) },
                    onRemoveFriend = onRemoveFriend,
                    onInspectUser = { friend -> onInspectUser(friend.toDirectoryEntry()) }
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun UserSearchTabContent(
    searchQuery: String,
    searchState: UserSearchUiState,
    friendIds: Set<String>,
    blockedUserIds: Set<String>,
    presenceMap: Map<String, UserPresence>,
    isBusy: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClearSearch: () -> Unit,
    onAddFriend: (UserDirectoryEntry) -> Unit,
    onRemoveFriend: (String, String) -> Unit,
    onStartDirectChat: (UserDirectoryEntry) -> Unit,
    onInspectUser: (UserDirectoryEntry) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.user_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = onClearSearch,
                            modifier = Modifier.testTag("clear_user_search_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .weight(1f)
                    .testTag("user_search_input")
            )
            Button(
                onClick = onSearchSubmit,
                enabled = searchQuery.isNotBlank() && searchState !is UserSearchUiState.Loading,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("execute_user_search_button")
            ) {
                Text(stringResource(R.string.user_search_action))
            }
        }

        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 420.dp)
        ) {
            when (searchState) {
                is UserSearchUiState.Idle -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonSearch,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.user_search_empty_prompt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is UserSearchUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                is UserSearchUiState.Error -> {
                    Text(
                        text = searchState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                is UserSearchUiState.Results -> {
                    if (searchState.items.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_search_empty_results")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.user_search_no_results),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_search_results_list")
                        ) {
                            items(searchState.items, key = { it.userId }) { entry ->
                                UserSearchResultCard(
                                    entry = entry,
                                    isFriend = entry.userId in friendIds,
                                    isBlocked = entry.userId in blockedUserIds,
                                    isOnline = presenceMap[entry.userId]?.online == true,
                                    isBusy = isBusy,
                                    onAddFriend = { onAddFriend(entry) },
                                    onRemoveFriend = { onRemoveFriend(entry.userId, entry.handle) },
                                    onStartDirectChat = { onStartDirectChat(entry) },
                                    onInspect = { onInspectUser(entry) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserSearchResultCard(
    entry: UserDirectoryEntry,
    isFriend: Boolean,
    isBlocked: Boolean,
    isOnline: Boolean,
    isBusy: Boolean,
    onAddFriend: () -> Unit,
    onRemoveFriend: () -> Unit,
    onStartDirectChat: () -> Unit,
    onInspect: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = MaterialTheme.shapes.large,
        onClick = onInspect,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_search_result_${entry.userId}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarBadge(
                    displayName = entry.displayName,
                    colorHex = entry.avatarColor,
                    size = 44.dp,
                    isOnline = isOnline
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entry.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isBlocked) {
                            StatusPill(
                                label = stringResource(R.string.blocked_status_pill),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        } else if (isFriend) {
                            StatusPill(
                                label = stringResource(R.string.friend_badge),
                                containerColor = OnlineEmerald.copy(alpha = 0.16f),
                                contentColor = OnlineEmerald
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "@${entry.handle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        PresenceStatusChip(isOnline = isOnline)
                    }
                    if (entry.email.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = entry.email,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (entry.bio.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = entry.bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isBlocked) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onStartDirectChat,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("start_chat_user_${entry.userId}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.start_new_chat_action), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = if (isFriend) onRemoveFriend else onAddFriend,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("toggle_friend_${entry.userId}")
                    ) {
                        Icon(
                            imageVector = if (isFriend) Icons.Default.Check else Icons.Default.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isFriend) R.string.friend_badge else R.string.add_friend_action
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendsListTabContent(
    friendsState: UiState<List<FriendEntry>>,
    blockedUserIds: Set<String>,
    presenceMap: Map<String, UserPresence>,
    isBusy: Boolean,
    onSwitchToSearch: () -> Unit,
    onStartDirectChat: (FriendEntry) -> Unit,
    onRemoveFriend: (String, String) -> Unit,
    onInspectUser: (FriendEntry) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp, max = 420.dp)
    ) {
        when (friendsState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Text(
                    text = friendsState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }

            is UiState.Success -> {
                val visibleFriends = friendsState.data.filterNot { it.friendUserId in blockedUserIds }
                if (visibleFriends.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("friends_empty_state")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.friends_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.friends_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onSwitchToSearch,
                                modifier = Modifier.testTag("friends_empty_search_button")
                            ) {
                                Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.user_search_tab_title))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("friends_list")
                    ) {
                        items(visibleFriends, key = { it.friendUserId }) { friend ->
                            val isOnline = presenceMap[friend.friendUserId]?.online == true
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                shape = MaterialTheme.shapes.large,
                                onClick = { onInspectUser(friend) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("friend_row_${friend.friendUserId}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    UserAvatarBadge(
                                        displayName = friend.friendDisplayName,
                                        colorHex = friend.friendAvatarColor,
                                        size = 44.dp,
                                        isOnline = isOnline
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = friend.friendDisplayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "@${friend.friendHandle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            PresenceStatusChip(isOnline = isOnline)
                                        }
                                        if (friend.friendEmail.isNotBlank()) {
                                            Text(
                                                text = friend.friendEmail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Button(
                                        onClick = { onStartDirectChat(friend) },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("start_chat_friend_${friend.friendUserId}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Chat,
                                            contentDescription = stringResource(R.string.start_new_chat_action),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("دردشة", maxLines = 1)
                                    }
                                    IconButton(
                                        onClick = { onRemoveFriend(friend.friendUserId, friend.friendHandle) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("remove_friend_${friend.friendUserId}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonRemove,
                                            contentDescription = stringResource(R.string.remove_friend_action),
                                            tint = MaterialTheme.colorScheme.error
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

@Composable
internal fun FriendsProfileSectionCard(
    friendsState: UiState<List<FriendEntry>>,
    blockedUserIds: Set<String>,
    presenceMap: Map<String, UserPresence>,
    onOpenSearchUsers: () -> Unit,
    onOpenFriendsList: () -> Unit,
    onStartDirectChat: (FriendEntry) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.testTag("friends_profile_card")
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    val count = (friendsState as? UiState.Success)?.data
                        ?.count { it.friendUserId !in blockedUserIds } ?: 0
                    Text(
                        text = if (count > 0) {
                            "${stringResource(R.string.friends_list_tab_title)} ($count)"
                        } else {
                            stringResource(R.string.friends_list_tab_title)
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                TextButton(
                    onClick = onOpenSearchUsers,
                    modifier = Modifier.testTag("open_friends_search_from_profile_button")
                ) {
                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("بحث / إدارة")
                }
            }

            Spacer(Modifier.height(10.dp))
            when (friendsState) {
                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                is UiState.Error -> Text(
                    text = friendsState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                is UiState.Success -> {
                    val visibleFriends = friendsState.data.filterNot { it.friendUserId in blockedUserIds }
                    if (visibleFriends.isEmpty()) {
                        Text(
                            text = stringResource(R.string.friends_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        visibleFriends.take(4).forEachIndexed { idx, friend ->
                            val isOnline = presenceMap[friend.friendUserId]?.online == true
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenFriendsList)
                                    .padding(vertical = 4.dp)
                            ) {
                                UserAvatarBadge(
                                    displayName = friend.friendDisplayName,
                                    colorHex = friend.friendAvatarColor,
                                    size = 38.dp,
                                    isOnline = isOnline
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = friend.friendDisplayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${friend.friendHandle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(
                                    onClick = { onStartDirectChat(friend) },
                                    modifier = Modifier.testTag("profile_friend_chat_${friend.friendUserId}")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("محادثة")
                                }
                            }
                            if (idx < visibleFriends.take(4).lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            }
                        }
                        if (visibleFriends.size > 4) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = onOpenFriendsList,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("عرض جميع الأصدقاء (${visibleFriends.size})")
                            }
                        }
                    }
                }
            }
        }
    }
}
