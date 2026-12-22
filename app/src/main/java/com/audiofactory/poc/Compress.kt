package com.audiofactory.poc

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import java.io.File
import java.nio.ByteOrder
import java.util.ArrayDeque

object Compress {
    class Opt(val opus: Boolean, val kbps: Int, val mono: Boolean)

    private fun hasEncoder(mime: String): Boolean = try {
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.any { ci ->
            ci.isEncoder && ci.supportedTypes.any { it.equals(mime, true) }
        }
    } catch (e: Exception) {
        false
    }

    fun opusOk(): Boolean = Build.VERSION.SDK_INT >= 29 && hasEncoder("audio/opus")
    fun aacOk(): Boolean = hasEncoder("audio/mp4a-latm")

    fun duration(f: File): Long {
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(f.absolutePath)
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            try {
                m.release()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    fun estimate(durMs: Long, kbps: Int): Long = (durMs / 1000.0 * kbps * 1000 / 8 * 1.04).toLong()

    private class Pcm {
        private val q = ArrayDeque<ShortArray>()
        private var off = 0
        var size = 0
            private set

        fun add(a: ShortArray) {
            if (a.isNotEmpty()) {
                q.add(a)
                size += a.size
            }
        }

        fun take(dst: ShortArray, max: Int): Int {
            var n = 0
            while (n < max && q.isNotEmpty()) {
                val h = q.peek()!!
                val c = minOf(max - n, h.size - off)
                System.arraycopy(h, off, dst, n, c)
                n += c
                off += c
                size -= c
                if (off >= h.size) {
                    q.poll()
                    off = 0
                }
            }
            return n
        }
    }

    private class Resampler(inRate: Int, outRate: Int, private val ch: Int) {
        private val step = inRate.toDouble() / outRate
        private var x = 0.0
        private var prev: ShortArray? = null

        fun process(inp: ShortArray): ShortArray {
            val n = inp.size / ch
            if (n == 0) return ShortArray(0)
            val p = prev ?: inp.copyOfRange(0, ch)
            val out = ShortArray(((n - x) / step).toInt() * ch + 4 * ch)
            var cnt = 0
            while (x < n) {
                val i = x.toInt()
                val fr = x - i
                for (c in 0 until ch) {
                    val a = if (i == 0) p[c].toInt() else inp[(i - 1) * ch + c].toInt()
                    val b = inp[i * ch + c].toInt()
                    out[cnt++] = (a * (1.0 - fr) + b * fr).toInt().toShort()
                }
                x += step
            }
            x -= n
            prev = inp.copyOfRange((n - 1) * ch, n * ch)
            return out.copyOf(cnt)
        }
    }

    private fun makeEncoder(o: Opt, rate: Int, ch: Int): MediaCodec {
        val mime = if (o.opus) "audio/opus" else "audio/mp4a-latm"
        val f = MediaFormat.createAudioFormat(mime, rate, ch)
        f.setInteger(MediaFormat.KEY_BIT_RATE, o.kbps * 1000)
        if (!o.opus) f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        val e = MediaCodec.createEncoderByType(mime)
        e.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        e.start()
        return e
    }

    fun encode(src: File, dst: File, o: Opt, cancel: () -> Boolean, prog: (Float) -> Unit): String? {
        var ext: MediaExtractor? = null
        var dec: MediaCodec? = null
        var en: MediaCodec? = null
        var mux: MediaMuxer? = null
        var muxStarted = false
        try {
            val ex = MediaExtractor()
            ext = ex
            ex.setDataSource(src.absolutePath)
            var ti = -1
            var inFmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    ti = i
                    inFmt = f
                    break
                }
            }
            if (ti < 0 || inFmt == null) return "لا يوجد مسار صوتي"
            ex.selectTrack(ti)
            val durUs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) inFmt.getLong(MediaFormat.KEY_DURATION) else 0L
            val dc = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME)!!)
            dec = dc
            dc.configure(inFmt, null, null, 0)
            dc.start()
            val mx = MediaMuxer(
                dst.absolutePath,
                if (o.opus) MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )
            mux = mx

            val bi = MediaCodec.BufferInfo()
            val ebi = MediaCodec.BufferInfo()
            val pcm = Pcm()
            var rs: Resampler? = null
            var inRate = 0
            var inCh = 0
            var outCh = 0
            var outRate = 0
            var pcmEnc = AudioFormat.ENCODING_PCM_16BIT
            var inputDone = false
            var decDone = false
            var encInDone = false
            var encDone = false
            var pts = 0L
            var track = -1
            var tmpBuf = ShortArray(0)

            while (!encDone) {
                if (cancel()) return "أُوقف"
                var worked = false

                if (!inputDone) {
                    val ii = dc.dequeueInputBuffer(0)
                    if (ii >= 0) {
                        val buf = dc.getInputBuffer(ii)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            dc.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dc.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                        worked = true
                    }
                }

                if (!decDone && pcm.size < 400000) {
                    val oi = dc.dequeueOutputBuffer(bi, 0)
                    var fmtNow: MediaFormat? = null
                    if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        fmtNow = dc.outputFormat
                        worked = true
                    } else if (oi >= 0 && en == null) {
                        fmtNow = dc.getOutputFormat(oi)
                    }
                    if (fmtNow != null) {
                        val r = fmtNow.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val c = fmtNow.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEnc = if (fmtNow.containsKey(MediaFormat.KEY_PCM_ENCODING)) fmtNow.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        else AudioFormat.ENCODING_PCM_16BIT
                        if (pcmEnc != AudioFormat.ENCODING_PCM_16BIT && pcmEnc != AudioFormat.ENCODING_PCM_FLOAT) {
                            return "تنسيق PCM غير مدعوم"
                        }
                        if (en == null) {
                            inRate = r
                            inCh = c
                            outCh = if (o.mono || inCh == 1 || (!o.opus && o.kbps < 64)) 1 else 2
                            outRate = if (o.opus) 48000
                            else if (inRate in intArrayOf(16000, 22050, 24000, 32000, 44100, 48000)) inRate
                            else 44100
                            rs = if (inRate == outRate) null else Resampler(inRate, outRate, outCh)
                            en = makeEncoder(o, outRate, outCh)
                        } else if (r != inRate || c != inCh) {
                            return "تغيّر تنسيق الصوت أثناء الفك"
                        }
                    }
                    if (oi >= 0) {
                        if (bi.size > 0) {
                            val bb = dc.getOutputBuffer(oi)!!
                            bb.position(bi.offset)
                            bb.limit(bi.offset + bi.size)
                            bb.order(ByteOrder.nativeOrder())
                            val shorts: ShortArray
                            if (pcmEnc == AudioFormat.ENCODING_PCM_FLOAT) {
                                val fb = bb.asFloatBuffer()
                                shorts = ShortArray(fb.remaining())
                                for (k in shorts.indices) {
                                    val v = fb.get() * 32767f
                                    shorts[k] = (if (v > 32767f) 32767f else if (v < -32768f) -32768f else v).toInt().toShort()
                                }
                            } else {
                                val sb = bb.asShortBuffer()
                                shorts = ShortArray(sb.remaining())
                                sb.get(shorts)
                            }
                            val frames = shorts.size / inCh
                            val conv = ShortArray(frames * outCh)
                            if (outCh == 1) {
                                if (inCh == 1) {
                                    System.arraycopy(shorts, 0, conv, 0, frames)
                                } else {
                                    for (f in 0 until frames) {
                                        var s = 0
                                        for (c in 0 until inCh) s += shorts[f * inCh + c]
                                        conv[f] = (s / inCh).toShort()
                                    }
                                }
                            } else if (inCh == 2) {
                                System.arraycopy(shorts, 0, conv, 0, frames * 2)
                            } else {
                                for (f in 0 until frames) {
                                    conv[2 * f] = shorts[f * inCh]
                                    conv[2 * f + 1] = shorts[f * inCh + 1]
                                }
                            }
                            val r2 = rs
                            pcm.add(if (r2 != null) r2.process(conv) else conv)
                            if (durUs > 0) prog((bi.presentationTimeUs.toFloat() / durUs).coerceIn(0f, 1f))
                        }
                        if ((bi.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) decDone = true
                        dc.releaseOutputBuffer(oi, false)
                        worked = true
                    }
                }

                val e = en
                if (e != null) {
                    if (!encInDone && (pcm.size > 0 || decDone)) {
                        val ei = e.dequeueInputBuffer(0)
                        if (ei >= 0) {
                            val ib = e.getInputBuffer(ei)!!
                            ib.clear()
                            val cap = ib.capacity() / 2 / outCh * outCh
                            if (tmpBuf.size < cap) tmpBuf = ShortArray(cap)
                            val got = pcm.take(tmpBuf, cap)
                            if (got == 0) {
                                e.queueInputBuffer(ei, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                encInDone = true
                            } else {
                                ib.order(ByteOrder.nativeOrder())
                                ib.asShortBuffer().put(tmpBuf, 0, got)
                                e.queueInputBuffer(ei, 0, got * 2, pts, 0)
                                pts += (got / outCh) * 1000000L / outRate
                            }
                            worked = true
                        }
                    }
                    val eo = e.dequeueOutputBuffer(ebi, 0)
                    if (eo == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = mx.addTrack(e.outputFormat)
                        mx.start()
                        muxStarted = true
                        worked = true
                    } else if (eo >= 0) {
                        if ((ebi.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) ebi.size = 0
                        if (ebi.size > 0 && muxStarted) {
                            val ob = e.getOutputBuffer(eo)!!
                            ob.position(ebi.offset)
                            ob.limit(ebi.offset + ebi.size)
                            mx.writeSampleData(track, ob, ebi)
                        }
                        e.releaseOutputBuffer(eo, false)
                        if ((ebi.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) encDone = true
                        worked = true
                    }
                }
                if (!worked) Thread.sleep(2)
            }
            if (!muxStarted) return "المرمّز لم ينتج بيانات"
            return null
        } catch (t: Throwable) {
            dst.delete()
            return t.toString()
        } finally {
            try {
                if (muxStarted) mux?.stop()
            } catch (e: Exception) {
                // ignore
            }
            try {
                mux?.release()
            } catch (e: Exception) {
                // ignore
            }
            try {
                en?.stop()
            } catch (e: Exception) {
                // ignore
            }
            try {
                en?.release()
            } catch (e: Exception) {
                // ignore
            }
            try {
                dec?.stop()
            } catch (e: Exception) {
                // ignore
            }
            try {
                dec?.release()
            } catch (e: Exception) {
                // ignore
            }
            try {
                ext?.release()
            } catch (e: Exception) {
                // ignore
            }
        }
    }
}
