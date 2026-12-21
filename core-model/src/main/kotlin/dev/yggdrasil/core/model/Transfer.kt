package dev.yggdrasil.core.model

/** One file sent to the Thor from another device. */
data class TransferFile(
    val id: Long,
    val name: String,
    val systemName: String,
    val received: Long,
    val total: Long,
    /** "uploading", "done" or "failed". */
    val status: String,
    /** Why it failed, empty otherwise. */
    val note: String = "",
)

/** What the Transfer screens show while the upload server runs. */
data class TransferState(
    val running: Boolean = false,
    val url: String = "",
    val pin: String = "",
    val files: List<TransferFile> = emptyList(),
    val message: String = "",
)
