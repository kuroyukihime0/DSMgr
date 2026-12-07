package com.iky.dsmgr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.iky.dsmgr.core.data.AndroidFilePickerBridge
import com.iky.dsmgr.core.security.AndroidSecurityContext

class MainActivity : ComponentActivity() {
    private var filePickerLauncher: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidSecurityContext.init(this)
        initDsmgrKoin()
        val openDocumentLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            AndroidFilePickerBridge.onDocumentPicked(uri)
        }
        val launcher: () -> Unit = { openDocumentLauncher.launch(arrayOf("*/*")) }
        filePickerLauncher = launcher
        AndroidFilePickerBridge.registerLauncher(launcher)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DsmgrApp()
        }
    }

    override fun onDestroy() {
        filePickerLauncher?.let { AndroidFilePickerBridge.unregisterLauncher(it) }
        filePickerLauncher = null
        super.onDestroy()
    }
}
