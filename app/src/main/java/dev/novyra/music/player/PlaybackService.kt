package dev.novyra.music.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.novyra.music.ui.MainActivity

/**
 * Owns the player and its MediaSession. Media3 turns the session into the standard media card
 * (notification shade and lock screen) with previous / play-pause / next and a seek bar.
 * It also runs the sleep timer, so the timer keeps working when the app screen is closed.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var exo: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleepTick = Runnable { onSleepTick() }
    private var store: PlaybackStore? = null
    // Saves the position while playing, so little is lost if the system kills the app.
    private val saveTick = object : Runnable {
        override fun run() {
            val player = exo ?: return
            store?.saveState(player)
            if (player.isPlaying) handler.postDelayed(this, 5_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build()
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        player.setHandleAudioBecomingNoisy(true)
        // Keeps the CPU awake while a local file plays with the screen off.
        player.setWakeMode(C.WAKE_MODE_LOCAL)
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // The "end of this song" timer has done its job: playing again must not stop at every song.
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    player.setPauseAtEndOfMediaItems(false)
                    SleepTimerState.clear()
                }
            }
        })
        exo = player
        val saved = PlaybackStore(this)
        store = saved
        saved.restore(player)
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED)) saved.saveQueue(player)
                if (events.containsAny(
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED
                    )
                ) {
                    handler.removeCallbacks(saveTick)
                    saveTick.run()
                }
            }
        })
        // Tapping the card opens the app.
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_SLEEP_TIMER, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction != CMD_SLEEP_TIMER) {
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            setSleepTimer(args.getInt(EXTRA_MINUTES, 0))
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /** [minutes] > 0 stops after that long, -1 stops at the end of the current song, 0 turns the timer off. */
    private fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        val player = exo ?: return
        when {
            minutes > 0 -> {
                SleepTimerState.startTimed(minutes, SystemClock.elapsedRealtime())
                handler.post(sleepTick)
            }
            minutes < 0 -> {
                SleepTimerState.startEndOfSong()
                player.setPauseAtEndOfMediaItems(true)
            }
        }
    }

    private fun cancelSleepTimer() {
        handler.removeCallbacks(sleepTick)
        SleepTimerState.clear()
        exo?.let {
            it.volume = 1f
            it.setPauseAtEndOfMediaItems(false)
        }
    }

    private fun onSleepTick() {
        val player = exo ?: return
        val endsAt = SleepTimerState.endsAt()
        if (endsAt == 0L) return
        val remaining = endsAt - SystemClock.elapsedRealtime()
        if (remaining <= 0L) {
            player.pause()
            player.volume = 1f
            SleepTimerState.clear()
            return
        }
        player.volume = sleepFadeVolume(remaining)
        handler.postDelayed(sleepTick, sleepNextTickMs(remaining))
    }

    // Swiping the app away from recents stops the service unless music is playing.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        exo?.let { store?.saveState(it) }
        store?.close()
        SleepTimerState.clear()
        session?.let { it.player.release(); it.release() }
        session = null
        exo = null
        super.onDestroy()
    }

    companion object {
        const val CMD_SLEEP_TIMER = "dev.novyra.music.SLEEP_TIMER"
        const val EXTRA_MINUTES = "minutes"
    }
}
