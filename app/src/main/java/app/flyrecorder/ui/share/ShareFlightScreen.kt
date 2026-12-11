package app.flyrecorder.ui.share

import android.graphics.Bitmap
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.timeSkeleton
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.components.PrimaryButton
import app.flyrecorder.ui.components.TonalButton
import app.flyrecorder.ui.detail.FlightDetailViewModel
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Flight detail → Share: a preview of the card, then share it as a picture or save it. */
@Composable
fun ShareFlightScreen(id: Long, onBack: () -> Unit, viewModel: FlightDetailViewModel = viewModel(factory = FlightDetailViewModel.factory(id))) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val clock = LocalPrefs.current.clock
    // Fixed when the screen opens: the picture says when it was made.
    val sharedAt = remember(clock) {
        val locale = Locale.getDefault()
        ZonedDateTime.now().format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM" + clock.timeSkeleton()), locale))
    }
    val flight = state.flight
    val fileName = flight?.let { "flyRecorder-${it.flightCode}-${it.fromIata}-${it.toIata}" } ?: "flyRecorder"

    fun withPicture(block: suspend (Bitmap) -> Unit) {
        scope.launch { block(layer.capture()) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().windowInsetsPadding(WindowInsets.navigationBars)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = c.surfaceContainerHigh, contentColor = c.onSurfaceVariant),
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back)) }
            Text(stringResource(R.string.share_title), style = MaterialTheme.typography.titleLarge, color = c.onSurface)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (flight != null) {
                // The picture includes a margin of background colour: rounded corners on a
                // transparent PNG turn black in apps that convert pictures to JPEG.
                Box(
                    Modifier
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                        .background(c.surface)
                        .padding(12.dp),
                ) { ShareCard(flight, sharedAt) }
                Text(
                    stringResource(R.string.share_privacy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(
                text = stringResource(R.string.share_image),
                icon = Icons.Rounded.Share,
                enabled = flight != null,
                onClick = {
                    withPicture { bmp -> context.startActivity(ShareImage.shareIntent(ShareImage.cacheUri(context, bmp, fileName))) }
                },
            )
            TonalButton(
                text = stringResource(R.string.share_save),
                icon = Icons.Rounded.Download,
                enabled = flight != null,
                onClick = {
                    withPicture { bmp ->
                        val ok = ShareImage.saveToPhotos(context, bmp, fileName + "-" + System.currentTimeMillis())
                        Toast.makeText(context, if (ok) R.string.share_saved else R.string.share_save_failed, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

/** The recorded card as a software bitmap (hardware bitmaps can't be compressed to PNG). */
internal suspend fun GraphicsLayer.capture(): Bitmap =
    toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
