package com.bugenzhao.mnga.util

import com.bugenzhao.mnga.BuildConfig

/** App-wide constants, ported from `Utilities/Constants.swift`. */
object Constants {
    /**
     * The `mnga://` deep-link scheme, kept under its original name so links
     * stay interchangeable with the MNGA app. Do not rebrand these values.
     */
    object MNGA {
        const val scheme = "mnga"
        const val topicBase = "mnga://topic/"
        const val postBase = "mnga://post/"
        const val forumFBase = "mnga://forum/f/"
        const val forumSTBase = "mnga://forum/st/"
        const val userBase = "mnga://user/"
    }

    /** The build's GitHub release and update channel. */
    object GitHub {
        const val repo = BuildConfig.RELEASE_REPOSITORY
        const val repoUrl = "https://github.com/$repo"
        const val releasesUrl = "$repoUrl/releases"
        const val latestReleaseApi = "https://api.github.com/repos/$repo/releases/latest"
    }

    object Key {
        /** Persisted store name; renaming it would orphan existing data. */
        const val groupStore = "group.com.bugenzhao.MNGA"
        const val favoriteForums = "favoriteForums"
    }

    /** NGA page size, used by jump/page math. */
    const val postPerPage = 20
}
