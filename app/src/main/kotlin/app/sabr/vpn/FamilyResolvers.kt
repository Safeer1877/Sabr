package app.sabr.vpn

import java.net.InetAddress

object FamilyResolvers {
    private val cloudflareFamilies = listOf("1.1.1.3", "1.0.0.3", "2606:4700:4700::1113")

    val addresses: List<InetAddress> by lazy { cloudflareFamilies.map(InetAddress::getByName) }
}
