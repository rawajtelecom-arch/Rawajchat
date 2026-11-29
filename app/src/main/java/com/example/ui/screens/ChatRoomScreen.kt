package com.example.ui.screens

import androidx.compose.runtime.Composable
import com.example.data.model.UserAccount
import com.example.ui.viewmodel.ChatRoomViewModel

@Composable
fun ChatRoomScreen(
    currentUserId: String,
    currentAccount: UserAccount,
    isAdmin: Boolean = false,
    viewModel: ChatRoomViewModel,
    onNavigateBack: () -> Unit
) {
    ChatScreen(
        currentUserId = currentUserId,
        currentAccount = currentAccount,
        isAdmin = isAdmin,
        viewModel = viewModel,
        onNavigateBack = onNavigateBack
    )
}
