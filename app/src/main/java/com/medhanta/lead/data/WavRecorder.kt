package com.medhanta.lead.data

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/** Records mono 16-bit PCM at 16 kHz and returns a WAV byte array (Sarvam-friendly). */
class WavRecorder {
    private val sampleRate = 16000
    @Volatile private var recording = false
    private var worker: Thread? = null
    private val pcm = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    fun start() {
        if (recording) return
        pcm.reset()
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC, sampleRate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf
        )
        recording = true
        recorder.startRecording()
        worker = thread {
            val buf = ByteArray(minBuf)
            while (recording) {
                val n = recorder.read(buf, 0, buf.size)
                if (n > 0) pcm.write(buf, 0, n)
            }
            recorder.stop(); recorder.release()
        }
    }

    /** Stops and returns the recording as a complete WAV file. */
    fun stop(): ByteArray {
        recording = false
        worker?.join(1500)
        return wrapWav(pcm.toByteArray())
    }

    val isRecording get() = recording

    private fun wrapWav(data: ByteArray): ByteArray {
        val channels = 1; val bits = 16
        val byteRate = sampleRate * channels * bits / 8
        val out = ByteArrayOutputStream()
        fun str(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun i32(v: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        fun i16(v: Int) = out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())
        str("RIFF"); i32(36 + data.size); str("WAVE")
        str("fmt "); i32(16); i16(1); i16(channels); i32(sampleRate); i32(byteRate); i16(channels * bits / 8); i16(bits)
        str("data"); i32(data.size); out.write(data)
        return out.toByteArray()
    }
}
