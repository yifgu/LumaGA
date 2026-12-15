package com.bugenzhao.mnga

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import com.bugenzhao.mnga.model.NavigationIdentifier
import com.bugenzhao.mnga.storage.ColorSchemeMode
import com.bugenzhao.mnga.ui.nav.Route
import com.bugenzhao.mnga.ui.nav.RouteCodec
import com.bugenzhao.mnga.ui.nav.toRoute
import com.bugenzhao.mnga.ui.root.LumaGARoot
import com.bugenzhao.mnga.ui.theme.isDarkTheme
import com.bugenzhao.mnga.util.Constants

open class MainActivity : ComponentActivity() {
    private val pendingLinks = mutableStateListOf<Route>()
    private var skipClipboardOnResume = false

    protected open fun initialRoute(): Route? = Route.ForumList

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = initialRoute() ?: run {
            finish()
            return
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            skipClipboardOnResume = this is ScreenActivity && ScreenActivity.isFromDeepLink(intent)
            queueDeepLink(intent)
        } else {
            savedInstanceState.getStringArrayList(PENDING_LINKS)
                ?.mapNotNullTo(pendingLinks, RouteCodec::decode)
        }
        setContent {
            val prefs = App.prefs
            val colorScheme by prefs.colorSchemeRaw.flow.collectAsState()
            val dark = ColorSchemeMode.fromRaw(colorScheme).isDarkTheme(isSystemInDarkTheme())
            SideEffect {
                // Keep AndroidX's navigation-bar contrast scrims on older
                // Android and three-button navigation, but use the app theme.
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        0xe6ffffff.toInt(),
                        0x801b1b1b.toInt(),
                    ) { dark },
                )
            }
            val portrait by prefs.alwaysPortraitOnPhone.flow.collectAsState()
            androidx.compose.runtime.LaunchedEffect(portrait) {
                requestedOrientation =
                    if (portrait) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            LumaGARoot(
                initialRoute = route,
                navigationActivity = this,
                pendingLinks = pendingLinks,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        queueDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        if (skipClipboardOnResume) {
            App.clipboardGeneration = App.foregroundGeneration
            skipClipboardOnResume = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(PENDING_LINKS, ArrayList(pendingLinks.map(RouteCodec::encode)))
    }

    private fun queueDeepLink(intent: Intent) {
        val uri = intent.getStringExtra(EXTRA_LINK)?.let(Uri::parse) ?: return
        if (uri.scheme != Constants.MNGA.scheme) return
        NavigationIdentifier.parse(uri)?.toRoute()?.let(pendingLinks::add)
    }

    companion object {
        private const val EXTRA_LINK = "com.bugenzhao.mnga.DEEP_LINK"
        private const val PENDING_LINKS = "pendingDeepLinks"

        internal fun deepLinkIntent(context: Context, uri: Uri): Intent =
            Intent(Intent.ACTION_MAIN)
                .setClass(context, MainActivity::class.java)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_LINK, uri.toString())
    }
}
