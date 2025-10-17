package com.rostelecom.mitrofanovmp3;

import androidx.appcompat.app.AppCompatActivity;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;

public class MainActivity extends AppCompatActivity implements MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener {

    private MediaPlayer mediaPlayer;
    private AudioManager audioManager;
    private SeekBar seekBar;
    private TextView tvTime, tvTitle, tvArtist;
    private ImageView ivCover;
    private CheckBox chbRepeat;
    private Handler handler = new Handler();
    private boolean isUserSeeking = false;
    private String currentSourceType = "";
    private String currentDataSource = "";

    private static final int[] TRACK_RESOURCES = {
            R.raw.are_you_happy,
            R.raw.damage,
            R.raw.qq,
            R.raw.sugar,
            R.raw.u_me
    };
    private int currentTrackIndex = 0;

    private final String DATA_STREAM = "https://radio-streaming-1.stream.radiomast.io/stream/64k-mp3";
    private final Uri DATA_URI = Uri.parse("content://media/external/audio/media/1");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvTime = findViewById(R.id.tvTime);
        tvTitle = findViewById(R.id.tvTitle);
        tvArtist = findViewById(R.id.tvArtist);
        ivCover = findViewById(R.id.ivCover);
        seekBar = findViewById(R.id.seekBar);
        chbRepeat = findViewById(R.id.chbRepeat);

        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);

        findViewById(R.id.btnPlayStream).setOnClickListener(v -> {
            releaseMP();
            currentSourceType = "stream";
            currentDataSource = DATA_STREAM;
            preparePlayer(DATA_STREAM, true);
        });
        findViewById(R.id.btnPlayURI).setOnClickListener(v -> {
            releaseMP();
            currentSourceType = "uri";
            currentDataSource = DATA_URI.toString();
            preparePlayer(DATA_URI);
        });
        findViewById(R.id.btnPlayRAW).setOnClickListener(v -> {
            releaseMP();
            currentSourceType = "raw";
            currentDataSource = null;
            prepareRaw();
        });

        findViewById(R.id.btnPlay).setOnClickListener(v -> play());
        findViewById(R.id.btnPause).setOnClickListener(v -> pause());
        findViewById(R.id.btnStop).setOnClickListener(v -> stop());
        findViewById(R.id.btnRewind).setOnClickListener(v -> rewind(10000));
        findViewById(R.id.btnForward).setOnClickListener(v -> forward(10000));
        findViewById(R.id.btnInfo).setOnClickListener(v -> logInfo());

        findViewById(R.id.btnPrev).setOnClickListener(v -> switchToPreviousTrack());
        findViewById(R.id.btnNext).setOnClickListener(v -> switchToNextTrack());

        chbRepeat.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (mediaPlayer != null) mediaPlayer.setLooping(isChecked);
        });

        resetUI();

        updateSeekBar();
    }

    private void prepareRaw() {
        releaseMP();
        mediaPlayer = new MediaPlayer();
        try {
            AssetFileDescriptor afd = getResources().openRawResourceFd(TRACK_RESOURCES[currentTrackIndex]);
            if (afd != null) {
                mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build());
                mediaPlayer.setLooping(chbRepeat.isChecked());
                mediaPlayer.setOnCompletionListener(this);
                mediaPlayer.setOnPreparedListener(this);
                mediaPlayer.prepare();
                afd.close();
            } else {
                Log.e("Player", "AssetFileDescriptor is null for track " + currentTrackIndex);
                resetUI();
            }
        } catch (IOException e) {
            Log.e("Player", "Error preparing raw track: " + e.getMessage());
            resetUI();
        }
    }

    private void preparePlayer(String dataSource, boolean async) {
        try {
            releaseMP();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            mediaPlayer.setDataSource(dataSource);
            mediaPlayer.setLooping(chbRepeat.isChecked());
            mediaPlayer.setOnCompletionListener(this);
            mediaPlayer.setOnPreparedListener(this);
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Log.e("Player", "MediaPlayer error: what=" + what + ", extra=" + extra);
                resetUI();
                Toast.makeText(this, "Ошибка стрима: проверь интернет или URL", Toast.LENGTH_SHORT).show();
                return true;
            });
            if (async) {
                mediaPlayer.prepareAsync();
            } else {
                mediaPlayer.prepare();
                applyMetadata(currentSourceType, currentDataSource);
                setupSeekBar();
            }
        } catch (IOException e) {
            Log.e("Player", "Network error or invalid stream: " + e.getMessage());
            resetUI();
            Toast.makeText(this, "Ошибка стрима: проверь интернет или URL", Toast.LENGTH_SHORT).show();
        }
    }

    private void preparePlayer(Uri uri) {
        try {
            releaseMP();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            mediaPlayer.setDataSource(this, uri);
            mediaPlayer.setLooping(chbRepeat.isChecked());
            mediaPlayer.setOnCompletionListener(this);
            mediaPlayer.setOnPreparedListener(this);
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Log.e("Player", "MediaPlayer error: what=" + what + ", extra=" + extra);
                resetUI();
                Toast.makeText(this, "Ошибка URI: проверь доступ", Toast.LENGTH_SHORT).show();
                return true;
            });
            mediaPlayer.prepareAsync();
        } catch (IOException e) {
            Log.e("Player", "Error preparing URI: " + e.getMessage());
            resetUI();
            Toast.makeText(this, "Ошибка URI: проверь доступ", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPrepared(MediaPlayer mp) {
        applyMetadata(currentSourceType, currentDataSource);
        setupSeekBar();
        if (!mp.isPlaying()) {
            mp.start();
        }
    }

    private void play() {
        if (mediaPlayer == null) return;
        if (mediaPlayer.isPlaying()) return;
        if (mediaPlayer.getCurrentPosition() > 0) {
            mediaPlayer.start();
        } else {
            Log.d("Player", "Waiting for preparation before start");
        }
    }

    private void pause() {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) mediaPlayer.pause();
    }

    private void stop() {
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            releaseMP();
            resetUI();
        }
    }

    private void rewind(int millis) {
        if (mediaPlayer != null) {
            mediaPlayer.seekTo(Math.max(mediaPlayer.getCurrentPosition() - millis, 0));
        }
    }

    private void forward(int millis) {
        if (mediaPlayer != null) {
            mediaPlayer.seekTo(Math.min(mediaPlayer.getCurrentPosition() + millis, mediaPlayer.getDuration()));
        }
    }

    private void logInfo() {
        if (mediaPlayer != null) {
            Log.d("INFO", "Current Position: " + mediaPlayer.getCurrentPosition());
            Log.d("INFO", "Duration: " + mediaPlayer.getDuration());
            Log.d("INFO", "Looping: " + mediaPlayer.isLooping());
            Log.d("INFO", "Volume: " + audioManager.getStreamVolume(AudioManager.STREAM_MUSIC));
        } else {
            Log.d("INFO", "Player is null");
        }
    }

    private void releaseMP() {
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    private void resetUI() {
        tvTime.setText(getString(R.string.time_format));
        seekBar.setProgress(0);
        tvTitle.setText(getString(R.string.no_title));
        tvArtist.setText(getString(R.string.no_artist));
        ivCover.setImageResource(R.drawable.default_cover);
    }

    private void setupSeekBar() {
        if (mediaPlayer == null) return;
        int duration = mediaPlayer.getDuration();
        if (duration > 0) {
            seekBar.setMax(duration);
            seekBar.setEnabled(true);
        } else {
            seekBar.setEnabled(false);
        }
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) mediaPlayer.seekTo(progress);
                updateTimeText();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserSeeking = false;
                mediaPlayer.seekTo(seekBar.getProgress());
            }
        });
        updateTimeText();
    }

    private void updateSeekBar() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isUserSeeking && mediaPlayer != null && mediaPlayer.isPlaying()) {
                    seekBar.setProgress(mediaPlayer.getCurrentPosition());
                    updateTimeText();
                }
                handler.postDelayed(this, 500);
            }
        }, 0);
    }

    private void updateTimeText() {
        if (mediaPlayer == null) return;
        int current = mediaPlayer.getCurrentPosition();
        int duration = mediaPlayer.getDuration();
        String timeText = (duration > 0) ? formatTime(current) + " / " + formatTime(duration) : formatTime(current);
        tvTime.setText(timeText);
    }

    private String formatTime(int millis) {
        int totalSeconds = millis / 1000;
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private void applyMetadata(String type, String source) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            if ("raw".equals(type)) {
                AssetFileDescriptor afd = getResources().openRawResourceFd(TRACK_RESOURCES[currentTrackIndex]);
                if (afd != null) {
                    retriever.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                    Log.d("Metadata", "Using RAW resource with offset for track " + currentTrackIndex);
                    afd.close();
                } else {
                    Log.e("Metadata", "AssetFileDescriptor is null for track " + currentTrackIndex);
                    return;
                }
            } else if ("uri".equals(type)) {
                retriever.setDataSource(this, DATA_URI);
                Log.d("Metadata", "Using URI");
            } else if ("stream".equals(type)) {
                Log.d("Metadata", "Stream - no metadata extraction");
                tvTitle.setText(getString(R.string.no_title));
                tvArtist.setText(getString(R.string.no_artist));
                ivCover.setImageResource(R.drawable.default_cover);
                return;
            } else {
                retriever.setDataSource(source);
                Log.d("Metadata", "Using source: " + source);
            }

            String title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            Log.d("Metadata", "Extracted Title: " + (title != null ? title : "null"));
            tvTitle.setText((title != null && !title.isEmpty()) ? title : getString(R.string.no_title));

            String artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            Log.d("Metadata", "Extracted Artist: " + (artist != null ? artist : "null"));
            tvArtist.setText((artist != null && !artist.isEmpty()) ? artist : getString(R.string.no_artist));

            byte[] art = retriever.getEmbeddedPicture();
            Log.d("Metadata", "Embedded Picture: " + (art != null ? "Found" : "Not found"));
            if (art != null) {
                Bitmap bitmap = BitmapFactory.decodeByteArray(art, 0, art.length);
                ivCover.setImageBitmap(bitmap);
            } else {
                ivCover.setImageResource(R.drawable.default_cover);
            }
        } catch (Exception e) {
            Log.e("Metadata", "Error extracting metadata: " + e.getMessage());
            tvTitle.setText(getString(R.string.no_title));
            tvArtist.setText(getString(R.string.no_artist));
            ivCover.setImageResource(R.drawable.default_cover);
        } finally {
            try {
                retriever.release();
            } catch (IOException e) {
                Log.e("Metadata", "Error releasing MediaMetadataRetriever: " + e.getMessage());
            }
        }
    }

    @Override
    public void onCompletion(MediaPlayer mp) {
        Log.d("Player", "Track ended");
        if (chbRepeat.isChecked()) {
            mp.seekTo(0);
            mp.start();
        } else if ("raw".equals(currentSourceType)) {
            switchToNextTrack();
        }
    }

    private void switchToPreviousTrack() {
        if (mediaPlayer != null && "raw".equals(currentSourceType)) {
            currentTrackIndex = (currentTrackIndex - 1 + TRACK_RESOURCES.length) % TRACK_RESOURCES.length;
            prepareRaw();
            play();
        }
    }

    private void switchToNextTrack() {
        if (mediaPlayer != null && "raw".equals(currentSourceType)) {
            currentTrackIndex = (currentTrackIndex + 1) % TRACK_RESOURCES.length;
            prepareRaw();
            play();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        releaseMP();
        handler.removeCallbacksAndMessages(null);
    }
}