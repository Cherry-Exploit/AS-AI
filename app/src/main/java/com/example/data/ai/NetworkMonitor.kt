package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object NetworkMonitor {

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    fun isNetworkFailure(throwable: Throwable): Boolean {
        var cur: Throwable? = throwable
        while (cur != null) {
            if (cur is UnknownHostException ||
                cur is ConnectException ||
                cur is NoRouteToHostException ||
                cur is SocketTimeoutException
            ) {
                return true
            }
            val msg = cur.message.orEmpty().lowercase()
            if (cur is IOException && (
                    "unable to resolve host" in msg ||
                        "failed to connect" in msg ||
                        "network is unreachable" in msg ||
                        "connection reset" in msg ||
                        "no address associated" in msg
                    )
            ) {
                return true
            }
            if ("unable to resolve host" in msg ||
                "network is unreachable" in msg ||
                "no internet" in msg ||
                "failed to connect" in msg ||
                "offline" in msg
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }
}
