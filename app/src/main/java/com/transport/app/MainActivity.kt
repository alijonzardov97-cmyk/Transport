package com.transport.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.transport.app.ui.AppNav
import com.transport.app.ui.TransportTheme

/** AppCompatActivity нужен для переключения языка (ru/tg) через AppCompatDelegate.setApplicationLocales. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as App).repository
        setContent { TransportTheme { AppNav(repo) } }
    }
}
