package com.stormvr.app.vrroom

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.SystemClock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * MICROFONE do celular -> PC (KbtAudioHeader + PCM 16 bits, 48 kHz mono, blocos de 10 ms, UDP 5561).
 * No PC o stormvr_mic.exe (aberto junto com o SteamVR) toca no VB-CABLE, que vira o microfone dos jogos e do Discord.
 *
 * Usa a fonte MIC (não VOICE_COMMUNICATION): ela não é "sensível à privacidade" no Android 10+, então os COMANDOS DE VOZ
 * (SpeechRecognizer do Google) continuam ouvindo ao mesmo tempo. Supressão de ruído / eco ligadas quando o aparelho tem.
 */
class MicStreamer(private val host: String) {
    @Volatile var running = false
        private set
    @Volatile var sent = 0L
        private set
    @Volatile var lastError = ""
        private set
    /** Nível de 0 a 1 do último bloco (para mostrar um medidor). */
    @Volatile var level = 0f
        private set
    @Volatile var muted = false

    private var th: Thread? = null

    fun start() {
        if (running) return
        running = true
        th = Thread({ loop() }, "StormVR-Mic").also { it.priority = Thread.MAX_PRIORITY; it.start() }
    }

    fun stop() {
        running = false
        th?.interrupt()
        th = null
    }

    @SuppressLint("MissingPermission")   // a Sala VR pede RECORD_AUDIO antes de ligar
    private fun loop() {
        val rate = 48000
        val block = 480                                              // 10 ms
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        var rec: AudioRecord? = null
        var sock: DatagramSocket? = null
        val effects = ArrayList<android.media.audiofx.AudioEffect>()
        try {
            rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, block * 2 * 8))
            if (rec.state != AudioRecord.STATE_INITIALIZED) { lastError = "microfone indisponível"; return }
            val sid = rec.audioSessionId
            try { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(sid)?.let { it.enabled = true; effects.add(it) } } catch (_: Exception) {}
            try { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(sid)?.let { it.enabled = true; effects.add(it) } } catch (_: Exception) {}
            try { if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sid)?.let { it.enabled = true; effects.add(it) } } catch (_: Exception) {}
            val addr = InetAddress.getByName(host)
            sock = DatagramSocket().also { it.trafficClass = 0x10 }
            val session = (System.nanoTime() and 0x7fffffff).toInt() or 1
            val pcm = ShortArray(block)
            val buf = ByteBuffer.allocate(HEADER + block * 2).order(ByteOrder.LITTLE_ENDIAN)
            var seq = 0
            rec.startRecording()
            while (running) {
                var got = 0
                while (got < block && running) {
                    val n = rec.read(pcm, got, block - got)
                    if (n < 0) { lastError = "erro de leitura do microfone ($n)"; return }
                    got += n
                }
                if (!running) break
                var peak = 0
                for (v in pcm) { val a = if (v < 0) -v.toInt() else v.toInt(); if (a > peak) peak = a }
                level = peak / 32768f
                if (muted) java.util.Arrays.fill(pcm, 0.toShort())
                buf.clear()
                buf.putInt(MAGIC); buf.putInt(session); buf.putInt(seq++)
                buf.putLong(SystemClock.elapsedRealtimeNanos() / 1000L)
                buf.putInt(rate); buf.putShort(block.toShort()); buf.put(1); buf.put(0)
                for (v in pcm) buf.putShort(v)
                sock.send(DatagramPacket(buf.array(), buf.position(), addr, PORT))
                sent++
            }
        } catch (e: Exception) {
            lastError = "${e.javaClass.simpleName}: ${e.message ?: ""}"
        } finally {
            try { rec?.stop() } catch (_: Exception) {}
            try { rec?.release() } catch (_: Exception) {}
            for (fx in effects) try { fx.release() } catch (_: Exception) {}
            try { sock?.close() } catch (_: Exception) {}
            running = false
        }
    }

    companion object {
        const val MAGIC = 0x31415453            // "STA1" (KBT_AUDIO_MAGIC)
        const val PORT = 5561                   // KBT_PORT_AUDIO
        const val HEADER = 28                   // sizeof(KbtAudioHeader)
    }
}
