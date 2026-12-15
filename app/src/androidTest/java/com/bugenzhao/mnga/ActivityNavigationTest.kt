package com.bugenzhao.mnga

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.bugenzhao.mnga.protos.datamodel.ForumId
import com.bugenzhao.mnga.protos.datamodel.Topic
import com.bugenzhao.mnga.protos.service.UpdateTopicProgressRequest
import com.bugenzhao.mnga.ui.nav.Navigator
import com.bugenzhao.mnga.ui.nav.Route
import com.bugenzhao.mnga.ui.nav.RouteCodec
import com.bugenzhao.mnga.ui.screens.topicdetails.CurrentViewingFloor
import com.bugenzhao.mnga.ui.screens.topicdetails.PersistTopicProgressOnPause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the production Activity stack, not synthetic NavHost progress callbacks. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34)
class ActivityNavigationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun systemBackPopsOneActivityAndToolbarBackReturnsToSameRoot() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var root: MainActivity
            scenario.onActivity {
                root = it
                navigator(it, Route.ForumList).push(Route.About)
            }
            val about = awaitResumed { it is ScreenActivity } as ScreenActivity
            instrumentation.runOnMainSync {
                assertEquals(root.taskId, about.taskId)
                assertFalse(about.onBackPressedDispatcher.hasEnabledCallbacks())
                navigator(about, Route.About).push(Route.BlockWords)
            }
            val words = awaitResumed { it is ScreenActivity && it !== about } as ScreenActivity
            instrumentation.runOnMainSync {
                assertFalse(words.onBackPressedDispatcher.hasEnabledCallbacks())
                words.onBackPressedDispatcher.onBackPressed()
            }
            assertSame(about, awaitResumed { it === about })
            instrumentation.runOnMainSync { navigator(about, Route.About).pop() }
            assertSame(root, awaitResumed { it === root })
            scenario.onActivity {
                assertFalse(it.isFinishing)
                assertFalse(it.onBackPressedDispatcher.hasEnabledCallbacks())
            }
        }
    }

    @Test
    fun routeSurvivesRecreationAndPopToRootClearsNestedActivities() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var root: MainActivity
            scenario.onActivity {
                root = it
                navigator(it, Route.ForumList).push(Route.About)
            }
            val about = awaitResumed { it is ScreenActivity } as ScreenActivity
            instrumentation.runOnMainSync { about.recreate() }
            val restored = awaitResumed { it is ScreenActivity && it !== about } as ScreenActivity
            instrumentation.runOnMainSync {
                assertFalse(restored.onBackPressedDispatcher.hasEnabledCallbacks())
                navigator(restored, Route.About).push(Route.BlockWords)
            }
            val words = awaitResumed { it is ScreenActivity && it !== restored } as ScreenActivity
            instrumentation.runOnMainSync { navigator(words, Route.BlockWords).popToRoot() }
            assertSame(root, awaitResumed { it === root })
            instrumentation.runOnMainSync {
                assertTrue(restored.isFinishing || restored.isDestroyed)
                assertTrue(words.isFinishing || words.isDestroyed)
            }
        }
    }

    @Test
    fun warmViewLinksKeepThePreviousScreenAndPopToTheOriginalRoot() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var root: MainActivity
            scenario.onActivity {
                root = it
                navigator(it, Route.ForumList).push(Route.About)
            }
            val about = awaitScreen(Route.About)
            val first = Route.TopicDetails("mnga_test_deep_link", fav = "42")
            openLink("mnga://topic/mnga_test_deep_link?fav=42")
            val linked = awaitScreen(first)
            instrumentation.runOnMainSync {
                assertEquals(root.taskId, linked.taskId)
                linked.onBackPressedDispatcher.onBackPressed()
            }
            assertSame(about, awaitResumed { it === about })

            val second = Route.UserProfile(userId = "mnga_test_user")
            openLink("mnga://user/mnga_test_user")
            val profile = awaitScreen(second)
            instrumentation.runOnMainSync { navigator(profile, second).popToRoot() }
            assertSame(root, awaitResumed { it === root })
            instrumentation.runOnMainSync {
                assertTrue(about.isFinishing || about.isDestroyed)
                assertTrue(profile.isFinishing || profile.isDestroyed)
            }
        }
    }

    @Test
    fun coldViewLinkCreatesAHomeAndIsNotReopenedAfterRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.finishAndRemoveTask() }
        }
        val route = Route.UserProfile(userId = "mnga_test_cold")
        openLink("mnga://user/mnga_test_cold")
        val linked = awaitScreen(route)
        instrumentation.runOnMainSync { linked.recreate() }
        val restored = awaitResumed {
            it is ScreenActivity && it !== linked && ScreenActivity.routeFrom(it.intent) == route
        } as ScreenActivity
        var linkedTask = -1
        instrumentation.runOnMainSync {
            linkedTask = restored.taskId
            restored.onBackPressedDispatcher.onBackPressed()
        }
        val root = awaitResumed { it.javaClass == MainActivity::class.java }
        try {
            instrumentation.runOnMainSync {
                assertEquals(linkedTask, root.taskId)
                assertTrue(root.isTaskRoot)
            }
            instrumentation.runOnMainSync { root.recreate() }
            val newRoot = awaitResumed { it.javaClass == MainActivity::class.java && it !== root }
            instrumentation.runOnMainSync {
                assertTrue(newRoot.isTaskRoot)
                newRoot.finishAndRemoveTask()
            }
        } finally {
            instrumentation.runOnMainSync { if (!root.isDestroyed) root.finishAndRemoveTask() }
        }
    }

    @Test
    fun progressIsSavedWithLatestFloorsWhenCoveredWithoutDisposingComposition() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val viewing = CurrentViewingFloor()
            val topic = mutableStateOf(Topic.getDefaultInstance()) // Post link before its topic resolves.
            val saved = mutableListOf<UpdateTopicProgressRequest>()
            var disposed = false
            lateinit var root: MainActivity
            scenario.onActivity {
                root = it
                it.setContent {
                    DisposableEffect(Unit) { onDispose { disposed = true } }
                    PersistTopicProgressOnPause(viewing, topic = { topic.value }, save = { saved.add(it) })
                }
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                topic.value = Topic.newBuilder().setId("12345").setHighestViewedFloor(10).build()
                viewing.appear(21)
                viewing.appear(24)
                navigator(it, Route.ForumList).push(Route.About)
            }
            val about = awaitScreen(Route.About)
            instrumentation.runOnMainSync {
                assertFalse(disposed)
                assertEquals(listOf(Triple("12345", 24, 21)), saved.map {
                    Triple(it.topicId, it.highestFloor, it.currentFloor)
                })
                about.finish()
            }
            awaitResumed { it === root }
            scenario.onActivity { navigator(it, Route.ForumList).push(Route.About) }
            val coveredAgain = awaitScreen(Route.About)
            instrumentation.runOnMainSync {
                assertEquals(2, saved.size)
                coveredAgain.finish()
            }
            awaitResumed { it === root }
            scenario.onActivity { viewing.disappear(21) }
            scenario.moveToState(Lifecycle.State.CREATED)
            instrumentation.runOnMainSync {
                assertEquals(listOf(21, 21, 24), saved.map { it.currentFloor })
            }
        }
    }

    @Test
    fun unviewedTopicDoesNotResetExistingReadingProgress() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val viewing = CurrentViewingFloor()
            val topic = Topic.newBuilder()
                .setId("12345")
                .setSubject(Topic.getDefaultInstance().subject)
                .setLastViewingFloor(47)
                .setHighestViewedFloor(50)
                .build()
            val saved = mutableListOf<UpdateTopicProgressRequest>()
            scenario.onActivity {
                it.setContent {
                    PersistTopicProgressOnPause(viewing, topic = { topic }, save = { saved.add(it) })
                }
            }
            instrumentation.waitForIdleSync()
            scenario.moveToState(Lifecycle.State.CREATED)
            instrumentation.runOnMainSync { assertTrue(saved.isEmpty()) }
        }
    }

    @Test
    fun copyingCurrentTopicLinkDoesNotUndoActivityBack() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var root: MainActivity
            scenario.onActivity { root = it }
            SystemClock.sleep(700)
            val generation = App.foregroundGeneration
            val route = Route.TopicDetails("12345")
            scenario.onActivity { navigator(it, Route.ForumList).push(route) }
            val topic = awaitResumed { it is ScreenActivity } as ScreenActivity
            instrumentation.runOnMainSync {
                val clipboard = topic.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("link", "mnga://topic/12345"))
                navigator(topic, route).pop()
            }
            awaitResumed { it === root }
            SystemClock.sleep(1000)
            instrumentation.runOnMainSync {
                assertEquals(generation, App.foregroundGeneration)
                assertTrue(
                    ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED).any { it === root },
                )
            }
        }
    }

    @Test
    fun internalActivityRoutesRoundTripAndRejectMalformedPayloads() {
        val routes = listOf(
            Route.About,
            Route.PersonalCenter,
            Route.Settings,
            Route.TopicList(
                ForumId.newBuilder().setFid("722").build(),
                categoryName = "中文 / % ? #",
            ),
            Route.TopicDetails("12345", postId = "42", startPage = 3),
            Route.UserProfile(userName = "中文 / % ? #"),
            Route.TopicSearch(),
            Route.ShortMessageDetails("123"),
        )
        routes.forEach { assertEquals(it, RouteCodec.decode(RouteCodec.encode(it))) }
        assertNull(RouteCodec.decode("unknown"))
        assertNull(RouteCodec.decode("topic-list"))
        assertNull(RouteCodec.decode("topic-list/%7B%7D"))
        assertNull(RouteCodec.decode("topic-details/not-json"))
    }

    private fun navigator(activity: MainActivity, route: Route) =
        Navigator(NavHostController(activity), listOf(route), activity)

    private fun openLink(url: String) {
        val context = instrumentation.targetContext
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun awaitScreen(route: Route): ScreenActivity = awaitResumed {
        it is ScreenActivity && ScreenActivity.routeFrom(it.intent) == route
    } as ScreenActivity

    private fun awaitResumed(predicate: (Activity) -> Boolean): Activity {
        val deadline = SystemClock.uptimeMillis() + 10_000
        do {
            var activity: Activity? = null
            instrumentation.runOnMainSync {
                activity = ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED).firstOrNull(predicate)
            }
            activity?.let {
                instrumentation.waitForIdleSync()
                return it
            }
            SystemClock.sleep(20)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Expected Activity did not resume")
    }
}
