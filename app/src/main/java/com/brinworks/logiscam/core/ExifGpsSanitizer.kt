package com.brinworks.logiscam.core

import java.io.ByteArrayOutputStream

/**
 * v0.8.0: 안심 공유 — JPEG 에서 위치정보(GPS EXIF)를 지운 사본을 만드는 순수 Kotlin 처리입니다.
 * (Hesed Soft `현장카메라` 벤치마킹: 공유할 때 GPS 메타정보 자동 제거)
 *
 * 원본 파일(갤러리에 저장된 사진)은 건드리지 않고, 공유용 사본 바이트에서만 위치 정보를 지웁니다.
 * 외부 라이브러리(AndroidX ExifInterface 등) 없이 JPEG 구간을 직접 읽어 다음을 합니다.
 * 1. `APP1` Exif 구간의 TIFF/IFD0 에서 GPS IFD 포인터 태그(`0x8825`)를 뺍니다.
 * 2. GPS IFD 표와 그 값(위도·경도·고도·방향 등)을 모두 0으로 지웁니다.
 * 3. 위치 태그(`GPSLatitude` 등)가 들어 있는 XMP `APP1` 구간은 통째로 뺍니다.
 * 나머지 구간(화질 테이블·회전(방향) 태그 등)과 이미지 데이터는 그대로 둡니다.
 *
 * Exif 가 없는 JPEG(앱이 Bitmap.compress 로 새로 만든 사진 등)는 바뀌는 것이 없습니다.
 */
object ExifGpsSanitizer {

    private val EXIF_HEADER = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0x00, 0x00) // "Exif\0\0"
    private val XMP_HEADER = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)

    private const val TAG_GPS_IFD = 0x8825
    private const val APP1 = 0xE1
    private const val SOS = 0xDA

    private val XMP_GPS_TOKENS = listOf("gpslatitude", "gpslongitude", "exif:gps", "gpsaltitude")

    /** JPEG 시작(SOI, `FF D8`)인지입니다. */
    fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8

    /** 이 JPEG 에 위치정보(GPS EXIF 또는 XMP 위치 태그)가 들어 있는지입니다. */
    fun hasGps(bytes: ByteArray): Boolean {
        if (!isJpeg(bytes)) return false
        var pos = 2
        while (pos < bytes.size) {
            if ((bytes[pos].toInt() and 0xFF) != 0xFF) return false
            var m = pos
            while (m < bytes.size && (bytes[m].toInt() and 0xFF) == 0xFF) m++
            if (m >= bytes.size) return false
            val marker = bytes[m].toInt() and 0xFF
            if (marker == 0xD9) return false
            if (marker == 0x01 || marker in 0xD0..0xD7) {
                pos = m + 1
                continue
            }
            if (m + 2 >= bytes.size) return false
            val len = ((bytes[m + 1].toInt() and 0xFF) shl 8) or (bytes[m + 2].toInt() and 0xFF)
            if (len < 2 || m + 1 + len > bytes.size) return false
            val start = m + 3
            val end = m + 1 + len
            val payload = bytes.copyOfRange(start, end)
            if (marker == APP1 && startsWith(payload, EXIF_HEADER) && exifHasGpsPointer(payload)) return true
            if (marker == APP1 && startsWith(payload, XMP_HEADER) && containsGpsToken(payload)) return true
            pos = end
            if (marker == SOS) return false
        }
        return false
    }

    /**
     * 위치정보를 지운 JPEG 사본 바이트를 돌려줍니다. 원본 배열은 바꾸지 않습니다.
     * JPEG 가 아니거나 GPS 정보가 없으면 같은 내용의 복사본을 그대로 돌려줍니다.
     */
    fun stripGps(jpeg: ByteArray): ByteArray {
        if (!isJpeg(jpeg)) return jpeg.copyOf()
        val out = ByteArrayOutputStream(jpeg.size)
        out.write(0xFF)
        out.write(0xD8)
        var pos = 2
        while (pos < jpeg.size) {
            if ((jpeg[pos].toInt() and 0xFF) != 0xFF) {
                out.write(jpeg, pos, jpeg.size - pos)
                break
            }
            var m = pos
            while (m < jpeg.size && (jpeg[m].toInt() and 0xFF) == 0xFF) m++
            if (m >= jpeg.size) {
                out.write(jpeg, pos, jpeg.size - pos)
                break
            }
            val marker = jpeg[m].toInt() and 0xFF
            if (marker == 0xD9) {
                out.write(jpeg, pos, jpeg.size - pos)
                break
            }
            if (marker == 0x01 || marker in 0xD0..0xD7) {
                out.write(0xFF)
                out.write(marker)
                pos = m + 1
                continue
            }
            if (m + 2 >= jpeg.size) {
                out.write(jpeg, pos, jpeg.size - pos)
                break
            }
            val len = ((jpeg[m + 1].toInt() and 0xFF) shl 8) or (jpeg[m + 2].toInt() and 0xFF)
            if (len < 2 || m + 1 + len > jpeg.size) {
                out.write(jpeg, pos, jpeg.size - pos)
                break
            }
            val start = m + 3
            val end = m + 1 + len
            val payload = jpeg.copyOfRange(start, end)
            if (marker == APP1 && startsWith(payload, EXIF_HEADER)) {
                val cleaned = stripExifPayload(payload)
                writeSegment(out, marker, cleaned)
            } else if (marker == APP1 && startsWith(payload, XMP_HEADER) && containsGpsToken(payload)) {
                // 위치 태그가 들어 있는 XMP 구간은 통째로 뺍니다.
            } else {
                out.write(jpeg, pos, end - pos)
            }
            pos = end
            if (marker == SOS) {
                out.write(jpeg, pos, jpeg.size - pos)
                break
            }
        }
        return out.toByteArray()
    }

    // ------------------------------------------------------------------ EXIF TIFF 처리

    /** Exif APP1 안 TIFF IFD0 에 GPS IFD 포인터(0x8825)가 있는지입니다. */
    private fun exifHasGpsPointer(payload: ByteArray): Boolean {
        val tiff = TiffView.parse(payload, EXIF_HEADER.size) ?: return false
        // TIFF IFD0 는 2바이트 개수로 시작합니다(개수는 ifd0 위치, 엔트리는 ifd0+2 부터).
        val n = tiff.u16(tiff.ifd0) ?: return false
        if (n <= 0) return false
        val entriesStart = tiff.ifd0 + 2
        if (!tiff.fits(entriesStart + n * 12 + 4)) return false
        for (i in 0 until n) {
            val e = entriesStart + i * 12
            if (tiff.u16(e) == TAG_GPS_IFD) {
                val offset = tiff.u32(e + 8) ?: return false
                return offset > 0L
            }
        }
        return false
    }

    /** Exif APP1 페이로드("Exif\0\0" + TIFF)에서 GPS IFD 를 지운 새 페이로드를 만듭니다. */
    private fun stripExifPayload(payload: ByteArray): ByteArray {
        val copy = payload.copyOf()
        val view = TiffView.parse(copy, EXIF_HEADER.size) ?: return payload
        val n = view.u16(view.ifd0) ?: return payload
        if (n <= 0) return payload
        val entriesStart = view.ifd0 + 2
        if (!view.fits(entriesStart + n * 12 + 4)) return payload
        var gpsEntry = -1
        for (i in 0 until n) {
            val e = entriesStart + i * 12
            if (view.u16(e) == TAG_GPS_IFD) {
                gpsEntry = e
                break
            }
        }
        if (gpsEntry < 0) return payload
        val gpsOffset = view.u32(gpsEntry + 8) ?: 0L

        // 1) GPS IFD 표와 값(위도·경도 등)을 0으로 지웁니다.
        if (gpsOffset in 0L until view.tiffLen.toLong() - 2L) {
            val g = gpsOffset.toInt()
            val gpsCount = view.u16(g) ?: 0
            if (gpsCount > 0) {
                val gpsEntriesStart = g + 2
                val gpsEnd = gpsEntriesStart + gpsCount * 12 + 4
                if (view.fits(gpsEnd)) {
                    for (i in 0 until gpsCount) {
                        val e = gpsEntriesStart + i * 12
                        val type = view.u16(e + 2) ?: 0
                        val count = view.u32(e + 4) ?: 0L
                        val size = typeSize(type).toLong() * count
                        if (size > 4L) {
                            val valueOff = view.u32(e + 8) ?: -1L
                            val len = size.coerceAtMost(view.tiffLen.toLong()).toInt()
                            if (valueOff >= 0L && valueOff + len <= view.tiffLen.toLong()) {
                                val from = valueOff.toInt()
                                for (k in from until from + len) copy[view.base + k] = 0
                            }
                        }
                    }
                    for (k in g until gpsEnd) copy[view.base + k] = 0
                }
            }
        }

        // 2) IFD0 에서 GPS 포인터 엔트리(12바이트)를 뺍니다: 뒤 엔트리를 앞으로 당기고 개수를 하나 줄입니다.
        val afterEntries = entriesStart + n * 12
        for (k in gpsEntry until afterEntries - 12) {
            copy[view.base + k] = copy[view.base + k + 12]
        }
        writeU16(copy, view.base, view.ifd0, n - 1, view.littleEndian)
        // 3) 다음 IFD 포인터(4바이트)를 새 위치(한 칸 앞)로 옮깁니다.
        val newNextPos = afterEntries - 12
        for (k in 0 until 4) {
            copy[view.base + newNextPos + k] = copy[view.base + afterEntries + k]
        }
        return copy
    }

    /** TIFF 구조를 읽는 작은 도우미입니다. 모든 위치는 TIFF 시작(0) 기준입니다. */
    private class TiffView(val bytes: ByteArray, val base: Int) {
        val tiffLen: Int = bytes.size - base
        val littleEndian: Boolean
        val ifd0: Int

        init {
            require(tiffLen >= 8)
            littleEndian = when {
                bytes[base] == 0x49.toByte() && bytes[base + 1] == 0x49.toByte() -> true
                bytes[base] == 0x4D.toByte() && bytes[base + 1] == 0x4D.toByte() -> false
                else -> throw IllegalArgumentException("not TIFF")
            }
        }

        init {
            val magic = u16(2) ?: -1
            val offset = u32(4) ?: -1L
            if (magic != 42 || offset < 0L || offset + 2 > tiffLen) throw IllegalArgumentException("bad TIFF")
            ifd0 = offset.toInt()
        }

        fun fits(off: Int): Boolean = off >= 0 && off <= tiffLen

        fun u16(off: Int): Int? {
            if (off < 0 || off + 2 > tiffLen) return null
            val a = bytes[base + off].toInt() and 0xFF
            val b = bytes[base + off + 1].toInt() and 0xFF
            return if (littleEndian) a or (b shl 8) else (a shl 8) or b
        }

        fun u32(off: Int): Long? {
            if (off < 0 || off + 4 > tiffLen) return null
            val b0 = bytes[base + off].toLong() and 0xFF
            val b1 = bytes[base + off + 1].toLong() and 0xFF
            val b2 = bytes[base + off + 2].toLong() and 0xFF
            val b3 = bytes[base + off + 3].toLong() and 0xFF
            return if (littleEndian) {
                b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
            } else {
                (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
            }
        }

        companion object {
            fun parse(bytes: ByteArray, base: Int): TiffView? = try {
                if (bytes.size - base < 8) null else TiffView(bytes, base)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private fun writeU16(bytes: ByteArray, base: Int, off: Int, value: Int, littleEndian: Boolean) {
        val lo = value and 0xFF
        val hi = (value shr 8) and 0xFF
        bytes[base + off] = (if (littleEndian) lo else hi).toByte()
        bytes[base + off + 1] = (if (littleEndian) hi else lo).toByte()
    }

    private fun typeSize(type: Int): Int = when (type) {
        1, 2, 6, 7 -> 1 // BYTE · ASCII · SBYTE · UNDEFINED
        3, 8 -> 2 // SHORT · SSHORT
        4, 9, 11 -> 4 // LONG · SLONG · FLOAT
        5, 10, 12 -> 8 // RATIONAL · SRATIONAL · DOUBLE
        else -> 0
    }

    private fun writeSegment(out: ByteArrayOutputStream, marker: Int, payload: ByteArray) {
        val len = payload.size + 2
        if (len > 0xFFFF) return
        out.write(0xFF)
        out.write(marker)
        out.write((len shr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(payload)
    }

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (i in prefix.indices) if (bytes[i] != prefix[i]) return false
        return true
    }

    private fun containsGpsToken(payload: ByteArray): Boolean = XMP_GPS_TOKENS.any { indexOfIgnoreCase(payload, it) >= 0 }

    private fun indexOfIgnoreCase(haystack: ByteArray, needle: String): Int {
        if (needle.isEmpty() || haystack.size < needle.length) return -1
        val target = needle.lowercase().toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..haystack.size - target.size) {
            for (j in target.indices) {
                val c = haystack[i + j].toInt() and 0xFF
                val lower = if (c in 0x41..0x5A) c + 0x20 else c
                if (lower != (target[j].toInt() and 0xFF)) continue@outer
            }
            return i
        }
        return -1
    }
}
