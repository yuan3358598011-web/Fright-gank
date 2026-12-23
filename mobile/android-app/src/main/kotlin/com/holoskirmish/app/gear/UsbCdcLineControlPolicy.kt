package com.holoskirmish.app.gear

data class DtrRts(
    val dtr: Boolean,
    val rts: Boolean
)

object UsbCdcLineControlPolicy {
    fun resolve(vendorId: Int): DtrRts {
        return when (vendorId) {
            0x303A -> DtrRts(dtr = true, rts = false)
            0x1A86, 0x10C4 -> DtrRts(dtr = false, rts = false)
            else -> DtrRts(dtr = true, rts = false)
        }
    }
}
