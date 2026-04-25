package be.streaming.realstream.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests sur generateQrMatrix() — logique ZXing pure JVM, sans Android runtime.
 * Les tests Bitmap (generateQrBitmap) nécessitent un device et sont en androidTest.
 */
class QrCodeUtilsTest {

    private val url = "https://real-debrid.com/device"
    private val code = "N4UBBJ"
    // Format texte : ne commence pas par https:// pour éviter que le scanner traite tout comme URL
    private val qrContent = "Real-Debrid : $url\nCode : $code"

    @Test
    fun `generateQrMatrix retourne une matrice non-null pour le contenu complet`() {
        val matrix = generateQrMatrix(qrContent)
        assertNotNull(matrix)
    }

    @Test
    fun `generateQrMatrix utilise la taille par defaut 512`() {
        val matrix = generateQrMatrix(qrContent)
        assertEquals(512, matrix.width)
        assertEquals(512, matrix.height)
    }

    @Test
    fun `generateQrMatrix respecte une taille personnalisee`() {
        val matrix = generateQrMatrix(qrContent, size = 256)
        assertEquals(256, matrix.width)
        assertEquals(256, matrix.height)
    }

    @Test
    fun `generateQrMatrix produit une matrice carree`() {
        val matrix = generateQrMatrix(qrContent, size = 400)
        assertEquals(matrix.width, matrix.height)
    }

    @Test
    fun `generateQrMatrix est deterministe pour le meme contenu`() {
        val matrix1 = generateQrMatrix(qrContent, size = 128)
        val matrix2 = generateQrMatrix(qrContent, size = 128)
        for (x in 0 until 128) {
            for (y in 0 until 128) {
                assertEquals(
                    "Pixel ($x,$y) doit être identique entre deux appels",
                    matrix1[x, y],
                    matrix2[x, y]
                )
            }
        }
    }

    @Test
    fun `generateQrMatrix produit des QR differents si le code change`() {
        val content1 = "Real-Debrid : $url\nCode : AAAA11"
        val content2 = "Real-Debrid : $url\nCode : BBBB22"
        val matrix1 = generateQrMatrix(content1, size = 128)
        val matrix2 = generateQrMatrix(content2, size = 128)
        var hasDifference = false
        outer@ for (x in 0 until 128) {
            for (y in 0 until 128) {
                if (matrix1[x, y] != matrix2[x, y]) {
                    hasDifference = true
                    break@outer
                }
            }
        }
        assertTrue("Des codes d'activation différents doivent produire des QR codes distincts", hasDifference)
    }

    @Test
    fun `generateQrMatrix produit des QR differents si l URL change`() {
        val content1 = "Real-Debrid : https://real-debrid.com/device\nCode : $code"
        val content2 = "Real-Debrid : https://other-url.com/device\nCode : $code"
        val matrix1 = generateQrMatrix(content1, size = 128)
        val matrix2 = generateQrMatrix(content2, size = 128)
        var hasDifference = false
        outer@ for (x in 0 until 128) {
            for (y in 0 until 128) {
                if (matrix1[x, y] != matrix2[x, y]) {
                    hasDifference = true
                    break@outer
                }
            }
        }
        assertTrue("Des URLs différentes doivent produire des QR codes distincts", hasDifference)
    }

    @Test
    fun `generateQrMatrix contient des modules noirs et blancs`() {
        val matrix = generateQrMatrix(qrContent, size = 128)
        var hasBlack = false
        var hasWhite = false
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                if (matrix[x, y]) hasBlack = true else hasWhite = true
            }
        }
        assertTrue("La matrice QR doit avoir des modules noirs", hasBlack)
        assertTrue("La matrice QR doit avoir des modules blancs", hasWhite)
    }

    @Test(expected = Exception::class)
    fun `generateQrMatrix leve une exception pour une chaine vide`() {
        generateQrMatrix("", size = 128)
    }
}
