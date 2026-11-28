package com.naseem.mazda6smart.vehicle

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import com.naseem.mazda6.core.obd.ElmTransport
import java.io.IOException
import java.util.UUID

/** ELM327 over Bluetooth Classic (SPP). Responses are read until the '>' prompt with a timeout. */
class BluetoothElmTransport private constructor(private val socket: BluetoothSocket) : ElmTransport {

    private val input = socket.inputStream
    private val output = socket.outputStream

    @Synchronized
    override fun exchange(command: String): String {
        // drop stale bytes from a previous timed-out answer
        while (input.available() > 0) input.read()
        output.write("$command\r".toByteArray(Charsets.US_ASCII))
        output.flush()
        val timeoutMs = if (command == "ATZ") 5_000L else 4_000L
        val deadline = System.currentTimeMillis() + timeoutMs
        val sb = StringBuilder()
        while (true) {
            if (input.available() > 0) {
                val b = input.read()
                if (b < 0) throw IOException("Connection closed")
                val c = b.toChar()
                if (c == '>') break
                if (c != '\u0000') sb.append(c)
                if (sb.length > 8192) break
            } else {
                if (System.currentTimeMillis() > deadline) throw IOException("Timeout: $command")
                try { Thread.sleep(5) } catch (e: InterruptedException) { throw IOException("Interrupted") }
            }
        }
        return sb.toString().trim()
    }

    override fun close() {
        try { socket.close() } catch (e: IOException) { }
    }

    companion object {
        private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        /** Connects (blocking). Tries the secure socket first, then the insecure one used by many cheap clones. */
        @SuppressLint("MissingPermission")
        @Throws(IOException::class)
        fun connect(device: BluetoothDevice): BluetoothElmTransport {
            val first = try {
                device.createRfcommSocketToServiceRecord(SPP).also { it.connect() }
            } catch (e: IOException) {
                null
            }
            val socket = first ?: device.createInsecureRfcommSocketToServiceRecord(SPP).also { it.connect() }
            return BluetoothElmTransport(socket)
        }
    }
}
