package com.vvc.speedspeak.tts

/**
 * Lógica pura de la exportación WAV (Fase 1, H1): segmentación del texto en
 * trozos que respetan el límite de entrada del motor TTS y concatenación de
 * segmentos WAV PCM. Sin dependencias de Android para poder probarla en
 * tests unitarios sin dispositivo.
 */
object WavExportPlanner {

    /**
     * Divide [text] en trozos de como máximo [maxLength] caracteres,
     * prefiriendo cortar en límites de oración y, si una oración no cabe,
     * en espacios. Nunca devuelve trozos en blanco ni trozos que superen
     * el límite (salvo una palabra única más larga que el límite, que se
     * corta por la fuerza: el motor rechazaría la utterance entera).
     */
    fun planChunks(text: String, maxLength: Int): List<String> {
        require(maxLength > 0) { "maxLength debe ser positivo" }
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxLength) return listOf(normalized)

        val sentences = splitSentences(normalized)
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            val chunk = current.toString().trim()
            if (chunk.isNotEmpty()) chunks.add(chunk)
            current.clear()
        }
        for (sentence in sentences) {
            if (sentence.length > maxLength) {
                flush()
                chunks.addAll(hardWrap(sentence, maxLength))
                continue
            }
            val candidate = if (current.isEmpty()) sentence else "$current $sentence"
            if (candidate.length <= maxLength) {
                current.clear(); current.append(candidate)
            } else {
                flush(); current.append(sentence)
            }
        }
        flush()
        return chunks
    }

    private fun splitSentences(text: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        for (i in text.indices) {
            val c = text[i]
            if ((c == '.' || c == '!' || c == '?' || c == '…') &&
                (i + 1 == text.length || text[i + 1] == ' ')
            ) {
                val part = text.substring(start, i + 1).trim()
                if (part.isNotEmpty()) parts.add(part)
                start = i + 1
            }
        }
        val tail = text.substring(start).trim()
        if (tail.isNotEmpty()) parts.add(tail)
        return if (parts.isEmpty()) listOf(text) else parts
    }

    private fun hardWrap(text: String, maxLength: Int): List<String> {
        val out = mutableListOf<String>()
        var rest = text.trim()
        while (rest.length > maxLength) {
            var cut = rest.lastIndexOf(' ', maxLength)
            if (cut <= 0) cut = maxLength
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) out.add(rest)
        return out.filter { it.isNotEmpty() }
    }
}

/**
 * Concatenación de segmentos WAV (RIFF/WAVE PCM) producidos por
 * synthesizeToFile. Todos los segmentos deben compartir el mismo formato
 * (canales, sample rate, bits); si no, se lanza IllegalArgumentException en
 * vez de producir un archivo corrupto en silencio.
 */
object WavConcatenator {

    class WavFormatException(message: String) : Exception(message)

    private class Segment(val fmt: ByteArray, val data: ByteArray)

    fun concatenate(segments: List<ByteArray>): ByteArray {
        require(segments.isNotEmpty()) { "Sin segmentos que concatenar" }
        val parsed = segments.map { parse(it) }
        val fmt = parsed.first().fmt
        for ((index, segment) in parsed.withIndex()) {
            if (!segment.fmt.contentEquals(fmt)) {
                throw WavFormatException(
                    "El segmento ${index + 1} tiene un formato WAV distinto al primero"
                )
            }
        }
        val totalData = parsed.sumOf { it.data.size }
        val out = ByteArray(44 + totalData)
        // Cabecera RIFF canónica de 44 bytes con el fmt del primer segmento.
        writeAscii(out, 0, "RIFF")
        writeIntLe(out, 4, 36 + totalData)
        writeAscii(out, 8, "WAVE")
        writeAscii(out, 12, "fmt ")
        writeIntLe(out, 16, 16)
        System.arraycopy(fmt, 0, out, 20, minOf(16, fmt.size))
        writeAscii(out, 36, "data")
        writeIntLe(out, 40, totalData)
        var offset = 44
        for (segment in parsed) {
            System.arraycopy(segment.data, 0, out, offset, segment.data.size)
            offset += segment.data.size
        }
        return out
    }

    private fun parse(bytes: ByteArray): Segment {
        if (bytes.size < 44 ||
            ascii(bytes, 0, 4) != "RIFF" || ascii(bytes, 8, 4) != "WAVE"
        ) {
            throw WavFormatException("Segmento no es un WAV RIFF válido (${bytes.size} bytes)")
        }
        var fmt: ByteArray? = null
        var data: ByteArray? = null
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = ascii(bytes, pos, 4)
            val size = readIntLe(bytes, pos + 4)
            if (size < 0 || pos + 8 + size > bytes.size) {
                throw WavFormatException("Chunk WAV '$id' truncado")
            }
            when (id) {
                "fmt " -> fmt = bytes.copyOfRange(pos + 8, pos + 8 + size)
                "data" -> data = bytes.copyOfRange(pos + 8, pos + 8 + size)
            }
            // Los chunks RIFF se alinean a bytes pares.
            pos += 8 + size + (size % 2)
        }
        val f = fmt ?: throw WavFormatException("Segmento WAV sin chunk fmt")
        val d = data ?: throw WavFormatException("Segmento WAV sin chunk data")
        if (d.isEmpty()) throw WavFormatException("Segmento WAV sin audio (data vacío)")
        return Segment(f, d)
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, Charsets.US_ASCII)

    private fun writeAscii(out: ByteArray, offset: Int, value: String) {
        value.toByteArray(Charsets.US_ASCII).copyInto(out, offset)
    }

    private fun writeIntLe(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value shr 8) and 0xFF).toByte()
        out[offset + 2] = ((value shr 16) and 0xFF).toByte()
        out[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun readIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
