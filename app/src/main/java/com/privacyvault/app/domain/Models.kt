package com.privacyvault.app.domain

data class VaultItem(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val isVideo: Boolean,
    val hasThumb: Boolean,
    val addedAt: Long,
    val category: Int,
    val favorite: Boolean = false
)

data class Note(
    val id: Long,
    val title: String,
    val body: String,
    val color: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val position: Long = 0L
)

data class PrivateContact(
    val id: Long,
    val name: String,
    val phone: String,
    val email: String = "",
    val favorite: Boolean = false
)

data class IntruderLog(
    val id: String,
    val takenAt: Long
)

object BinKind {
    const val FILE = 0
    const val NOTE = 1
    const val CONTACT = 2
}

data class BinEntry(
    val kind: Int,
    val key: String,
    val title: String,
    val subtitle: String,
    val deletedAt: Long
)

object Category {
    const val MEDIA = 0
    const val DOCS = 1
}

data class LinkItem(
    val id: Long,
    val type: Int,
    val title: String,
    val value: String,
    val note: String,
    val createdAt: Long
)

object LinkType {
    const val URL = 0
    const val UPI = 1
    const val PHONE = 2
    const val EMAIL = 3
    const val TEXT = 4
}
