package com.one.app.ui.summary

import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.one.app.R
import com.one.app.domain.activity.ActivityRoute
import com.one.app.domain.activity.RouteCoordinate
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/**
 * Componente desacoplado de exibição do percurso.
 * - Online: renderiza OpenStreetMap gratuito via osmdroid com polilinhas por segmento.
 * - Offline: renderiza o traçado vetorial local salvo no Room sem depender de internet.
 * - 0 pontos: exibe estado vazio informativo.
 */
@Composable
fun RouteMapView(
    route: ActivityRoute,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    onExpandClick: (() -> Unit)? = null,
) {
    if (route.isEmpty) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(16.dp)
                .testTag(ActivitySummaryTestTags.MAP_EMPTY_STATE),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.activity_map_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            if (isOnline) {
                OsmRouteMap(
                    route = route,
                    interactive = onExpandClick == null,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                OfflineVectorRouteCanvas(
                    route = route,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (onExpandClick != null) {
                // Sobreposicao clicavel garante que tocar em qualquer ponto do preview abra o mapa em tela cheia
                // sem conflito com gestos internos do MapView ou rolagem vertical do resumo.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onExpandClick)
                        .testTag(ActivitySummaryTestTags.MAP_EXPAND_BUTTON),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.activity_map_expand_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (route.isSinglePoint) {
            Text(
                text = stringResource(R.string.activity_map_single_point),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ActivitySummaryTestTags.MAP_SINGLE_POINT_LABEL),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenRouteMapDialog(
    route: ActivityRoute,
    isOnline: Boolean,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ActivitySummaryTestTags.MAP_FULLSCREEN_DIALOG),
            topBar = {
                TopAppBar(
                    title = {
                        Text(text = stringResource(R.string.activity_map_fullscreen_title))
                    },
                    actions = {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag(ActivitySummaryTestTags.MAP_FULLSCREEN_CLOSE),
                        ) {
                            Text(text = stringResource(R.string.activity_map_fullscreen_close))
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isOnline) {
                    OsmRouteMap(
                        route = route,
                        interactive = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    OfflineVectorRouteCanvas(
                        route = route,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun OsmRouteMap(
    route: ActivityRoute,
    interactive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val startLabel = stringResource(R.string.activity_map_marker_start)
    val endLabel = stringResource(R.string.activity_map_marker_end)

    val mapView = remember(context, interactive) {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(interactive)
            isClickable = interactive
            isFocusable = interactive
            if (!interactive) {
                setOnTouchListener { _, _ -> true }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    Box(modifier = modifier.testTag(ActivitySummaryTestTags.MAP_ONLINE_VIEW)) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                view.overlays.clear()

                route.segments.forEach { segment ->
                    if (segment.points.size >= 2) {
                        val polyline = Polyline(view).apply {
                            setPoints(segment.points.map { GeoPoint(it.latitude, it.longitude) })
                            outlinePaint.color = AndroidColor.rgb(33, 150, 243)
                            outlinePaint.strokeWidth = 10f
                        }
                        view.overlays.add(polyline)
                    }
                }

                route.startPoint?.let { start ->
                    val startMarker = Marker(view).apply {
                        position = GeoPoint(start.latitude, start.longitude)
                        title = startLabel
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    view.overlays.add(startMarker)
                }

                val endPoint = route.endPoint
                if (endPoint != null && endPoint != route.startPoint) {
                    val endMarker = Marker(view).apply {
                        position = GeoPoint(endPoint.latitude, endPoint.longitude)
                        title = endLabel
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    view.overlays.add(endMarker)
                }

                val bounds = route.bounds
                view.post {
                    if (bounds != null &&
                        (bounds.maxLatitude > bounds.minLatitude || bounds.maxLongitude > bounds.minLongitude)
                    ) {
                        val boundingBox = BoundingBox(
                            bounds.maxLatitude,
                            bounds.maxLongitude,
                            bounds.minLatitude,
                            bounds.minLongitude,
                        ).increaseByScale(1.3f)
                        view.zoomToBoundingBox(boundingBox, false)
                    } else if (route.startPoint != null) {
                        view.controller.setZoom(16.0)
                        view.controller.setCenter(
                            GeoPoint(route.startPoint.latitude, route.startPoint.longitude),
                        )
                    }
                    view.invalidate()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
        ) {
            Text(
                text = stringResource(R.string.activity_map_attribution),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun OfflineVectorRouteCanvas(
    route: ActivityRoute,
    modifier: Modifier = Modifier,
) {
    val routeColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val startColor = Color(0xFF2E7D32)
    val endColor = MaterialTheme.colorScheme.error

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag(ActivitySummaryTestTags.MAP_OFFLINE_CANVAS),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
        ) {
            val gridSteps = 4
            for (i in 1 until gridSteps) {
                val x = size.width * (i.toFloat() / gridSteps)
                val y = size.height * (i.toFloat() / gridSteps)
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }

            val bounds = route.bounds ?: return@Canvas
            val latSpan = (bounds.maxLatitude - bounds.minLatitude).takeIf { it > 1e-7 } ?: 1.0
            val lonSpan = (bounds.maxLongitude - bounds.minLongitude).takeIf { it > 1e-7 } ?: 1.0

            fun project(coord: RouteCoordinate): Offset {
                val normX = if (bounds.maxLongitude > bounds.minLongitude) {
                    ((coord.longitude - bounds.minLongitude) / lonSpan).toFloat()
                } else {
                    0.5f
                }
                val normY = if (bounds.maxLatitude > bounds.minLatitude) {
                    (1.0 - (coord.latitude - bounds.minLatitude) / latSpan).toFloat()
                } else {
                    0.5f
                }
                return Offset(
                    x = normX * size.width,
                    y = normY * size.height,
                )
            }

            route.segments.forEach { segment ->
                if (segment.points.size >= 2) {
                    val path = Path()
                    segment.points.forEachIndexed { index, coord ->
                        val pt = project(coord)
                        if (index == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    drawPath(
                        path = path,
                        color = routeColor,
                        style = Stroke(
                            width = 8f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            route.startPoint?.let { start ->
                drawCircle(color = startColor, radius = 12f, center = project(start))
            }
            val endPoint = route.endPoint
            if (endPoint != null && endPoint != route.startPoint) {
                drawCircle(color = endColor, radius = 12f, center = project(endPoint))
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .testTag(ActivitySummaryTestTags.MAP_OFFLINE_BADGE),
        ) {
            Text(
                text = stringResource(R.string.activity_map_offline_badge),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

private fun configureOsmdroid(context: Context) {
    val appContext = context.applicationContext
    val config = Configuration.getInstance()
    config.userAgentValue = appContext.packageName
    val baseDir = File(appContext.cacheDir, "osmdroid").apply { mkdirs() }
    val tileDir = File(baseDir, "tiles").apply { mkdirs() }
    config.osmdroidBasePath = baseDir
    config.osmdroidTileCache = tileDir
}

fun isNetworkAvailable(context: Context): Boolean {
    val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
