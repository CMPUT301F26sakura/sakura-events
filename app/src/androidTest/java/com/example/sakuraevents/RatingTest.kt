package com.example.sakuraevents

import org.junit.Test
import org.junit.Assert.assertEquals

class RatingTest{
    @Test
    fun completedReservationState() {
        val state = ReservationState.COMPLETE

        assertEquals(ReservationState.COMPLETE, state)
    }
    @Test
    fun testEntrantCreation(){
        val entrant = Entrant(
            UID = "test123",
            name = "Test User",
            email = "test@example.com",
            phone_number = "7801234567"
        )
        assertEquals(0, entrant.reservations.size)
    }
    @Test
    fun testCampsiteCreation(){
        // Create a campsite for testing.
        val campsite = Campsite(
            name = "Test Campsite",
            location = "Edmonton",
            description = "Test description",
            max_occupancy = 4,
            price = 25.0f
        )

        assertEquals(0, campsite.ratings.size)
    }
    @Test
    fun testAddRating(){
        val entrant = Entrant(
            UID = "test123",
            name = "Test User",
            email = "test@example.com",
            phone_number = "7801234567"
        )
        // Create a test campsite.
        val campsite = Campsite(
            name = "Test Campsite",
            location = "Edmonton",
            description = "Test description",
            max_occupancy = 4,
            price = 25.0f
        )

// Add a rating.
        campsite.addRating(entrant, 4.0f)

// Check that the rating was added.
        assertEquals(1, campsite.ratings.size)

    }
    @Test
    fun testAverageRating() {
        val entrant = Entrant(
            UID = "test123",
            name = "Test User",
            email = "test@example.com",
            phone_number = "7801234567"
        )

        // Create a test campsite.
        val campsite = Campsite(
            name = "Test Campsite",
            location = "Edmonton",
            description = "Test description",
            max_occupancy = 4,
            price = 25.0f
        )

        campsite.addRating(entrant, 4.0f)

        assertEquals("4.0", campsite.getAvgRating())
    }
    @Test
    fun testActiveReservationCannotRate() {
        val state = ReservationState.ACTIVE

        val canRate = state == ReservationState.COMPLETE

        assertEquals(false, canRate)
    }
    @Test
    fun testCompletedReservationCanRate() {
        val state = ReservationState.COMPLETE

        val canRate = state == ReservationState.COMPLETE

        assertEquals(true, canRate)
    }



}