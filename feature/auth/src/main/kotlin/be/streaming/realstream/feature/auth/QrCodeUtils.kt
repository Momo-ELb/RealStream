package be.streaming.realstream.feature.auth

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter

// Pure JVM — testable sans Android runtime (retour inféré comme BitMatrix)
internal fun generateQrMatrix(content: String, size: Int = 512) =
    MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))

fun generateQrBitmap(content: String, size: Int = 512): Bitmap {
    val matrix = generateQrMatrix(content, size)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    return bitmap
}
