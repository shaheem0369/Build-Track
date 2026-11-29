package com.shaheem.buildtrack.domain

fun evidenceStatusLabel(status: String): String = when (status) {
    "PENDING" -> "Saved on device"
    "UPLOADING" -> "Uploading"
    "UPLOADED" -> "Uploaded"
    "FAILED" -> "Photo sync failed • saved on device"
    "WAITING_FOR_METADATA" -> "Waiting for report sync"
    "NOT_REQUIRED" -> "Not required"
    "LEGACY" -> "Previous storage"
    "REMOTE" -> "Cloud availability checked when viewed"
    else -> "Saved on device"
}

fun synchronizationLabel(sync: String, metadata: String, evidence: String): String = when {
    sync == "SYNCING" -> "Syncing"
    metadata == "SYNCED" && evidence == "UPLOADED" -> "Fully Synced"
    metadata == "SYNCED" && evidence !in listOf("NOT_REQUIRED", "REMOTE", "LEGACY") -> "Metadata Synced / Photo Pending"
    sync == "SYNC_FAILED" -> "Sync Failed"
    sync == "SYNCED" && evidence == "NOT_REQUIRED" -> "Fully Synced"
    sync == "SYNCED" -> "Metadata Synced"
    else -> "Pending Sync"
}
