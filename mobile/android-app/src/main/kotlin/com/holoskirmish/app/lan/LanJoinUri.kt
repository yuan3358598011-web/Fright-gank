package com.holoskirmish.app.lan

data class LanJoinUriModel(
    val ip: String,
    val port: Int,
    val token: String,
    val name: String
)

object LanJoinUri {
    fun encode(model: LanJoinUriModel): String {
        return "holo://join?ip=${model.ip}&port=${model.port}&token=${model.token}&name=${model.name}"
    }

    fun decode(uriString: String): LanJoinUriModel? {
        try {
            if (!uriString.startsWith("holo://join?")) return null
            val query = uriString.substringAfter("holo://join?")
            val params = query.split("&").associate {
                val parts = it.split("=", limit = 2)
                if (parts.size == 2) parts[0] to parts[1] else parts[0] to ""
            }
            val ip = params["ip"] ?: return null
            val port = params["port"]?.toIntOrNull() ?: return null
            val token = params["token"] ?: ""
            val name = params["name"] ?: ""
            return LanJoinUriModel(ip, port, token, name)
        } catch (e: Exception) {
            return null
        }
    }
}
