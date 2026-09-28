package com.afilishop.app.data

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Uses Android DNS normally. If the network cannot resolve a backend hostname,
 * retries DNS over HTTPS while keeping the original HTTPS host and TLS checks.
 */
internal object AfiliShopDns : Dns {
    private val dnsOverHttps: Dns by lazy {
        val bootstrapClient = OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .build()

        DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1)),
                InetAddress.getByAddress(byteArrayOf(1, 0, 0, 1)),
            )
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        return try {
            Dns.SYSTEM.lookup(hostname)
        } catch (systemError: UnknownHostException) {
            val fallback = runCatching { dnsOverHttps.lookup(hostname) }
                .getOrNull()
                .orEmpty()
            if (fallback.isNotEmpty()) fallback else throw systemError
        }
    }
}
