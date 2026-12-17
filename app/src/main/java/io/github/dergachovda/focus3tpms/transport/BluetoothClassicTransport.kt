package io.github.dergachovda.focus3tpms.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Bluetooth Classic (RFCOMM / SPP) transport for ELM327 / Vgate vLinker FD+ OBD-II adapters.
 * Caller is responsible for ensuring BLUETOOTH_CONNECT permission is granted on Android 12+.
 */
class BluetoothClassicTransport(
    private val device: BluetoothDevice,
    private val deviceDisplayName: String = device.address,
) : ObdTransport {

    override val name: String = deviceDisplayName

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null

    override val isConnected: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        disconnect()
        try {
            val rfcommSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            rfcommSocket.connect()
            socket = rfcommSocket
            inputStream = rfcommSocket.inputStream
            outputStream = rfcommSocket.outputStream
        } catch (e: SecurityException) {
            throw ObdTransportException("Missing Bluetooth permission to connect to $name", e)
        } catch (e: IOException) {
            disconnect()
            throw ObdTransportException("Failed to connect to Bluetooth adapter $name: ${e.message}", e)
        }
    }

    override suspend fun sendCommand(command: String, timeoutMillis: Long): String =
        withContext(Dispatchers.IO) {
            val out = outputStream ?: throw ObdTransportException("Not connected to $name")
            val input = inputStream ?: throw ObdTransportException("Not connected to $name")

            try {
                // Drain any leftover bytes before sending a new command
                while (input.available() > 0) {
                    input.read()
                }

                val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
                out.write(payload)
                out.flush()

                withTimeout(timeoutMillis) {
                    readUntilPrompt(input)
                }
            } catch (e: ObdTransportException) {
                throw e
            } catch (e: Exception) {
                throw ObdTransportException("Command '$command' failed: ${e.message}", e)
            }
        }

    private fun readUntilPrompt(input: InputStream): String {
        val buffer = StringBuilder()
        while (true) {
            val byteRead = input.read()
            if (byteRead == -1) {
                throw ObdTransportException("Bluetooth stream closed by adapter $name")
            }
            val ch = byteRead.toChar()
            if (ch == '>') {
                return buffer.toString().trim()
            }
            buffer.append(ch)
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        inputStream = null
        outputStream = null
        socket = null
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
