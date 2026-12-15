package com.bugenzhao.mnga

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.bugenzhao.mnga.model.NavigationIdentifier
import com.bugenzhao.mnga.model.ToastModel
import com.bugenzhao.mnga.ui.nav.Route
import com.bugenzhao.mnga.ui.nav.toRoute
import com.bugenzhao.mnga.util.Constants

/** Dispatches VIEW intents without becoming part of the app's back stack. */
class DeepLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) dispatch(intent) else finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dispatch(intent)
    }

    private fun dispatch(intent: Intent) {
        try {
            val uri = intent.data
            if (intent.action != Intent.ACTION_VIEW || uri?.scheme != Constants.MNGA.scheme) {
                Log.w("DeepLinkActivity", "Ignoring unsupported deep-link intent")
                return
            }
            val destination = NavigationIdentifier.parse(uri)?.toRoute()
            if (destination == null) {
                Log.w("DeepLinkActivity", "Ignoring invalid deep-link destination")
                return
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                !openInExistingTask(destination)
            ) {
                // A cold task needs a home below the destination. On older
                // Android, home is also the only Activity in a warm task.
                startActivity(MainActivity.deepLinkIntent(this, uri))
            }
            ToastModel.showAuto(ToastModel.Message.OpenURL(uri.toString()))
        } finally {
            finish()
        }
    }

    private fun openInExistingTask(route: Route): Boolean {
        val roots = setOf(MainActivity::class.java.name, "$packageName.Launcher", "$packageName.LauncherNGA")
        val tasks = getSystemService(ActivityManager::class.java)?.appTasks.orEmpty()
        for (task in tasks) {
            try {
                val info = task.taskInfo ?: continue
                if (info.numActivities > 0 && info.baseActivity?.className in roots) {
                    // This addresses the OS task, not a process-local Activity
                    // reference. Covered or process-recreated screens stay below it.
                    task.startActivity(this, ScreenActivity.intent(this, route, fromDeepLink = true), null)
                    return true
                }
            } catch (error: IllegalArgumentException) {
                // The user removed this task between listing and opening it.
                Log.w("DeepLinkActivity", "App task disappeared while opening deep link", error)
            }
        }
        return false
    }
}
