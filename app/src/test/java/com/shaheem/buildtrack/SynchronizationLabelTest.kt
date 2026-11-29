package com.shaheem.buildtrack

import com.shaheem.buildtrack.domain.synchronizationLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class SynchronizationLabelTest {
    @Test fun committedMetadataDoesNotMeanConfirmedPhoto() {
        assertEquals("Metadata Synced / Photo Pending", synchronizationLabel("SYNC_FAILED", "SYNCED", "FAILED"))
        assertEquals("Metadata Synced / Photo Pending", synchronizationLabel("PENDING_SYNC", "SYNCED", "PENDING"))
        assertEquals("Fully Synced", synchronizationLabel("SYNCED", "SYNCED", "UPLOADED"))
    }
    @Test fun remoteReferenceDoesNotClaimVerifiedUpload() {
        assertEquals("Metadata Synced", synchronizationLabel("SYNCED", "SYNCED", "REMOTE"))
    }
    @Test fun pendingSyncingAndMetadataFailureAreDistinct() {
        assertEquals("Pending Sync", synchronizationLabel("PENDING_SYNC", "PENDING_SYNC", "PENDING"))
        assertEquals("Syncing", synchronizationLabel("SYNCING", "PENDING_SYNC", "PENDING"))
        assertEquals("Sync Failed", synchronizationLabel("SYNC_FAILED", "SYNC_FAILED", "WAITING_FOR_METADATA"))
    }
}
