package com.ct106.placelog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.ct106.placelog.ui.NavGraph
import com.ct106.placelog.ui.theme.PlacelogTheme
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var dailyAnalyticsJob: kotlinx.coroutines.Job? = null

    override fun onResume() {
        super.onResume()
        dailyAnalyticsJob?.cancel()
        dailyAnalyticsJob = lifecycleScope.launch { DailyForegroundAnalytics.run(this@MainActivity) }
    }

    override fun onPause() {
        dailyAnalyticsJob?.cancel()
        dailyAnalyticsJob = null
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        var awaitingArtwork = savedInstanceState == null
        if (awaitingArtwork) {
            // Release pre-draw only after Compose has committed the artwork.
            splash.setKeepOnScreenCondition { awaitingArtwork }
            splash.setOnExitAnimationListener { screen ->
                screen.view.animate().alpha(0f).setDuration(180L)
                    .withEndAction { screen.remove() }.start()
            }
        }
        
        val app = (application as PlacelogApp)
        val prefs = app.preferences
        val db = app.database
        lifecycleScope.launch {
            com.ct106.placelog.data.db.DefaultDataSeeder.seedIfNeeded(db, prefs)
        }
        
        val deepLinkDate = intent.getLongExtra("date", -1L).let { if (it == -1L) null else it }
        val deepLinkFootprintID = intent.getStringExtra("footprintID")
        
        setContent {
            PlacelogTheme {
                Box(Modifier.fillMaxSize()) {
                    NavGraph(
                        initialDate = deepLinkDate,
                        initialFootprintID = deepLinkFootprintID
                    )
                    if (savedInstanceState == null) LaunchCityOverlay { awaitingArtwork = false }
                }
            }
        }
    }
}

private data class LaunchArtwork(val city: ImageBitmap?, val logo: ImageBitmap?)

@Composable
private fun LaunchCityOverlay(onReady: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val finished by remember { derivedStateOf { progress.value >= 2f } }
    if (finished) return

    val dark = isSystemInDarkTheme()
    val paper = colorResource(R.color.splash_background)
    val resources = LocalContext.current.resources
    val artwork by produceState<LaunchArtwork?>(null, dark) {
        value = withContext(Dispatchers.Default) {
            // A failed decode must never block the first frame.
            fun decode(id: Int) = runCatching {
                BitmapFactory.decodeResource(resources, id)?.asImageBitmap()
            }.getOrNull()
            LaunchArtwork(decode(R.drawable.launch_city), decode(R.drawable.launch_icon))
        }
    }
    val ready = artwork ?: return
    SideEffect { onReady() }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1180, delayMillis = 240, easing = CubicBezierEasing(0.38f, 0f, 0.25f, 1f)))
        progress.animateTo(2f, tween(900, easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)))
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = (2f - progress.value).coerceIn(0f, 1f) }
            .background(paper)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center
    ) {
        val diameter = minOf(156.dp, maxWidth, maxHeight)
        ready.city?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alpha = if (dark) 0.68f else 0.84f)
        }
        val destination = maxHeight * -0.185f
        ready.logo?.let {
            Image(it, null, Modifier.size(diameter).graphicsLayer {
                val lift = progress.value.coerceAtMost(1f)
                translationY = destination.toPx() * lift
                scaleX = 1f - 0.28f * lift
                scaleY = scaleX
            })
        }
    }
}
