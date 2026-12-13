package com.chaer.rumeng.content

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import com.chaer.rumeng.R

internal class ShowcaseStampSound(context: Context) : AutoCloseable {
    private var pool: SoundPool? = null
    private var readySampleId = 0

    init {
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val soundPool = SoundPool.Builder()
                .setMaxStreams(1)
                .setAudioAttributes(attributes)
                .build()
            pool = soundPool
            soundPool.setOnLoadCompleteListener { source, sampleId, status ->
                if (source === pool && status == 0) {
                    readySampleId = sampleId
                }
            }
            if (soundPool.load(context, R.raw.imperial_seal_stamp, 1) == 0) {
                close()
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to load seal stamp sound", error)
            close()
        }
    }

    fun play() {
        val soundPool = pool ?: return
        val sampleId = readySampleId
        if (sampleId == 0) return

        try {
            if (soundPool.play(sampleId, 0.8f, 0.8f, 1, 0, 1f) != 0) {
                Log.i(TAG, "Seal contact sound started")
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to play seal stamp sound", error)
        }
    }

    override fun close() {
        val soundPool = pool
        pool = null
        readySampleId = 0
        try {
            soundPool?.release()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to release seal stamp sound", error)
        }
    }

    private companion object {
        const val TAG = "ShowcaseStampSound"
    }
}
