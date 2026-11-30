package com.wanqara.posnative.core.ui

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanqara.posnative.core.theme.WqColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Web: salePanel `showPdfLastSale()` dialog (custom-pdf-base64 shown in an
 * iframe). Native: the PDF file is rendered page by page with the platform
 * [PdfRenderer] on a background thread, at the dialog width, so no PDF library
 * or WebView is needed. Bitmaps are recycled when the dialog closes.
 */
@Composable
fun PdfDialog(file: File?, loading: Boolean, title: String = "Comprobante", onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(12.dp)
                .background(WqColors.White),
        ) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
                SquareIconButton(Icons.Filled.Close, onDismiss, WqColors.TextPrimary, WqColors.Grey100, contentDescription = "Cerrar")
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).background(WqColors.Grey200)) {
                val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }.coerceAtMost(1080)
                var pages by remember(file) { mutableStateOf<List<Bitmap>?>(null) }
                var error by remember(file) { mutableStateOf(false) }
                LaunchedEffect(file, widthPx) {
                    if (file == null) return@LaunchedEffect
                    val rendered = withContext(Dispatchers.IO) { runCatching { render(file, widthPx) }.getOrNull() }
                    if (rendered == null) error = true else pages = rendered
                }
                DisposableEffect(file) { onDispose { pages?.forEach { it.recycle() } } }
                val list = pages
                when {
                    error -> Text("No se pudo mostrar el PDF", color = WqColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
                    loading || list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = WqColors.Primary)
                    else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(list) { _, bmp ->
                            Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                        }
                    }
                }
            }
        }
    }
}

private fun render(file: File, widthPx: Int): List<Bitmap> {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { renderer ->
            return (0 until renderer.pageCount).map { i ->
                renderer.openPage(i).use { page ->
                    val h = (widthPx.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(AColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }
}
