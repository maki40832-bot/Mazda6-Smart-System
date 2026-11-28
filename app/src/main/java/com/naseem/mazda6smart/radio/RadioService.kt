package com.naseem.mazda6smart.radio

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.naseem.mazda6smart.App
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.ui.RadioActivity
import org.json.JSONObject

/** Internet radio player. Exposes a media session so steering-wheel / head-unit media buttons work. */
class RadioService : Service(), AudioManager.OnAudioFocusChangeListener {

    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private lateinit var audio: AudioManager
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        session = MediaSession(this, "Mazda6Radio").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { Favorites.last(this@RadioService)?.let { play(it) } }
                override fun onPause() { pause() }
                override fun onStop() { stopAll() }
                override fun onSkipToNext() { skip(1) }
                override fun onSkipToPrevious() { skip(-1) }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        foreground(RadioHub.station?.name ?: getString(R.string.radio_title))
        when (intent?.action) {
            ACTION_PLAY -> intent.getStringExtra(EXTRA_STATION)?.let { play(Station.fromJson(JSONObject(it))) }
            ACTION_TOGGLE -> if (RadioHub.status == RadioStatus.PLAYING || RadioHub.status == RadioStatus.BUFFERING) pause()
                else (RadioHub.station ?: Favorites.last(this))?.let { play(it) }
            ACTION_NEXT -> skip(1)
            ACTION_PREV -> skip(-1)
            ACTION_STOP -> stopAll()
        }
        return START_NOT_STICKY
    }

    private fun foreground(text: String) {
        val pi = PendingIntent.getActivity(this, 1, Intent(this, RadioActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, App.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_radio).setContentTitle(getString(R.string.radio_title)).setContentText(text)
            .setContentIntent(pi).setOngoing(true).build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, 8, n, type)
    }

    private fun play(s: Station) {
        Favorites.setLast(this, s)
        releasePlayer()
        if (!requestFocus()) { RadioHub.set(s, RadioStatus.ERROR); return }
        RadioHub.set(s, RadioStatus.BUFFERING)
        foreground(s.name)
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(s.url)
                setOnPreparedListener { it.start(); RadioHub.set(s, RadioStatus.PLAYING); state(PlaybackState.STATE_PLAYING) }
                setOnErrorListener { _, _, _ -> RadioHub.set(s, RadioStatus.ERROR); state(PlaybackState.STATE_ERROR); true }
                prepareAsync()
            }
        } catch (e: Exception) {
            RadioHub.set(s, RadioStatus.ERROR)
        }
    }

    private fun pause() {
        try { player?.pause() } catch (e: Exception) { }
        RadioHub.set(RadioHub.station, RadioStatus.PAUSED)
        state(PlaybackState.STATE_PAUSED)
    }

    private fun skip(dir: Int) {
        val favs = Favorites.all(this)
        if (favs.isEmpty()) return
        val i = favs.indexOfFirst { it.url == RadioHub.station?.url }
        play(favs[((if (i < 0) 0 else i + dir) % favs.size + favs.size) % favs.size])
    }

    private fun state(s: Int) {
        session?.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
            .setState(s, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
    }

    private fun requestFocus(): Boolean {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener(this).build()
        focus = req
        return audio.requestAudioFocus(req) != AudioManager.AUDIOFOCUS_REQUEST_FAILED
    }

    override fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> player?.setVolume(0.3f, 0.3f)
            AudioManager.AUDIOFOCUS_GAIN -> player?.setVolume(1f, 1f)
        }
    }

    private fun releasePlayer() {
        try { player?.release() } catch (e: Exception) { }
        player = null
    }

    private fun stopAll() {
        releasePlayer()
        focus?.let { audio.abandonAudioFocusRequest(it) }
        RadioHub.set(RadioHub.station, RadioStatus.IDLE)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releasePlayer()
        session?.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "radio.PLAY"
        const val ACTION_TOGGLE = "radio.TOGGLE"
        const val ACTION_NEXT = "radio.NEXT"
        const val ACTION_PREV = "radio.PREV"
        const val ACTION_STOP = "radio.STOP"
        const val EXTRA_STATION = "station"

        private fun send(ctx: Context, action: String, s: Station? = null) {
            val i = Intent(ctx, RadioService::class.java).setAction(action)
            if (s != null) i.putExtra(EXTRA_STATION, s.toJson().toString())
            ContextCompat.startForegroundService(ctx, i)
        }

        fun play(ctx: Context, s: Station) = send(ctx, ACTION_PLAY, s)
        fun toggle(ctx: Context) = send(ctx, ACTION_TOGGLE)
        fun next(ctx: Context) = send(ctx, ACTION_NEXT)
        fun prev(ctx: Context) = send(ctx, ACTION_PREV)
    }
}
