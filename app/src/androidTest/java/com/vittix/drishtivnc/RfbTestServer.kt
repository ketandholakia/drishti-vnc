package com.vittix.drishtivnc

import android.os.SystemClock
import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Collections

/**
 * Minimal RFB 3.8 test server (None authentication, Raw encoding) that runs
 * inside the instrumentation process on loopback. It records pointer
 * and key events sent by the app so tests can check what reached the server.
 */
class RfbTestServer(
    private val width: Int = 512,
    private val height: Int = 512,
) {
    data class PointerEvent(val x: Int, val y: Int, val mask: Int)
    data class KeyEvent(val keysym: Int, val down: Boolean)

    private val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = serverSocket.localPort

    private val pointerEvents = Collections.synchronizedList(mutableListOf<PointerEvent>())
    private val keyEvents = Collections.synchronizedList(mutableListOf<KeyEvent>())
    @Volatile private var client: Socket? = null
    @Volatile private var running = true
    private var thread: Thread? = null

    fun start() {
        thread = Thread({ runServer() }, "rfb-test-server").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try {
            client?.close()
        } catch (_: Throwable) {
        }
        try {
            serverSocket.close()
        } catch (_: Throwable) {
        }
        try {
            thread?.join(2000)
        } catch (_: Throwable) {
        }
    }

    fun keyEvents(): List<KeyEvent> = synchronized(keyEvents) { keyEvents.toList() }

    fun pointerEvents(): List<PointerEvent> =
        synchronized(pointerEvents) { pointerEvents.toList() }

    fun waitForNewPointerEvent(
        baseline: Int,
        timeoutMs: Long,
        predicate: (PointerEvent) -> Boolean,
    ): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            val found = synchronized(pointerEvents) {
                pointerEvents.drop(baseline).any(predicate)
            }
            if (found) return true
            if (SystemClock.uptimeMillis() >= deadline) return false
            Thread.sleep(10)
        }
    }

    private fun runServer() {
        while (running) {
            val socket = try {
                serverSocket.accept()
            } catch (_: SocketException) {
                return
            } catch (_: Throwable) {
                if (!running) return
                Thread.sleep(10)
                continue
            }
            client = socket
            try {
                handleClient(socket)
            } catch (_: EOFException) {
                // Client closed normally.
            } catch (_: SocketException) {
                // Closed by stop() or client disconnect.
            } catch (t: Throwable) {
                if (running) Log.w(TAG, "rfb session error: ${t.message}")
            } finally {
                try {
                    socket.close()
                } catch (_: Throwable) {
                }
                client = null
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 1 shl 16))

        out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
        out.flush()

        val clientVersion = ByteArray(12)
        input.readFully(clientVersion)
        if (!clientVersion.decodeToString().startsWith("RFB 003.")) return

        // One security type: None (1).
        out.writeByte(1)
        out.writeByte(1)
        out.flush()
        val selected = input.readUnsignedByte()
        if (selected != 1) return

        // RFB 3.8 still sends a SecurityResult (OK = 0) for None before the
        // client sends ClientInit (LibVNCClient waits for it).
        out.writeInt(0)
        out.flush()

        // Consume the shared-desktop flag.
        input.readUnsignedByte()

        out.writeShort(width)
        out.writeShort(height)
        out.writeByte(32) // bits-per-pixel
        out.writeByte(24) // depth
        out.writeByte(0) // little-endian
        out.writeByte(1) // true colour
        out.writeShort(255) // red max
        out.writeShort(255) // green max
        out.writeShort(255) // blue max
        out.writeByte(16) // red shift
        out.writeByte(8) // green shift
        out.writeByte(0) // blue shift
        out.write(byteArrayOf(0, 0, 0))
        val name = "drishti-test".toByteArray(Charsets.US_ASCII)
        out.writeInt(name.size)
        out.write(name)
        out.flush()

        val frame = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            val x = i % width
            val y = i / width
            frame[i * 4] = (x * 255 / width).toByte()
            frame[i * 4 + 1] = (y * 255 / height).toByte()
            frame[i * 4 + 2] = 0xC0.toByte()
            frame[i * 4 + 3] = 0
        }

        var framesSent = 0
        val scratch = ByteArray(64)
        while (running) {
            val type = input.read()
            if (type < 0) return
            when (type) {
                0 -> { // SetPixelFormat
                    input.readFully(scratch, 0, 19)
                }
                2 -> { // SetEncodings
                    input.readFully(scratch, 0, 3)
                    val count = ((scratch[1].toInt() and 0xFF) shl 8) or (scratch[2].toInt() and 0xFF)
                    skipFully(input, 4 * count)
                }
                3 -> { // FramebufferUpdateRequest
                    input.readFully(scratch, 0, 9)
                    val incremental = scratch[0].toInt() != 0
                    // Ignore requests for further frames after the first full
                    // update; the gesture test only needs a running session.
                    if (!incremental || framesSent == 0) {
                        sendFullRawFrame(out, frame)
                        framesSent++
                    }
                }
                4 -> { // KeyEvent
                    input.readFully(scratch, 0, 7)
                    var keysym = 0
                    for (i in 3..6) keysym = (keysym shl 8) or (scratch[i].toInt() and 0xFF)
                    keyEvents.add(KeyEvent(keysym, scratch[0].toInt() != 0))
                }
                5 -> { // PointerEvent
                    input.readFully(scratch, 0, 5)
                    val mask = scratch[0].toInt() and 0xFF
                    val x = ((scratch[1].toInt() and 0xFF) shl 8) or (scratch[2].toInt() and 0xFF)
                    val y = ((scratch[3].toInt() and 0xFF) shl 8) or (scratch[4].toInt() and 0xFF)
                    pointerEvents.add(PointerEvent(x, y, mask))
                }
                6 -> { // ClientCutText
                    input.readFully(scratch, 0, 3)
                    input.readFully(scratch, 0, 4)
                    val length = ((scratch[0].toInt() and 0xFF) shl 24) or
                        ((scratch[1].toInt() and 0xFF) shl 16) or
                        ((scratch[2].toInt() and 0xFF) shl 8) or
                        (scratch[3].toInt() and 0xFF)
                    skipFully(input, length)
                }
                else -> return
            }
        }
    }

    private fun sendFullRawFrame(out: DataOutputStream, frame: ByteArray) {
        out.writeByte(0) // FramebufferUpdate
        out.writeByte(0) // padding
        out.writeShort(1) // one rectangle
        out.writeShort(0)
        out.writeShort(0)
        out.writeShort(width)
        out.writeShort(height)
        out.writeInt(0) // Raw encoding
        out.write(frame)
        out.flush()
    }

    private fun skipFully(input: DataInputStream, count: Int) {
        var remaining = count
        val buf = ByteArray(1024)
        while (remaining > 0) {
            val n = input.read(buf, 0, minOf(remaining, buf.size))
            if (n < 0) throw EOFException("closed")
            remaining -= n
        }
    }

    private companion object {
        const val TAG = "RfbTestServer"
    }
}
