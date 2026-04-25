package be.streaming.realstream.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests sur generateQrMatrix() — logique ZXing pure JVM, sans Android runtime.
 * Les tests Bitmap (generateQrBitmap) nécessitent un device et sont en androidTest.
 */
class QrCodeUtilsTest {

    @Test
    fun `generateQrMatrix retourne une matrice non-null pour une URL valide`() {
        val matrix = generateQrMatrix("https://real-debrid.com/device")
        assertNotNull(matrix)
    }

    @Test
    fun `generateQrMatrix utilise la taille par defaut 512`() {
        val matrix = generateQrMatrix("https://real-debrid.com/device")
        assertEquals(512, matrix.width)
        assertEquals(512, matrix.height)
    }

    @Test
    fun `generateQrMatrix respecte une taille personnalisee`() {
        val matrix = generateQrMatrix("https://real-debrid.com/device", size = 256)
        assertEquals(256, matrix.width)
        assertEquals(256, matrix.height)
    }

    @Test
    fun `generateQrMatrix produit une matrice carree`() {
        val matrix = generateQrMatrix("https://real-debrid.com/device", size = 400)
        assertEquals(matrix.width, matrix.height)
    }

    @Test
    fun `generateQrMatrix est deterministe pour la meme entree`() {
        val url = "https://real-debrid.com/device"
        val matrix1 = generateQrMatrix(url, size = 128)
        val matrix2 = generateQrMatrix(url, size = 128)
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
    fun `generateQrMatrix produit des resultats differents pour des URLs differentes`() {
        val matrix1 = generateQrMatrix("https://real-debrid.com/device", size = 128)
        val matrix2 = generateQrMatrix("https://other-url.com/device", size = 128)
        var hasDifference = false
        outer@ for (x in 0 until 128) {
            for (y in 0 until 128) {
                if (matrix1[x, y] != matrix2[x, y]) {
                    hasDifference = true
                    break@outer
                }
            }
        }
        assertTrue("Deux URLs différentes doivent produire des QR codes différents", hasDifference)
    }

    @Test
    fun `generateQrMatrix contient des pixels noirs et des pixels blancs`() {
        val matrix = generateQrMatrix("https://real-debrid.com/device", size = 128)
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
        // ZXing ne peut pas encoder une chaîne vide en QR code
        generateQrMatrix("", size = 128)
    }
}
