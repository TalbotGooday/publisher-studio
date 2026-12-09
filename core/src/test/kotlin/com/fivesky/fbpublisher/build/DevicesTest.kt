package com.fivesky.fbpublisher.build

import kotlin.test.Test
import kotlin.test.assertEquals

class DevicesTest {
    @Test
    fun parsesReadyDevicesWithModels() {
        val out = """
            List of devices attached
            emulator-5554          device product:sdk_gphone64 model:sdk_gphone64_x86_64 device:emu64x transport_id:1
            R58M1234ABC            unauthorized usb:1-1 transport_id:2
            192.168.1.5:5555       device transport_id:3

        """.trimIndent()
        assertEquals(
            listOf(
                Runner.Device("emulator-5554", "sdk gphone64 x86 64"),
                Runner.Device("192.168.1.5:5555", "192.168.1.5:5555"),
            ),
            Runner.parseDevices(out),
        )
    }
}
