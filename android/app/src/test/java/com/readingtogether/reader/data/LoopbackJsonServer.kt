package com.readingtogether.reader.data

import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

/** A tiny loopback fixture for the client's GET / fixed-length JSON and multipart requests. */
internal class LoopbackJsonServer(
    binaryAnswer: ((Call) -> BinaryResponse?)? = null,
    answer: (Call) -> Pair<Int, String>
) : Closeable {
    data class BinaryResponse(val status: Int, val mime: String, val bytes: ByteArray, val declaredLength: Int = bytes.size)
    data class Call(val method: String, val path: String, val hasAuthorization: Boolean, val body: ByteArray, val rawTarget: String = path)

    private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${socket.localPort}"

    private val worker = thread(name = "reader-fixture", isDaemon = true) {
        try {
            while (!socket.isClosed) socket.accept().use { client ->
                client.soTimeout = 5000
                val input = DataInputStream(client.getInputStream().buffered())
                fun line(): String {
                    val s = StringBuilder()
                    while (s.length < 8192) {
                        val b = input.read()
                        if (b == -1) throw EOFException()
                        if (b == 10) return s.toString().trimEnd('\r')
                        s.append(b.toChar())
                    }
                    error("Fixture request header is too long")
                }
                val first = line().split(' ')
                var length = 0
                var hasAuth = false
                while (true) {
                    val header = line()
                    if (header.isEmpty()) break
                    when (header.substringBefore(':').lowercase()) {
                        "content-length" -> length = header.substringAfter(':').trim().toInt()
                        "authorization" -> hasAuth = true // never store header values in assertions
                    }
                }
                require(length in 0..1_048_576)
                val body = ByteArray(length).also(input::readFully)
                val call = Call(first[0], first[1].substringBefore('?'), hasAuth, body, first[1])
                val response = binaryAnswer?.invoke(call) ?: answer(call).let { (status, json) ->
                    BinaryResponse(status, "application/json; charset=utf-8", json.encodeToByteArray())
                }
                val reason = if (response.status == 200) "OK" else "Unavailable"
                val head = "HTTP/1.1 ${response.status} $reason\r\nContent-Type: ${response.mime}\r\n" +
                    "Content-Length: ${response.declaredLength}\r\nConnection: close\r\n\r\n"
                client.getOutputStream().buffered().use { out ->
                    out.write(head.encodeToByteArray()); out.write(response.bytes)
                }
            }
        } catch (e: SocketException) {
            if (!socket.isClosed) throw e
        }
    }

    override fun close() {
        socket.close()
        worker.join(2_000)
    }
}
