package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DownloadQueuePolicyTest {
    @Test
    fun consecutiveItemsAlternateBetweenTwoLanes() {
        assertEquals(2, DownloadQueuePolicy.parallelLanes)
        assertNotEquals(
            DownloadQueuePolicy.queueName(0),
            DownloadQueuePolicy.queueName(1)
        )
        assertEquals(
            DownloadQueuePolicy.queueName(0),
            DownloadQueuePolicy.queueName(2)
        )
        assertEquals(
            DownloadQueuePolicy.queueName(1),
            DownloadQueuePolicy.queueName(3)
        )
    }

    @Test
    fun negativeSequenceStillMapsToALane() {
        assertEquals(
            DownloadQueuePolicy.queueName(1),
            DownloadQueuePolicy.queueName(-1)
        )
    }
}
