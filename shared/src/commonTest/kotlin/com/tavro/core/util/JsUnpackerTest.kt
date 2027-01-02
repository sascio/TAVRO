// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JsUnpackerTest {

    @Test
    fun testIsPackedWithPackedScript() {
        val sample = "eval(function(p,a,c,k,e,d){...}('0 1=2;',3,3,'var|x|10'.split('|')))"
        assertTrue(JsUnpacker.isPacked(sample), "Should detect packed script")
    }

    @Test
    fun testIsPackedWithNormalScript() {
        val normal = "var x = 10; console.log(x);"
        assertFalse(JsUnpacker.isPacked(normal), "Should return false for normal script")
    }

    @Test
    fun testUnpackBasicString() {
        val packed = "eval(function(p,a,c,k,e,d){...}('0 1=2;',3,3,'var|x|10'.split('|'))"
        val unpacked = JsUnpacker.unpack(packed)
        assertNotNull(unpacked, "Unpacked script should not be null")
        assertEquals("var x=10;", unpacked)
    }

    @Test
    fun testUnpackWithBase62Radix() {
        val packed = "eval(function(p,a,c,k,e,d){...}('0 1 = \"2\";',62,3,'let|greeting|Hello World'.split('|'))"
        val unpacked = JsUnpacker.unpack(packed)
        assertNotNull(unpacked)
        assertEquals("let greeting = \"Hello World\";", unpacked)
    }

    @Test
    fun testUnpackEmbeddedInHtml() {
        val html = """
            <html>
            <head><title>Player</title></head>
            <body>
            <script>
            eval(function(p,a,c,k,e,d){while(c--)if(k[c])p=p.replace(new RegExp('\\b'+e(c)+'\\b','g'),k[c]);return p;}('0 1=2;',3,3,'var|videoUrl|https://cdn.example.com/master.m3u8'.split('|')))
            </script>
            </body>
            </html>
        """.trimIndent()

        assertTrue(JsUnpacker.isPacked(html))
        val unpacked = JsUnpacker.unpack(html)
        assertNotNull(unpacked)
        assertTrue(unpacked!!.contains("var videoUrl=https://cdn.example.com/master.m3u8;"))
    }

    @Test
    fun testUnpackInvalidOrMalformedReturnsNull() {
        val invalid = "eval(function(invalid){"
        assertNull(JsUnpacker.unpack(invalid), "Invalid format should return null")
    }
}
