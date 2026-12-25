package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class MenuGeometryTest {
    @Test public void expandsToContentButNotBeyondScreen(){
        assertEquals(360,MenuGeometry.limitHeight(360,650,20,240));
        assertEquals(240,MenuGeometry.popupHeight(240,360));
        assertEquals(360,MenuGeometry.popupHeight(800,360));
        assertEquals(85,MenuGeometry.limitHeight(360,40,85,240));
        assertEquals(85,MenuGeometry.popupHeight(900,85));
        assertEquals(240,MenuGeometry.limitHeight(360,-1,-1,240));
    }
    @Test public void opensBelowWhenPossibleAndAboveNearBottom(){
        assertEquals(6,MenuGeometry.offset(160,150,6));
        assertEquals(-6,MenuGeometry.offset(100,250,6));
    }
}
