package com.shaheem.buildtrack

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.rule.GrantPermissionRule
import com.shaheem.buildtrack.ui.CameraPanel
import com.shaheem.buildtrack.ui.theme.BuildTrackTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.util.concurrent.atomic.AtomicReference

class CameraDeviceTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val permission = GrantPermissionRule.grant(android.Manifest.permission.CAMERA)
    @Test fun cameraXCapturesRealJpegToPrivateStorage() {
        val captured = AtomicReference<String>()
        compose.setContent { BuildTrackTheme { CameraPanel("camera-device-test", false, onPhoto = { captured.set(it) }, onClose = {}) } }
        compose.waitUntil(30_000) { compose.onAllNodes(hasText("Capture Defect Photo") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Capture Defect Photo").performClick()
        compose.waitUntil(20_000) { captured.get() != null }
        val file = File(captured.get())
        try {
            assertTrue(file.isFile && file.length() > 0)
            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath,options)
            assertTrue(options.outWidth > 0 && options.outHeight > 0)
        } finally { file.delete() } // Only this test's capture is removed, never a user's evidence.
    }
}
