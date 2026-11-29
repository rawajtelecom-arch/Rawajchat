package com.example.data.model

object AppOwnerConfig {
    const val OWNER_NAME = "سعد عبدالله محمد الحداد"
    const val ADMIN_HANDLE = "admin_rawaj"
    const val ADMIN_EMAIL = "agidevr@gmail.com"
    const val GOVERNORATE = "حضرموت"
    const val WHATSAPP_NUMBER = "770600046"

    fun isVerifiedAdmin(email: String?, emailVerified: Boolean): Boolean {
        return emailVerified && email?.trim().equals(ADMIN_EMAIL, ignoreCase = true)
    }
}
