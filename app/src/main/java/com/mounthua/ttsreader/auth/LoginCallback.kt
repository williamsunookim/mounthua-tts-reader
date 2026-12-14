package com.mounthua.ttsreader.auth

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.URLDecoder

internal fun awaitLoopbackCallback(
    serverSocket: ServerSocket, state: String, status: (String) -> Unit
): Map<String, String> {
    val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(150)
    val timeout = "2분 30초 내에 브라우저 응답이 도착하지 않았습니다. 다른 브라우저로 다시 시도해 주세요."
    while (true) {
        val remaining = (deadline - System.nanoTime()) / 1_000_000
        check(remaining > 0) { timeout }
        serverSocket.soTimeout = remaining.toInt()
        val client = try {
            serverSocket.accept()
        } catch (e: java.net.SocketTimeoutException) {
            throw IllegalStateException(timeout, e)
        }
        client.use { socket ->
            socket.soTimeout = 3000
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine() ?: continue
                // Drain remaining HTTP headers
                while (true) {
                    val headerLine = reader.readLine()
                    if (headerLine.isNullOrEmpty()) break
                }

                val path = requestLine.split(" ").getOrNull(1).orEmpty()
                if (!requestLine.startsWith("GET ") || path.substringBefore('?') != "/callback") {
                    val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    socket.getOutputStream().write(notFound.toByteArray(Charsets.UTF_8))
                    socket.getOutputStream().flush()
                    continue
                }

                val query = path.substringAfter('?', "")
                val params = runCatching { parseQueryParams(query) }.getOrNull() ?: continue
                if (params["state"] != state) {
                    status("현재 로그인 요청과 다른 응답을 무시했습니다. 가장 최근에 열린 창에서 계속해 주세요.")
                    socket.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".toByteArray())
                    continue
                }
                val success = !params["code"].isNullOrBlank() && params["error"].isNullOrBlank()

                val html = if (success) {
                    """
                    <!doctype html>
                    <html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                    <title>화산낭독 로그인 확인</title>
                    <style>body{font-family:-apple-system,BlinkMacSystemFont,sans-serif;background:#000;color:#fff;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;text-align:center;padding:24px}.card{background:#1c1c1e;border-radius:20px;padding:32px;max-width:340px}h2{margin:0 0 10px;color:#30d158}p{color:#aeaeb2;line-height:1.5;margin:0}</style>
                    </head><body><div class="card"><h2>인증 코드 수신</h2><p>이 창을 닫고 <strong>화산낭독</strong> 앱에서 연결 결과를 확인해 주세요.</p></div></body></html>
                    """.trimIndent()
                } else {
                    """
                    <!doctype html>
                    <html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                    <title>로그인 오류</title>
                    <style>body{font-family:-apple-system,BlinkMacSystemFont,sans-serif;background:#000;color:#fff;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;text-align:center;padding:24px}.card{background:#1c1c1e;border-radius:20px;padding:32px;max-width:340px}h2{margin:0 0 10px;color:#ff453a}p{color:#aeaeb2;line-height:1.5;margin:0}</style>
                    </head><body><div class="card"><h2>로그인을 완료하지 못했습니다</h2><p>창을 닫고 화산낭독 앱에서 다시 시도해 주세요.</p></div></body></html>
                    """.trimIndent()
                }

                val bodyBytes = html.toByteArray(Charsets.UTF_8)
                val response = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
                runCatching {
                    socket.getOutputStream().write(response.toByteArray(Charsets.UTF_8))
                    socket.getOutputStream().write(bodyBytes)
                    socket.getOutputStream().flush()
                }
                return params
            } catch (_: java.io.IOException) {
                // Browsers can open and abandon a speculative loopback connection.
                continue
            }
        }
    }
}

private fun parseQueryParams(query: String): Map<String, String> {
    if (query.isBlank()) return emptyMap()
    val result = mutableMapOf<String, String>()
    for (pair in query.split('&')) {
        val idx = pair.indexOf('=')
        if (idx > 0) {
            val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            result[k] = v
        }
    }
    return result
}
