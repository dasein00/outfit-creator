package com.dasein.poryadok.ui.common

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class VideoTransferTest {
    @Test fun progressIsMonotonicAndReservesCompletionForSuccessfulClose() {
        val video = ByteArray(600000) { it.toByte() }
        for (total in listOf(video.size.toLong(), 100L)) {
            val updates = mutableListOf<Int>()
            val copy = ByteArrayOutputStream()
            copyVideo(video.inputStream(), copy, total) { updates += it }
            assertArrayEquals(video, copy.toByteArray())
            assertTrue(updates.zipWithNext().all { (a, b) -> a < b })
            assertEquals(99, updates.last())
            if (total == video.size.toLong()) assertTrue(updates.first() in 1..98)
        }
    }
}
