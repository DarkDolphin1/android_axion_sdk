/*
 * Copyright (C) 2026 AxionOS
 *
 * Licensed under the GNU General Public License version 3.0.
 * Rebranded as AxPair; ports the Nothing and CMF RFCOMM ANC protocol documented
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
 * AxPair driver for Nothing and CMF audio devices over RFCOMM.
 *
 * Implements framing, optional CRC-16/MODBUS, tolerant receive parsing for models
 * with non-conforming firmware CRCs, protocol activation retry, and noise-mode
 * read/write commands (`C01E` / `F00F`).
 */
@SysUISingleton
class AxPairNothingNoiseDriver
@Inject
constructor(
    @param:Application context: Context,
    @param:Background private val backgroundDispatcher: CoroutineDispatcher,
) : AxPairNoiseDriver {
    override val id: String = "axpair_nothing_spp"

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private val addressLocks = ConcurrentHashMap<String, Mutex>()
    private val fsnByAddress = ConcurrentHashMap<String, Int>()
    private val lastAncLevelByAddress = ConcurrentHashMap<String, Int>()

    override fun supportedModes(address: String, name: String): List<AxPairNoiseMode>? =
        AxPairNothingNoiseModels.modes(name)

    @SuppressLint("MissingPermission")
    override suspend fun readMode(address: String, name: String): AxPairNoiseMode? =
        withContext(backgroundDispatcher) {
            withAddressLock(address) {
                val spec = AxPairNothingNoiseModels.spec(name) ?: return@withAddressLock null
                val device = resolveDevice(address) ?: return@withAddressLock null
                var socket: BluetoothSocket? = null
                try {
                    val controlSocket = device.createRfcommSocketToServiceRecord(NOTHING_UUID)
                    socket = controlSocket
                    controlSocket.connect()
                    val parser = FrameParser()

                    if (spec.activate) {
                        writeFrame(controlSocket, address, spec.useCrc, CMD_GET_PROTOCOL_VERSION)
                        delay(WRITE_SETTLE_MS)
                    }

                    writeFrame(
                        controlSocket,
                        address,
                        spec.useCrc,
                        CMD_GET_NOISE_REDUCTION,
                        NOISE_GROUPS,
                    )
                    readNoiseModeWithActivation(
                        socket = controlSocket,
                        address = address,
                        spec = spec,
                        parser = parser,
                    )?.takeIf { it in spec.modes }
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
    override suspend fun cycleMode(
        address: String,
        name: String,
        knownCurrent: AxPairNoiseMode?,
    ): AxPairNoiseMode? = withContext(backgroundDispatcher) {
        withAddressLock(address) {
            val spec = AxPairNothingNoiseModels.spec(name) ?: return@withAddressLock null
            val device = resolveDevice(address) ?: return@withAddressLock null
            var socket: BluetoothSocket? = null
            try {
                val controlSocket = device.createRfcommSocketToServiceRecord(NOTHING_UUID)
                socket = controlSocket
                controlSocket.connect()
                val parser = FrameParser()

                val current =
                    if (knownCurrent != null && knownCurrent in spec.modes) {
                        knownCurrent
                    } else {
                        if (spec.activate) {
                            writeFrame(controlSocket, address, spec.useCrc, CMD_GET_PROTOCOL_VERSION)
                            delay(WRITE_SETTLE_MS)
                        }
                        writeFrame(
                            controlSocket,
                            address,
                            spec.useCrc,
                            CMD_GET_NOISE_REDUCTION,
                            NOISE_GROUPS,
                        )
                        readNoiseModeWithActivation(
                            socket = controlSocket,
                            address = address,
                            spec = spec,
                            parser = parser,
                        )?.takeIf { it in spec.modes } ?: return@withAddressLock null
                    }

                val next = spec.modes[(spec.modes.indexOf(current) + 1) % spec.modes.size]
                val modeByte = encodeNoiseMode(address, spec, next)
                writeFrame(
                    controlSocket,
                    address,
                    spec.useCrc,
                    CMD_SET_NOISE_REDUCTION,
                    NOISE_TYPE_MODE,
                    modeByte,
                    0,
                )

                val ack =
                    readMatchingFrame(controlSocket, parser, ACK_TIMEOUT_MS) { frame ->
                        frame.answers == CMD_SET_NOISE_REDUCTION
                    }
                if (ack != null && ack.responseCode == RESPONSE_NOT_ACTIVATED) {
                    writeFrame(controlSocket, address, spec.useCrc, CMD_SET_PROTOCOL_ACTIVATED)
                    delay(WRITE_SETTLE_MS)
                    writeFrame(
                        controlSocket,
                        address,
                        spec.useCrc,
                        CMD_SET_NOISE_REDUCTION,
                        NOISE_TYPE_MODE,
                        modeByte,
                        0,
                    )
                    val retryAck =
                        readMatchingFrame(controlSocket, parser, ACK_TIMEOUT_MS) { frame ->
                            frame.answers == CMD_SET_NOISE_REDUCTION
                        }
                    if (retryAck != null && !retryAck.ok) {
                        return@withAddressLock null
                    }
                } else if (ack != null && !ack.ok) {
                    return@withAddressLock null
                }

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

    private suspend fun readNoiseModeWithActivation(
        socket: BluetoothSocket,
        address: String,
        spec: AxPairNothingNoiseModels.Spec,
        parser: FrameParser,
    ): AxPairNoiseMode? {
        var activationSent = false
        val deadline = SystemClock.elapsedRealtime() + READ_TIMEOUT_MS

        while (SystemClock.elapsedRealtime() < deadline) {
            val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            val frame =
                readMatchingFrame(socket, parser, remaining) { candidate ->
                    candidate.command == EVENT_NOISE_CHANGED ||
                        candidate.answers == CMD_GET_NOISE_REDUCTION ||
                        candidate.responseCode == RESPONSE_NOT_ACTIVATED
                } ?: return null

            if (!frame.ok) {
                if (frame.responseCode == RESPONSE_NOT_ACTIVATED && !activationSent) {
                    activationSent = true
                    writeFrame(socket, address, spec.useCrc, CMD_SET_PROTOCOL_ACTIVATED)
                    delay(WRITE_SETTLE_MS)
                    writeFrame(
                        socket,
                        address,
                        spec.useCrc,
                        CMD_GET_NOISE_REDUCTION,
                        NOISE_GROUPS,
                    )
                    continue
                }
                if (frame.answers == CMD_GET_NOISE_REDUCTION) return null
                continue
            }

            if (frame.command == EVENT_NOISE_CHANGED || frame.answers == CMD_GET_NOISE_REDUCTION) {
                parseNoisePayload(address, frame.payload)?.let { return it }
            }
        }
        return null
    }

    private fun parseNoisePayload(address: String, payload: ByteArray): AxPairNoiseMode? {
        var mode: AxPairNoiseMode? = null
        val groupCount = payload.size / 3
        for (i in 0 until groupCount) {
            val type = payload[i * 3].toInt() and 0xFF
            val value = payload[i * 3 + 1].toInt() and 0xFF
            when (type) {
                NOISE_TYPE_MODE -> {
                    when (value) {
                        MODE_OFF -> mode = AxPairNoiseMode.OFF
                        MODE_TRANSPARENCY -> mode = AxPairNoiseMode.TRANSPARENCY
                        in ANC_LEVEL_CODES -> {
                            lastAncLevelByAddress[address] = value
                            mode = AxPairNoiseMode.ANC
                        }
                    }
                }
                NOISE_TYPE_LEVEL -> {
                    if (value in ANC_LEVEL_CODES) {
                        lastAncLevelByAddress[address] = value
                    }
                }
            }
        }
        return mode
    }

    private fun encodeNoiseMode(
        address: String,
        spec: AxPairNothingNoiseModels.Spec,
        mode: AxPairNoiseMode,
    ): Int =
        when (mode) {
            AxPairNoiseMode.OFF -> MODE_OFF
            AxPairNoiseMode.TRANSPARENCY -> MODE_TRANSPARENCY
            AxPairNoiseMode.ANC ->
                lastAncLevelByAddress[address]?.takeIf { it in spec.ancLevels }
                    ?: spec.ancLevels.first()
        }

    private suspend fun readMatchingFrame(
        socket: BluetoothSocket,
        parser: FrameParser,
        timeoutMs: Long,
        predicate: (Frame) -> Boolean,
    ): Frame? {
        val input = socket.inputStream
        val scratch = ByteArray(128)
        val deadline = SystemClock.elapsedRealtime() + timeoutMs

        while (SystemClock.elapsedRealtime() < deadline) {
            val available = input.available()
            if (available > 0) {
                val count = input.read(scratch, 0, minOf(scratch.size, available))
                if (count < 0) return null
                val frames = parser.feed(scratch.copyOf(count))
                for (frame in frames) {
                    if (predicate(frame)) return frame
                }
            } else {
                delay(READ_POLL_MS)
            }
        }
        return null
    }

    private fun writeFrame(
        socket: BluetoothSocket,
        address: String,
        useCrc: Boolean,
        command: Int,
        vararg payload: Int,
    ) {
        val bytes =
            buildFrame(
                command = command,
                payload = ByteArray(payload.size) { payload[it].toByte() },
                useCrc = useCrc,
                fsn = nextFsn(address),
            )
        socket.outputStream.write(bytes)
        socket.outputStream.flush()
    }

    private fun nextFsn(address: String): Int {
        var result = 0
        fsnByAddress.compute(address) { _, prev ->
            val current = prev ?: 0
            result = current
            if (current + 1 >= FSN_WRAP) 0 else current + 1
        }
        return result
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

    private class Frame(
        val command: Int,
        val payload: ByteArray,
        val control: Int,
    ) {
        val responseCode: Int
            get() = control and RESPONSE_CODE_MASK

        val ok: Boolean
            get() = responseCode == 0

        val answers: Int
            get() = command or REQUEST_BIT
    }

    /**
     * Length-delimited parser for Nothing frames.
     *
     * Accepts frames whose CRC matches, as well as plausible frames with mismatched or omitted
     * CRC bytes ending at the buffer boundary or followed by another plausible header (required
     * for models such as CMF Buds 2a, Neo, and Pro 2).
     */
    private class FrameParser {
        private var buf = ByteArray(0)

        fun feed(bytes: ByteArray): List<Frame> {
            if (bytes.isEmpty()) return emptyList()
            buf += bytes
            val out = mutableListOf<Frame>()
            while (buf.isNotEmpty()) {
                val start = buf.indexOf(START_BYTE)
                if (start < 0) {
                    buf = ByteArray(0)
                    break
                }
                if (start > 0) {
                    buf = buf.copyOfRange(start, buf.size)
                }
                if (buf.size < HEADER_SIZE) break

                val control = u8(1) or (u8(2) shl 8)
                val command = u8(3) or (u8(4) shl 8)
                val length = u8(5) or (u8(6) shl 8)
                val hasCrc = (control and CRC_BIT) != 0

                if (length > MAX_PAYLOAD) {
                    skipByte()
                    continue
                }

                val plain = HEADER_SIZE + length
                var total = if (hasCrc) plain + CRC_SIZE else plain
                if (buf.size < plain) break

                if (hasCrc) {
                    val hasCrcBytes = buf.size >= total
                    val crcMatches =
                        hasCrcBytes &&
                            crc16Modbus(buf, 0, plain) == (u8(plain) or (u8(plain + 1) shl 8))
                    if (!crcMatches) {
                        if (!hasCrcBytes && !plausibleControl(control)) {
                            skipByte()
                            continue
                        }
                        if (!hasCrcBytes) break
                        if (plausibleControl(control)) {
                            when {
                                startsFrame(plain) && !startsFrame(total) -> total = plain
                                buf.size == total || startsFrame(total) -> {
                                    // Accept frame despite non-conforming firmware CRC.
                                }
                                else -> {
                                    skipByte()
                                    continue
                                }
                            }
                        } else {
                            skipByte()
                            continue
                        }
                    }
                }

                out += Frame(command = command, payload = buf.copyOfRange(HEADER_SIZE, plain), control = control)
                buf = buf.copyOfRange(total, buf.size)
            }
            return out
        }

        private fun skipByte() {
            buf = buf.copyOfRange(1, buf.size)
        }

        private fun u8(index: Int): Int = buf[index].toInt() and 0xFF

        private fun startsFrame(at: Int): Boolean =
            at + 3 <= buf.size &&
                u8(at) == (START_BYTE.toInt() and 0xFF) &&
                plausibleControl(u8(at + 1) or (u8(at + 2) shl 8))

        private fun plausibleControl(control: Int): Boolean =
            (control and UNUSED_CONTROL_BITS) == 0 &&
                ((control shr 8) and 0x0F) in DEVICE_TYPES &&
                (control and RESPONSE_CODE_MASK) <= MAX_RESPONSE_CODE
    }

    internal companion object {
        val NOTHING_UUID: UUID = UUID.fromString("AEAC4A03-DFF5-498F-843A-34487CF133EB")

        const val START_BYTE: Byte = 0x55
        const val HEADER_SIZE = 8
        const val CRC_SIZE = 2
        const val MAX_PAYLOAD = 0x0800
        const val CONTROL_SENT = 0x0160
        const val CRC_BIT = 0x20
        const val RESPONSE_CODE_MASK = 0x1F
        const val RESPONSE_NOT_ACTIVATED = 2
        const val REQUEST_BIT = 0x8000
        const val UNUSED_CONTROL_BITS = 0xF080
        const val MAX_RESPONSE_CODE = 12
        const val FSN_WRAP = 254

        val DEVICE_TYPES = setOf(1, 2, 6)
        val ANC_LEVEL_CODES = setOf(1, 2, 3, 4)

        const val CMD_GET_PROTOCOL_VERSION = 0xC001
        const val CMD_SET_PROTOCOL_ACTIVATED = 0xF001
        const val CMD_GET_NOISE_REDUCTION = 0xC01E
        const val CMD_SET_NOISE_REDUCTION = 0xF00F
        const val EVENT_NOISE_CHANGED = 0xE003

        const val NOISE_GROUPS = 3
        const val NOISE_TYPE_MODE = 1
        const val NOISE_TYPE_LEVEL = 2
        const val MODE_OFF = 5
        const val MODE_TRANSPARENCY = 7

        const val READ_TIMEOUT_MS = 2_000L
        const val ACK_TIMEOUT_MS = 600L
        const val READ_POLL_MS = 20L
        const val WRITE_SETTLE_MS = 50L

        internal fun buildFrame(
            command: Int,
            payload: ByteArray,
            useCrc: Boolean,
            fsn: Int,
        ): ByteArray {
            val control = if (useCrc) CONTROL_SENT else (CONTROL_SENT and CRC_BIT.inv())
            val head =
                byteArrayOf(
                    START_BYTE,
                    control.toByte(),
                    (control shr 8).toByte(),
                    command.toByte(),
                    (command shr 8).toByte(),
                    payload.size.toByte(),
                    (payload.size shr 8).toByte(),
                    fsn.toByte(),
                ) + payload
            if (!useCrc) return head
            val crc = crc16Modbus(head, 0, head.size)
            return head + byteArrayOf(crc.toByte(), (crc shr 8).toByte())
        }

        internal fun crc16Modbus(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): Int {
            var crc = 0xFFFF
            for (i in from until to) {
                crc = crc xor (bytes[i].toInt() and 0xFF)
                repeat(8) {
                    crc = if ((crc and 1) != 0) (crc ushr 1) xor 0xA001 else crc ushr 1
                }
            }
            return crc
        }
    }
}
