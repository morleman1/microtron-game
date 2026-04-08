package com.morleman.microtron.models;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import javafx.geometry.Rectangle2D;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("TrailSegment Tests")
class TrailSegmentTest {

    @Test
    @DisplayName("Should create a trail segment with start and end coordinates")
    void testTrailSegmentCreation() {
        TrailSegment segment = new TrailSegment(10.0, 20.0, 30.0, 40.0);
        
        assertNotNull(segment);
    }

    @Test
    @DisplayName("Should create zero-length trail segment")
    void testZeroLengthSegment() {
        TrailSegment segment = new TrailSegment(10.0, 20.0, 10.0, 20.0);
        assertNotNull(segment);
    }

    @Test
    @DisplayName("Should handle horizontal trail (same Y coordinate)")
    void testHorizontalTrail() {
        TrailSegment segment = new TrailSegment(0, 50.0, 100.0, 50.0);
        assertNotNull(segment);
    }

    @Test
    @DisplayName("Should handle vertical trail (same X coordinate)")
    void testVerticalTrail() {
        TrailSegment segment = new TrailSegment(50.0, 0, 50.0, 100.0);
        assertNotNull(segment);
    }

    @Test
    @DisplayName("Should handle diagonal trail")
    void testDiagonalTrail() {
        TrailSegment segment = new TrailSegment(0, 0, 100.0, 100.0);
        assertNotNull(segment);
    }

    @Test
    @DisplayName("Should calculate bounding box")
    void testToBounds() {
        TrailSegment segment = new TrailSegment(10.0, 20.0, 30.0, 40.0);
        Rectangle2D bounds = segment.toBounds(2.0);
        
        assertNotNull(bounds);
        assertTrue(bounds.getWidth() > 0);
        assertTrue(bounds.getHeight() > 0);
    }

    @Test
    @DisplayName("Bounding box should expand outward by half thickness")
    void testBoundsExpansion() {
        TrailSegment segment = new TrailSegment(0, 0, 10.0, 10.0);
        Rectangle2D bounds = segment.toBounds(5.0);
        
        assertEquals(-5.0, bounds.getMinX());
        assertEquals(-5.0, bounds.getMinY());
        assertEquals(20.0, bounds.getWidth());
        assertEquals(20.0, bounds.getHeight());
    }

    @Test
    @DisplayName("Should handle origin segment")
    void testOriginSegment() {
        TrailSegment segment = new TrailSegment(0, 0, 0, 0);
        Rectangle2D bounds = segment.toBounds(1.0);
        
        assertNotNull(bounds);
        assertEquals(-1.0, bounds.getMinX());
        assertEquals(-1.0, bounds.getMinY());
    }

    @Test
    @DisplayName("Should handle large coordinate values")
    void testLargeCoordinates() {
        TrailSegment segment = new TrailSegment(5000.0, 5000.0, 10000.0, 10000.0);
        Rectangle2D bounds = segment.toBounds(10.0);
        
        assertNotNull(bounds);
        assertTrue(bounds.getWidth() > 0);
        assertTrue(bounds.getHeight() > 0);
    }

    @Test
    @DisplayName("Multiple segments should be independent")
    void testMultipleSegmentsIndependent() {
        TrailSegment segment1 = new TrailSegment(0, 0, 10.0, 10.0);
        TrailSegment segment2 = new TrailSegment(20.0, 20.0, 30.0, 30.0);
        
        Rectangle2D bounds1 = segment1.toBounds(1.0);
        Rectangle2D bounds2 = segment2.toBounds(1.0);
        
        assertNotEquals(bounds1.getMinX(), bounds2.getMinX());
    }

    @Test
    @DisplayName("Should create segments representing axis-aligned movement")
    void testAxisAlignedSegments() {
        TrailSegment horizontal = new TrailSegment(0, 50.0, 100.0, 50.0);
        assertNotNull(horizontal.toBounds(2.0));

        TrailSegment vertical = new TrailSegment(50.0, 0, 50.0, 100.0);
        assertNotNull(vertical.toBounds(2.0));
    }

    @Test
    @DisplayName("Bounding box should account for both start and end coordinates")
    void testBoundsIncludesBothEnds() {
        TrailSegment segment = new TrailSegment(10.0, 20.0, 30.0, 40.0);
        // 0.0 disables thickness padding, so this checks only start/end coordinate mapping
        Rectangle2D bounds = segment.toBounds(0.0);
        
        assertEquals(10.0, bounds.getMinX());
        assertEquals(20.0, bounds.getMinY());
        assertEquals(20.0, bounds.getWidth());
        assertEquals(20.0, bounds.getHeight());
    }
}
