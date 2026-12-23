package com.example.data

data class ChatSession(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastMessagePreview: String = "",
    val messageCount: Int = 0
)

data class MemoryEntry(
    val id: Long = 0L,
    val category: String = CATEGORY_PERSONAL,
    val content: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val CATEGORY_PERSONAL = "Personal"
        const val CATEGORY_CONTACTS = "Contacts"
        const val CATEGORY_PREFERENCES = "Preferences"
        const val CATEGORY_ROUTINES = "Routines"
        const val CATEGORY_WORK = "Work"
        val ALL_CATEGORIES = listOf(
            CATEGORY_PERSONAL,
            CATEGORY_CONTACTS,
            CATEGORY_PREFERENCES,
            CATEGORY_ROUTINES,
            CATEGORY_WORK
        )
    }
}
