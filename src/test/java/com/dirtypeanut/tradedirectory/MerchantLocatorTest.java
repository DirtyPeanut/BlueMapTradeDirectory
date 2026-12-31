package com.dirtypeanut.tradedirectory;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MerchantLocatorTest {
    @Test void privatePageLinksExpireEvenAcrossTickWrap() {
        int start = Integer.MAX_VALUE-3;
        var page = new MerchantLocator.Page(start);
        String token = page.add("v123");
        assertEquals("v123",page.lookup(token,start+1199));
        assertNull(page.lookup(token,start+1200));
        assertNull(page.lookup("v123",start));
        assertNull(new MerchantLocator.Page(start).lookup(token,start));
    }

    @Test void directionsUseMinecraftAxes() {
        assertEquals("3 west, 3 north",MerchantLocator.direction(-3,0,-3));
        assertEquals("1 east, 2 south, 4 up",MerchantLocator.direction(1,4,2));
        assertEquals("5 down",MerchantLocator.direction(0,-5,0));
        assertEquals("here",MerchantLocator.direction(0,0,0));
    }

    @Test void rangeIncludesHeight() {
        assertTrue(MerchantLocator.nearby(32,0,0));
        assertFalse(MerchantLocator.nearby(32,1,0));
        assertFalse(MerchantLocator.nearby(0,-33,0));
        assertFalse(MerchantLocator.nearby(23,0,23));
    }
}
