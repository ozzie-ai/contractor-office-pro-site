package com.derekflores.contractorofficepro

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.derekflores.contractorofficepro.ui.AppRoot

/** AppCompatActivity so the app language (English/Español) can switch instantly. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AppRoot((application as App).session) }
    }
}
