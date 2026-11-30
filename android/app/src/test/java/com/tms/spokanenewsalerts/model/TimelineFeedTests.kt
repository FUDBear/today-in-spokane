package com.tms.spokanenewsalerts.model

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineFeedTests {
    private fun alert(id: String, minutesAfterSeven: Int = 0, title: String = "Headline"): NewsAlert {
        // 7:00 AM PDT on Oct 8 2026
        val time = Instant.ofEpochSecond(1_791_468_000L + minutesAfterSeven * 60L)
        return NewsAlert(id = id, category = AlertCategory.TRAFFIC, time = time, label = "Traffic", title = title, source = "WSDOT")
    }

    @Test fun showsEverythingWhileAtTheTop() {
        var feed = TimelineFeed()
        feed = feed.receive(listOf(alert("a")), holdNewArrivals = false)
        feed = feed.receive(listOf(alert("b"), alert("a")), holdNewArrivals = false)
        assertEquals(listOf("b", "a"), feed.visible.map { it.id })
        assertEquals(0, feed.pendingCount)
    }

    @Test fun holdsNewArrivalsWhileScrolledDown() {
        var feed = TimelineFeed()
        feed = feed.receive(listOf(alert("a")), holdNewArrivals = false)
        feed = feed.receive(listOf(alert("c"), alert("b"), alert("a")), holdNewArrivals = true)
        assertEquals(listOf("a"), feed.visible.map { it.id })
        assertEquals(2, feed.pendingCount)

        feed = feed.showPending()
        assertEquals(listOf("c", "b", "a"), feed.visible.map { it.id })
        assertEquals(0, feed.pendingCount)
    }

    @Test fun editsAndRemovalsApplyWhileHolding() {
        var feed = TimelineFeed()
        feed = feed.receive(listOf(alert("b"), alert("a")), holdNewArrivals = false)
        feed = feed.receive(listOf(alert("c"), alert("a", title = "Updated")), holdNewArrivals = true)
        assertEquals(listOf("a"), feed.visible.map { it.id })
        assertEquals("Updated", feed.visible.first().title)
        assertEquals(1, feed.pendingCount)
    }

    @Test fun firstLoadIsNeverHeld() {
        var feed = TimelineFeed()
        feed = feed.receive(listOf(alert("a")), holdNewArrivals = true)
        assertEquals(listOf("a"), feed.visible.map { it.id })
        assertEquals(0, feed.pendingCount)
    }

    @Test fun countLabel() {
        assertEquals("0 ALERTS TODAY", TimelineFeed.countLabel(emptyList()))
        assertEquals("1 ALERT SINCE 7 AM", TimelineFeed.countLabel(listOf(alert("a", minutesAfterSeven = 30))))
        assertEquals(
            "2 ALERTS SINCE 7 AM",
            TimelineFeed.countLabel(listOf(alert("b", minutesAfterSeven = 155), alert("a", minutesAfterSeven = 30))),
        )
    }

    @Test fun pendingLabel() {
        assertEquals("1 new alert", TimelineFeed.pendingLabel(1))
        assertEquals("3 new alerts", TimelineFeed.pendingLabel(3))
    }
}
