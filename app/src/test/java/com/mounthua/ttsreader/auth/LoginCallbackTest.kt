package com.mounthua.ttsreader.auth

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginCallbackTest {
    @Test fun staleTabAndAbandonedConnectionDoNotBlockApproval() {
        val host = InetAddress.getByName("127.0.0.1")
        ServerSocket(0, 8, host).use { server ->
            val result = CompletableFuture.supplyAsync { awaitLoopbackCallback(server, "new") {} }
            fun request(path: String) = Socket(host, server.localPort).use {
                it.soTimeout = 5000
                it.getOutputStream().write("GET $path HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".toByteArray())
                it.getInputStream().bufferedReader().readText()
            }
            Socket(host, server.localPort).close()
            assertTrue(request("/favicon.ico").startsWith("HTTP/1.1 404"))
            assertTrue(request("/callback?state=old&code=expired").startsWith("HTTP/1.1 400"))
            assertTrue(request("/callback?state=new&code=a%2Bb").startsWith("HTTP/1.1 200"))
            assertEquals("a+b", result.get(5, TimeUnit.SECONDS)["code"])
        }
    }
}
