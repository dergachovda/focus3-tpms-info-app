package io.github.dergachovda.focus3tpms.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bluetooth Classic (RFCOMM / SPP) transport for ELM327 / Vgate vLinker FD+ OBD-II adapters.
 * Caller is responsible for ensuring BLUETOOTH_CONNECT permission is granted on Android 12+.
 */
class BluetoothClassicTransport(
    private val device: BluetoothDevice,
    private val deviceDisplayName: String = device.address,
) : ObdTransport {

    override val name: String = deviceDisplayName

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var inputStream: InputStream? = null

    @Volatile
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
            closeQuietly()
            throw ObdTransportException("Failed to connect to Bluetooth adapter $name: ${e.message}", e)
        }
    }

    override suspend fun sendCommand(command: String, timeoutMillis: Long): String =
        withContext(Dispatchers.IO) {
            val activeSocket = socket
            val out = outputStream
            val input = inputStream
            if (activeSocket == null || out == null || input == null || !activeSocket.isConnected) {
                closeQuietly()
                throw ObdDisconnectedException("Not connected to $name")
            }

            coroutineScope {
                val timedOut = AtomicBoolean(false)
                val watchdog = launch {
                    delay(timeoutMillis)
                    timedOut.set(true)
                    // Close the underlying socket so a blocked InputStream.read() unblocks promptly.
                    runCatching { activeSocket.close() }
                }

                try {
                    // Drain any leftover bytes before sending a new command
                    while (input.available() > 0) {
                        input.read()
                    }

                    val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
                    out.write(payload)
                    out.flush()

                    readUntilPrompt(input)
                } catch (e: CancellationException) {
                    runCatching { activeSocket.close() }
                    throw e
                } catch (e: ObdDisconnectedException) {
                    closeQuietly()
                    throw e
                } catch (e: IOException) {
                    closeQuietly()
                    if (timedOut.get()) {
                        throw ObdTimeoutException(
                            "Command '$command' timed out after ${timeoutMillis}ms on $name",
                            e,
                        )
                    } else {
                        throw ObdDisconnectedException(
                            "Bluetooth connection lost ($name) during '$command': ${e.message}",
                            e,
                        )
                    }
                } catch (e: Exception) {
                    closeQuietly()
                    throw ObdTransportException("Command '$command' failed on $name: ${e.message}", e)
                } finally {
                    watchdog.cancel()
                }
            }
        }

    private fun readUntilPrompt(input: InputStream): String {
        val buffer = StringBuilder()
        while (true) {
            val byteRead = input.read()
            if (byteRead == -1) {
                throw ObdDisconnectedException("Bluetooth stream closed by adapter $name")
            }
            val ch = byteRead.toChar()
            if (ch == '>') {
                return buffer.toString().trim()
            }
            buffer.append(ch)
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        closeQuietly()
    }

    private fun closeQuietly() {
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
