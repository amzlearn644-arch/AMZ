package com.amz.messenger.telegramport

import com.amz.messenger.data.AttachmentTransfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramMediaPortMapperTest {
    @Test fun mapsMimeTypesToMediaCellKinds() {
        assertEquals(TelegramPortMediaKind.PHOTO, TelegramMediaPortMapper.mediaKind("image/jpeg"))
        assertEquals(TelegramPortMediaKind.ANIMATION, TelegramMediaPortMapper.mediaKind("image/gif"))
        assertEquals(TelegramPortMediaKind.VIDEO, TelegramMediaPortMapper.mediaKind("video/mp4"))
        assertEquals(TelegramPortMediaKind.VOICE, TelegramMediaPortMapper.mediaKind("audio/mp4", listOf(1, 4, 9)))
        assertEquals(TelegramPortMediaKind.AUDIO, TelegramMediaPortMapper.mediaKind("audio/mpeg"))
        assertEquals(TelegramPortMediaKind.DOCUMENT, TelegramMediaPortMapper.mediaKind("application/pdf"))
    }

    @Test fun mapsTransferLifecycleStates() {
        assertEquals(TelegramPortTransferState.QUEUED, TelegramMediaPortMapper.transferState("queued"))
        assertEquals(TelegramPortTransferState.UPLOADING, TelegramMediaPortMapper.transferState("uploading"))
        assertEquals(TelegramPortTransferState.RETRYING, TelegramMediaPortMapper.transferState("retrying"))
        assertEquals(TelegramPortTransferState.PAUSED, TelegramMediaPortMapper.transferState("paused"))
        assertEquals(TelegramPortTransferState.COMPLETED, TelegramMediaPortMapper.transferState("completed"))
        assertEquals(TelegramPortTransferState.FAILED, TelegramMediaPortMapper.transferState("failed"))
        assertEquals(TelegramPortTransferState.CANCELLED, TelegramMediaPortMapper.transferState("cancelled"))
        assertEquals(TelegramPortTransferState.UNKNOWN, TelegramMediaPortMapper.transferState("new-state"))
    }

    @Test fun waveformIsBoundedToTelegramCellLimits() {
        val normalized = TelegramMediaPortMapper.normalizeWaveform(listOf(-4, 0, 9, 99) + List(70) { it })
        assertEquals(64, normalized.size)
        assertEquals(0, normalized.first())
        assertEquals(31, normalized[3])
        assertTrue(normalized.all { it in 0..31 })
    }

    @Test fun transferMappingPreservesRozhinagramTransferMetadata() {
        val mapped = TelegramMediaPortMapper.fromTransfer(
            AttachmentTransfer(
                id = "transfer-1",
                conversationId = "conversation-1",
                userId = "user-1",
                uri = "content://media/item/1",
                fileName = "voice.m4a",
                caption = "سلام",
                mimeType = "audio/mp4",
                audioWaveform = listOf(1, 2, 40),
                status = "uploading",
                progress = 130,
                uploadedBytes = 120,
                totalBytes = 100
            )
        )
        assertEquals("transfer-1", mapped.id)
        assertEquals("voice.m4a", mapped.fileName)
        assertEquals(TelegramPortMediaKind.VOICE, mapped.kind)
        assertEquals(TelegramPortTransferState.UPLOADING, mapped.state)
        assertEquals(100, mapped.progress)
        assertEquals(100L, mapped.uploadedBytes)
        assertEquals(100L, mapped.totalBytes)
        assertEquals(listOf(1, 2, 31), mapped.waveform)
    }
}
