/*
 * Copyright (C) 2026 AxionOS
 *
 * Licensed under the GNU General Public License version 3.0.
 * Rebranded as AxPair; ports the SOUNDPEATS SPP RFCOMM ANC protocol documented
 * and implemented by PairFree (see PAIRFREE_LICENSE).
 */

package com.android.systemui.qs.ax.tiles.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.SystemClock
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * AxPair driver for the common SOUNDPEATS RFCOMM control protocol (vendor 0x000A).
 *
 * QCY-built models are intentionally excluded because they do not use this SPP path.
 */
@SysUISingleton
class AxPairSppNoiseDriver
@Inject
constructor(
    @param:Application context: Context,
    @param:Background private val backgroundDispatcher: CoroutineDispatcher,
) : AxPairNoiseDriver {
    override val id: String = "axpair_soundpeats_spp"

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private val addressLocks = ConcurrentHashMap<String, Mutex>()

    override fun supportedModes(address: String, name: String): List<AxPairNoiseMode>? =
        AxPairSppNoiseModels.modes(name)

    @SuppressLint("MissingPermission")
    override suspend fun readMode(address: String, name: String): AxPairNoiseMode? =
        withContext(backgroundDispatcher) {
            withAddressLock(address) {
                val modes = AxPairSppNoiseModels.modes(name) ?: return@withAddressLock null
                val device = resolveDevice(address) ?: return@withAddressLock null
                var socket: BluetoothSocket? = null
                try {
                    val controlSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                    socket = controlSocket
                    controlSocket.connect()
                    controlSocket.outputStream.write(GET_ANC_MODE)
                    controlSocket.outputStream.flush()
                    readAncModeReply(controlSocket)?.takeIf { it in modes }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                } finally {
                    runCatching { socket?.close() }
                }
            }
        }

    /**
     * Switches to the next model-supported noise mode.
     *
     * When [knownCurrent] is already cached, writes the next mode immediately for responsive
     * tile interaction; otherwise queries live state over SPP first.
     */
    @SuppressLint("MissingPermission")
    override suspend fun cycleMode(
        address: String,
        name: String,
        knownCurrent: AxPairNoiseMode?,
    ): AxPairNoiseMode? = withContext(backgroundDispatcher) {
        withAddressLock(address) {
            val modes = AxPairSppNoiseModels.modes(name) ?: return@withAddressLock null
            val device = resolveDevice(address) ?: return@withAddressLock null
            var socket: BluetoothSocket? = null
            try {
                val controlSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket = controlSocket
                controlSocket.connect()

                val current =
                    if (knownCurrent != null && knownCurrent in modes) {
                        knownCurrent
                    } else {
                        controlSocket.outputStream.write(GET_ANC_MODE)
                        controlSocket.outputStream.flush()
                        readAncModeReply(controlSocket)?.takeIf { it in modes }
                            ?: return@withAddressLock null
                    }

                val next = modes[(modes.indexOf(current) + 1) % modes.size]
                controlSocket.outputStream.write(buildSetModeFrame(next.protocolCode))
                controlSocket.outputStream.flush()
                delay(WRITE_SETTLE_MS)
                next
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveDevice(address: String) =
        try {
            adapter?.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        }

    private suspend fun <T> withAddressLock(address: String, block: suspend () -> T): T =
        addressLocks.computeIfAbsent(address) { Mutex() }.withLock { block() }

    /**
     * Reads framed SPP responses until an ANC mode reply (vendor 0x000A, cmd 0x8310) arrives
     * or [READ_TIMEOUT_MS] elapses. Resyncs on SOF (0xFF) and ignores the frame version byte
     * because some models reply with 0x03 while the phone sends 0x04.
     */
    private suspend fun readAncModeReply(socket: BluetoothSocket): AxPairNoiseMode? {
        val input = socket.inputStream
        val buffer = ArrayList<Byte>(32)
        val scratch = ByteArray(64)
        val deadline = SystemClock.elapsedRealtime() + READ_TIMEOUT_MS

        while (SystemClock.elapsedRealtime() < deadline) {
            val available = input.available()
            if (available > 0) {
                val count = input.read(scratch, 0, minOf(scratch.size, available))
                if (count < 0) return null
                for (i in 0 until count) {
                    buffer += scratch[i]
                }

                while (buffer.isNotEmpty()) {
                    if (buffer[0] != SOF_BYTE) {
                        buffer.removeAt(0)
                        continue
                    }
                    if (buffer.size < HEADER_SIZE) break
                    val expectedSize = HEADER_SIZE + (buffer[3].toInt() and 0xFF)
                    if (buffer.size < expectedSize) break

                    val frame = ByteArray(expectedSize) { buffer[it] }
                    repeat(expectedSize) { buffer.removeAt(0) }
                    parseAncMode(frame)?.let { return it }
                }
            } else {
                delay(READ_POLL_MS)
            }
        }
        return null
    }

    private fun parseAncMode(reply: ByteArray): AxPairNoiseMode? {
        if (reply.size < 10) return null
        if (reply[4] != 0x00.toByte() || reply[5] != VENDOR_MAIN_LO) return null
        if (reply[6] != CMD_GET_ANC_REPLY_HI || reply[7] != CMD_GET_ANC_REPLY_LO) return null
        if (reply[8] != STATUS_OK) return null
        return AxPairNoiseMode.fromProtocolCode(reply[9].toInt() and 0xFF)
    }

    private fun buildSetModeFrame(value: Int): ByteArray =
        byteArrayOf(
            SOF_BYTE,
            FRAME_VERSION,
            0x00,
            0x01,
            0x00,
            VENDOR_MAIN_LO,
            0x03,
            CMD_SET_ANC_LO,
            value.toByte(),
        )

    private companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val SOF_BYTE: Byte = 0xFF.toByte()
        const val FRAME_VERSION: Byte = 0x04
        const val HEADER_SIZE = 8
        const val VENDOR_MAIN_LO: Byte = 0x0A
        const val CMD_GET_ANC_REPLY_HI: Byte = 0x83.toByte()
        const val CMD_GET_ANC_REPLY_LO: Byte = 0x10
        const val CMD_SET_ANC_LO: Byte = 0x11
        const val STATUS_OK: Byte = 0x00
        val GET_ANC_MODE = byteArrayOf(
            SOF_BYTE,
            FRAME_VERSION,
            0x00,
            0x00,
            0x00,
            VENDOR_MAIN_LO,
            0x03,
            CMD_GET_ANC_REPLY_LO,
        )
        const val READ_TIMEOUT_MS = 2_000L
        const val READ_POLL_MS = 20L
        const val WRITE_SETTLE_MS = 50L
    }
}
