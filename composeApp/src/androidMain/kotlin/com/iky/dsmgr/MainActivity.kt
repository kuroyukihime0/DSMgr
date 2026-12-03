package com.iky.dsmgr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.iky.dsmgr.core.security.AndroidSecurityContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidSecurityContext.init(this)
        initDsmgrKoin()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DsmgrApp()
        }
    }
}
