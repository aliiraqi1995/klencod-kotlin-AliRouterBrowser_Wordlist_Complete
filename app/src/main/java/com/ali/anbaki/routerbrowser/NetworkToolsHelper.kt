package com.ali.anbaki.routerbrowser

import android.app.AlertDialog
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Handler
import android.widget.Toast
import java.net.Inet4Address
import java.net.InetAddress

object NetworkToolsHelper {

    fun getCurrentGatewayIp(context: Context): String? {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork
            val lp = cm.getLinkProperties(net)
            val routeGw = lp?.routes?.firstOrNull { route ->
                route.isDefaultRoute && route.gateway is Inet4Address
            }?.gateway?.hostAddress
            if (!routeGw.isNullOrBlank() && routeGw != "0.0.0.0") {
                return routeGw
            }
        } catch (_: Exception) {
        }

        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val dhcp = wm.dhcpInfo
            if (dhcp != null && dhcp.gateway != 0) {
                val gw = dhcp.gateway
                return "${gw and 0xff}.${gw shr 8 and 0xff}.${gw shr 16 and 0xff}.${gw shr 24 and 0xff}"
            }
        } catch (_: Exception) {
        }
        return null
    }

    fun getCurrentGatewayUrl(context: Context): String? {
        val gw = getCurrentGatewayIp(context) ?: return null
        return "http://$gw"
    }

    fun showNetworkDiagnosticsDialog(context: Context, onOpenGateway: (String) -> Unit) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(net)
        val lp = cm.getLinkProperties(net)

        val transport = when {
            caps == null -> "غير متصل"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "بيانات الهاتف"
            else -> "أخرى"
        }

        val localIp = lp?.linkAddresses
            ?.mapNotNull { la: LinkAddress -> la.address as? Inet4Address }
            ?.firstOrNull()
            ?.hostAddress ?: "غير متوفر"

        val gatewayIp = getCurrentGatewayIp(context) ?: "غير متوفر"
        val dnsList = lp?.dnsServers?.joinToString(", ") { it.hostAddress ?: "" } ?: "غير متوفر"

        val info = "نوع الاتصال: $transport\n" +
            "عنوان IP المحلي: $localIp\n" +
            "البوابة الافتراضية (Gateway): $gatewayIp\n" +
            "خوادم DNS: $dnsList"

        val builder = AlertDialog.Builder(context)
            .setTitle("خصائص الشبكة والبوابة")
            .setMessage(info)
            .setNegativeButton("إغلاق", null)

        if (gatewayIp != "غير متوفر") {
            builder.setPositiveButton("فتح البوابة ($gatewayIp)") { _, _ ->
                onOpenGateway("http://$gatewayIp")
            }
        }
        builder.show()
    }

    fun runQuickPingCheck(context: Context, urlOrIp: String) {
        val host = urlOrIp
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(":")
            .trim()

        if (host.isEmpty()) {
            Toast.makeText(context, "أدخل عنوان IP أو رابط لفحص الاستجابة", Toast.LENGTH_SHORT).show()
            return
        }

        Thread {
            val resultText = try {
                val start = System.currentTimeMillis()
                val reachable = InetAddress.getByName(host).isReachable(2500)
                val elapsed = System.currentTimeMillis() - start
                if (reachable) {
                    "استجابة ناجحة من $host خلال ${elapsed}ms"
                } else {
                    "لا توجد استجابة من $host (قد يمنع الجهاز ICMP أو خارج النطاق)"
                }
            } catch (e: Exception) {
                "تعذر الوصول إلى $host: ${e.message}"
            }

            Handler(context.mainLooper).post {
                Toast.makeText(context, resultText, Toast.LENGTH_LONG).show()
            }
        }.start()
    }
}
