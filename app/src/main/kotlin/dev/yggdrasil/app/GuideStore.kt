package dev.yggdrasil.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.yggdrasil.core.data.guides.GuideFinder
import dev.yggdrasil.core.data.guides.GuideKind
import dev.yggdrasil.featurecompanion.GuideEntry
import dev.yggdrasil.featurecompanion.GuideReader
import dev.yggdrasil.featurecompanion.GuideType
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Finds the guides in the guides folder and opens them for the companion reader. */
@Singleton
class GuideStore
    @Inject
    constructor() : GuideReader {
        fun guidesFor(gameTitle: String): List<GuideEntry> =
            GuideFinder.find(File(GuideFinder.ROOT), gameTitle).map {
                GuideEntry(
                    it.path,
                    it.title,
                    when (it.kind) {
                        GuideKind.Pdf -> GuideType.Pdf
                        GuideKind.Image -> GuideType.Image
                        GuideKind.Text -> GuideType.Text
                    },
                )
            }

        override fun pageCount(guide: GuideEntry): Int =
            if (guide.type == GuideType.Pdf) {
                runCatching { withPdf(guide) { it.pageCount } }.getOrDefault(1)
            } else {
                1
            }

        override fun page(guide: GuideEntry, index: Int, widthPx: Int): ImageBitmap? =
            runCatching {
                if (guide.type == GuideType.Pdf) renderPdfPage(guide, index, widthPx) else decodeImage(guide.path, widthPx)
            }.getOrNull()

        override fun text(guide: GuideEntry): String =
            runCatching {
                File(guide.path).readText().take(MAX_TEXT)
            }.getOrDefault("Could not read this file.")

        private fun renderPdfPage(guide: GuideEntry, index: Int, widthPx: Int): ImageBitmap =
            withPdf(guide) { renderer ->
                renderer.openPage(index.coerceIn(0, renderer.pageCount - 1)).use { page ->
                    val height = (widthPx.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap.asImageBitmap()
                }
            }

        private fun decodeImage(path: String, widthPx: Int): ImageBitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= widthPx) sample *= 2
            return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }

        /** PdfRenderer opens one page at a time, so every use opens and closes the file. */
        @Synchronized
        private fun <T> withPdf(guide: GuideEntry, block: (PdfRenderer) -> T): T =
            ParcelFileDescriptor.open(File(guide.path), ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use(block)
            }

        private companion object {
            const val MAX_TEXT = 200_000
        }
    }
