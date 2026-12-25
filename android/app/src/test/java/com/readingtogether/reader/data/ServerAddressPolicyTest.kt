package com.readingtogether.reader.data

import org.junit.Assert.*
import org.junit.Test

class ServerAddressPolicyTest {
    @Test fun accountIsPinnedToItsEntireBaseIncludingPortAndTenantPath() {
        val base = "https://example.org/reading"
        assertTrue(ServerAddressPolicy.canSaveAddress(base, true, "$base/"))
        for (other in listOf("", "http://example.org/reading", "https://example.org:8080/reading", "https://example.org/other", "https://other.example/reading")) {
            assertFalse(ServerAddressPolicy.canSaveAddress(base, true, other))
            assertTrue(ServerAddressPolicy.canSaveAddress(base, false, other))
        }
    }

    @Test fun assetRequestsAreAuthenticatedOnlyForTheActualOrigin() {
        val base = "https://example.org/reading"
        assertTrue(ServerAddressPolicy.isSameOrigin(base, "https://EXAMPLE.org:443/media/jacket"))
        for (other in listOf("http://example.org/media", "https://example.org:8443/cover", "https://cdn.example.org/picture", "/unresolved", "")) {
            assertFalse(ServerAddressPolicy.isSameOrigin(base, other))
        }
    }
}
