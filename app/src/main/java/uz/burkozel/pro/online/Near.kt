package uz.burkozel.pro.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import uz.burkozel.online.Lan
import uz.burkozel.online.Way
import java.net.Inet4Address
import java.net.InetAddress

/** The Wi-Fi around the phone: friends in it play without internet. */
class Near(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val lock = context.applicationContext.getSystemService(WifiManager::class.java)?.createMulticastLock("burkozel")?.apply { setReferenceCounted(false) }

    /** Everything the system would choose itself, and every Wi-Fi: a phone with mobile internet does not look there. */
    fun ways(): List<Way> = Lan.ways() + wifi().map { n -> Way({ places(n) }, { n.bindSocket(it) }, { n.bindSocket(it) }) }

    @Suppress("DEPRECATION") // the new way only tells about networks one after another
    private fun wifi(): List<Network> = try {
        manager?.allNetworks?.filter { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }.orEmpty()
    } catch (e: SecurityException) {
        // some phones do this to a network that has just gone
        emptyList()
    }

    /** The phone that shares the network and the address everybody listens to. */
    private fun places(n: Network): List<InetAddress> {
        val p = manager?.getLinkProperties(n) ?: return emptyList()
        val out = ArrayList<InetAddress>()
        for (r in p.routes) (r.gateway as? Inet4Address)?.takeIf { !it.isAnyLocalAddress }?.let { out.add(it) }
        for (a in p.linkAddresses) {
            val own = (a.address as? Inet4Address)?.address ?: continue
            for (bit in a.prefixLength until 32) own[bit / 8] = (own[bit / 8].toInt() or (128 shr bit % 8)).toByte()
            out.add(InetAddress.getByAddress(own))
        }
        return out.distinct()
    }

    /** Is there any local network, a shared one of this phone included? */
    fun here(): Boolean = pretend ?: Lan.near()

    /** Without this many phones do not hear a question that is asked to everybody. */
    fun listen(on: Boolean) = try {
        if (on) lock?.acquire() else lock?.release()
    } catch (e: RuntimeException) {
        // forbidden on some phones: then the friend finds the phone by its address
    }

    companion object {
        /** For tests: a phone without any network. */
        internal var pretend: Boolean? = null
    }
}
