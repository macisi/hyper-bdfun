package com.aritxonly.bdfun.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class BiliImageUrlTest {
    @Test fun blankInputPreservesEmptyResult() {
        assertEquals("", biliImageUrl(" \n ", 10))
    }
    @Test fun schemesAndOriginalWhitespaceArePreserved() {
        assertEquals("https://i/a", biliImageUrl("//i/a"))
        assertEquals("https://i/a", biliImageUrl("http://i/a"))
        assertEquals(" https://i/a ", biliImageUrl(" https://i/a "))
    }
    @Test fun widthUsesOriginalIntegerAspectCalculation() {
        assertEquals("https://i/a@101w_56h_1c.webp", biliImageUrl("//i/a", 101))
        assertEquals("https://i/a@1w_0h_1c.webp", biliImageUrl("//i/a", 1))
    }
    @Test fun nonPositiveWidthAndExistingAtSignDoNotAppend() {
        assertEquals("https://i/a", biliImageUrl("//i/a", -1))
        assertEquals("https://i/a@old", biliImageUrl("//i/a@old", 100))
        assertEquals("https://i/a?x=@", biliImageUrl("//i/a?x=@", 100))
    }
    @Test fun normalizeHttpsUrlTrimsAndUpgradesSchemes() {
        assertEquals("", normalizeHttpsUrl(" \n "))
        assertEquals("https://i/a", normalizeHttpsUrl("  //i/a  "))
        assertEquals("https://i/a", normalizeHttpsUrl("http://i/a"))
        assertEquals("https://i/a", normalizeHttpsUrl("HTTP://i/a"))
        assertEquals("https://i/a", normalizeHttpsUrl(" https://i/a "))
        assertEquals("/relative/path", normalizeHttpsUrl(" /relative/path "))
    }
    @Test fun normalizeStrictHttpsUrlRejectsNonHttps() {
        assertEquals(null, normalizeStrictHttpsUrl(null))
        assertEquals(null, normalizeStrictHttpsUrl("  "))
        assertEquals(null, normalizeStrictHttpsUrl("/relative/path"))
        assertEquals(null, normalizeStrictHttpsUrl("ftp://example.com/a"))
        assertEquals("https://i/a", normalizeStrictHttpsUrl("//i/a"))
        assertEquals("https://i/a", normalizeStrictHttpsUrl("HTTP://i/a"))
        assertEquals("https://i/a", normalizeStrictHttpsUrl("https://i/a"))
    }
}
