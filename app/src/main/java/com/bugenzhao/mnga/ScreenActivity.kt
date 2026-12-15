package com.bugenzhao.mnga

import android.content.Context
import android.content.Intent
import com.bugenzhao.mnga.ui.nav.Route
import com.bugenzhao.mnga.ui.nav.RouteCodec

/** A task-stack destination so Android, rather than Compose, animates system back. */
class ScreenActivity : MainActivity() {
    override fun initialRoute(): Route? = routeFrom(intent)

    companion object {
        private const val EXTRA_ROUTE = "com.bugenzhao.mnga.ROUTE"
        private const val EXTRA_FROM_DEEP_LINK = "com.bugenzhao.mnga.FROM_DEEP_LINK"

        fun intent(context: Context, route: Route, fromDeepLink: Boolean = false): Intent =
            Intent(context, ScreenActivity::class.java)
                .putExtra(EXTRA_ROUTE, RouteCodec.encode(route))
                .putExtra(EXTRA_FROM_DEEP_LINK, fromDeepLink)

        internal fun routeFrom(intent: Intent): Route? =
            intent.getStringExtra(EXTRA_ROUTE)?.let(RouteCodec::decode)

        internal fun isFromDeepLink(intent: Intent): Boolean =
            intent.getBooleanExtra(EXTRA_FROM_DEEP_LINK, false)
    }
}
