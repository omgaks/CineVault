package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class HotspotInterfaceTest {
    @Test fun extraDiscoveryUsesOnlyRecognizedLocalWirelessAdapters() {
        listOf("ap0","wlan1","swlan0","softap12").forEach { assertTrue(isHotspotInterface(it)) }
        listOf("tun0","rmnet0","lo","wlan0.extra","eth0","ap").forEach { assertFalse(isHotspotInterface(it)) }
    }
}
