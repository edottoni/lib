package br.com.estudos.app.domain.txt

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TxtLimits {
    /** Tamanho máximo aceito para um TXT de exercício. */
    const val MAX_BYTES = 2 * 1024 * 1024
}

object TxtDecoder {
    data class Decoded(val text: String, val usedFallback: Boolean)

    /** UTF-8 (com ou sem BOM) é o padrão; UTF-16 com BOM é aceito; senão cai para Windows-1252. */
    fun decode(bytes: ByteArray): Decoded {
        if (bytes.size >= 2) {
            val b0 = bytes[0]
            val b1 = bytes[1]
            if (b0 == 0xFF.toByte() && b1 == 0xFE.toByte()) {
                return Decoded(String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE), false)
            }
            if (b0 == 0xFE.toByte() && b1 == 0xFF.toByte()) {
                return Decoded(String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE), false)
            }
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            Decoded(decoder.decode(ByteBuffer.wrap(bytes)).toString(), false)
        } catch (e: CharacterCodingException) {
            Decoded(String(bytes, Charset.forName("windows-1252")), true)
        }
    }
}

object ExerciseNaming {
    /** Nome inicial do exercício = nome do arquivo sem a extensão ".txt". */
    fun nameFromFile(fileName: String?): String {
        val base = (fileName ?: "")
            .trim()
            .replace(Regex("\\.txt$", RegexOption.IGNORE_CASE), "")
            .trim()
        return base.ifBlank { "Exercício importado" }
    }
}
