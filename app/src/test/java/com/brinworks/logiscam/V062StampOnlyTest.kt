package com.brinworks.logiscam

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.ExportPlan
import com.brinworks.logiscam.util.PhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

/**
 * v0.6.2 워터마크 단독 저장 계약 테스트(Robolectric + 순수 Kotlin).
 *
 * ① 날짜 촬영 저장은 Pictures/LogiScam에 `*_stamp.jpg` 1장만 만든다(`*_original.jpg` 없음).
 * ② 저장에 실패하면 예약한 항목을 지운다.
 * ③ MainActivity는 `saveDateStamp`만 쓰고 `saveDatePair`를 쓰지 않는다(원본 파일 미생성·원본 보관 표시 꺼짐).
 * ④ PDF 설명 줄은 "원본 사진 함께 보관" 대신 "워터마크 사본만 보관"으로 남는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V062StampOnlyTest {

    private class FakeMediaProvider : ContentProvider() {
        val inserted = mutableListOf<ContentValues>()
        val updated = mutableListOf<Pair<Uri, ContentValues>>()
        val deleted = mutableListOf<Uri>()
        val files = HashMap<Uri, File>()
        var failUpdate = false
        private var nextId = 1

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String = "image/jpeg"

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val id = nextId++
            inserted += ContentValues(values ?: ContentValues())
            return ContentUris.withAppendedId(uri, id.toLong())
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val ctx = context ?: throw FileNotFoundException("no context")
            val file = File(ctx.cacheDir, "fake_media_${uri.lastPathSegment}.jpg")
            files[uri] = file
            return ParcelFileDescriptor.open(
                file,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_READ_WRITE or
                    ParcelFileDescriptor.MODE_TRUNCATE
            )
        }

        override fun update(
            uri: Uri, values: ContentValues?, selection: String?,
            selectionArgs: Array<out String>?
        ): Int {
            if (failUpdate) return 0
            updated += uri to ContentValues(values ?: ContentValues())
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deleted += uri
            files.remove(uri)?.delete()
            return 1
        }
    }

    private fun registerProvider(): FakeMediaProvider =
        Robolectric.buildContentProvider(FakeMediaProvider::class.java)
            .create(MediaStore.AUTHORITY)
            .get()

    private fun sampleBitmap(): Bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)

    /** 첫 번째로 등록될 MediaStore 주소(content://media/external/images/media/1)의 출력 스트림을 잡습니다. */
    private fun captureFirstOutputStream(context: Context): Pair<Uri, ByteArrayOutputStream> {
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, 1L)
        val bytes = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) { bytes }
        return uri to bytes
    }

    // ---------------------------------------------------------------- ① 1장만 저장

    @Test
    fun saveDateStamp_savesOnlyOneStampPhoto_andNeverAnOriginal() {
        val provider = registerProvider()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (expectedUri, written) = captureFirstOutputStream(context)

        val saved = runBlocking {
            PhotoStore.saveDateStamp(context, sampleBitmap(), 90)
        }

        assertNotNull("워터마크 사진 저장 결과가 있어야 합니다 (inserted=${provider.inserted.size}, updated=${provider.updated.size}, deleted=${provider.deleted.size}, files=${provider.files.size})", saved)
        assertNull("원본 주소는 없어야 합니다", saved!!.originalUri)
        assertEquals("워터마크 사진 주소를 돌려줘야 합니다", expectedUri, saved.stampUri)
        assertTrue("JPEG 데이터가 기록돼야 합니다", written.size() > 0)
        assertEquals("MediaStore 등록은 1장만 해야 합니다", 1, provider.inserted.size)

        val name = provider.inserted.single().getAsString(MediaStore.Images.Media.DISPLAY_NAME)
        assertNotNull(name)
        assertTrue("파일 이름은 LOGISCAM_…_stamp.jpg 형식이어야 합니다: $name",
            Regex("""LOGISCAM_[0-9a-fA-F-]+_stamp\.jpg""").matches(name!!))
        assertFalse("원본 파일 이름이 들어가면 안 됩니다: $name", name.contains("original"))
        assertEquals(
            "Pictures/LogiScam",
            provider.inserted.single().getAsString(MediaStore.Images.Media.RELATIVE_PATH)
        )
        assertEquals("처음엔 IS_PENDING=1로 숨겨 둬야 합니다",
            1, provider.inserted.single().getAsInteger(MediaStore.Images.Media.IS_PENDING))
        assertEquals("저장 완료 후 IS_PENDING=0으로 풀어야 합니다",
            0, provider.updated.single().second.getAsInteger(MediaStore.Images.Media.IS_PENDING))
        assertEquals("저장 성공 시 지운 항목이 없어야 합니다", 0, provider.deleted.size)
    }

    @Test
    fun saveDateStamp_whenWriteFails_deletesReservedEntry() {
        val provider = registerProvider().apply { failUpdate = true }
        val context = ApplicationProvider.getApplicationContext<Context>()
        captureFirstOutputStream(context)

        val saved = runBlocking {
            PhotoStore.saveDateStamp(context, sampleBitmap(), 90)
        }

        assertNull("실패하면 null을 돌려줘야 합니다", saved)
        assertEquals(1, provider.inserted.size)
        assertEquals("실패한 항목은 지워야 합니다", 1, provider.deleted.size)
        assertEquals(0, provider.updated.size)
    }

    // ---------------------------------------------------------------- ③ 소스 계약

    @Test
    fun mainActivity_savesDateShotWithSaveDateStampOnly() {
        val src = File("src/main/java/com/brinworks/logiscam/MainActivity.kt")
        assertTrue("MainActivity.kt not found at ${src.absolutePath}", src.isFile)
        val text = src.readText()

        val dateBlock = text.substringAfter("private fun handleDateCapture")
            .substringBefore("private fun handlePhotoMeasureCapture")
        assertTrue("날짜 촬영은 PhotoStore.saveDateStamp를 써야 합니다",
            dateBlock.contains("PhotoStore.saveDateStamp(this@MainActivity, stamped"))
        assertFalse("원본·사본 2장 저장(saveDatePair) 호출이 남으면 안 됩니다",
            text.contains("saveDatePair("))
        assertTrue("원본은 갤러리에 저장하지 않으므로 hasOriginal = false여야 합니다",
            dateBlock.contains("hasOriginal = false"))
        assertTrue("원본 미리보기용 메모리 바이트는 유지해야 합니다",
            dateBlock.contains("originalBytes = originalBytes"))
    }

    @Test
    fun photoStore_hasNoOriginalPairSavePath() {
        val src = File("src/main/java/com/brinworks/logiscam/util/PhotoStore.kt")
        assertTrue("PhotoStore.kt not found at ${src.absolutePath}", src.isFile)
        val text = src.readText()

        assertTrue(text.contains("suspend fun saveDateStamp("))
        assertFalse("두 장 저장 함수(saveDatePair)가 남으면 안 됩니다", text.contains("saveDatePair("))
        assertFalse("_original.jpg 파일 이름을 만드는 코드가 남으면 안 됩니다", text.contains("_original"))
        assertFalse(text.contains("\"original\""))
    }

    // ---------------------------------------------------------------- ④ 보고서 문구

    @Test
    fun reportCaption_saysWatermarkedCopyOnly_whenOriginalNotStored() {
        assertEquals("워터마크 사본만 보관",
            ExportPlan.originalLine(hasOriginal = false, isMeasureShot = false, language = AppLanguage.KOREAN))
        assertEquals("Watermarked copy only",
            ExportPlan.originalLine(hasOriginal = false, isMeasureShot = false, language = AppLanguage.ENGLISH))
    }
}
