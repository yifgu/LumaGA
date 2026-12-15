package com.bugenzhao.mnga.ui.nav

import com.bugenzhao.mnga.model.NavigationIdentifier

internal fun NavigationIdentifier.toRoute(): Route = when (this) {
    is NavigationIdentifier.TopicID -> Route.TopicDetails(topicId = tid, fav = fav)
    is NavigationIdentifier.PostID -> Route.TopicDetails(topicId = "", postId = pid)
    is NavigationIdentifier.ForumID -> Route.TopicList(forumId = id)
    is NavigationIdentifier.UserID -> Route.UserProfile(userId = uid)
    is NavigationIdentifier.UserNameID -> Route.UserProfile(userName = name)
}
