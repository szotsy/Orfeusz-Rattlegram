/*
Rattlegram

Copyright 2022 Ahmet Inan <inan@aicodix.de>
*/

package com.aicodix.rattlegram;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.TextViewCompat;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.CheckBox;
import android.widget.SeekBar;

import com.aicodix.rattlegram.databinding.ActivityMainBinding;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
	private static final String OUTGOING_MARKER = "[[OR_OUT]]";
	private ActivityMainBinding binding;

	// Used to load the 'rattlegram' library on application startup.
	static {
		System.loadLibrary("rattlegram");
	}


	private class MessageAdapter extends ArrayAdapter<String> {
		MessageAdapter(Context context) { super(context, 0); }

		@NonNull
		@Override
		public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
			View row = convertView;
			if (row == null)
				row = getLayoutInflater().inflate(R.layout.message_bubble, parent, false);
				
			String item = getItem(position);
			if (item == null) item = "";
			boolean outgoing = item.startsWith(OUTGOING_MARKER);
			if (outgoing) item = item.substring(OUTGOING_MARKER.length());
			String[] lines = item.split("\\n", 2);
			String[] fields = lines[0].split(" - ", 3);
			String timestamp = fields.length > 0 ? fields[0] : "";
			String sender = fields.length > 1 ? fields[1] : "";
			String info = fields.length > 2 ? fields[2] : "";
			if (info.endsWith(":")) info = info.substring(0, info.length() - 1);
			outgoing = outgoing || info.equals(getString(R.string.transmitted)) || info.equals(getString(R.string.sent_ping));
			String body = lines.length > 1 ? lines[1] : info;
			if (info.equals(getString(R.string.sent_ping)) || info.equals(getString(R.string.preamble_ping)))
				body = getString(R.string.ping);

			TextView meta = row.findViewById(R.id.message_meta);
			TextView text = row.findViewById(R.id.message_text);
			View bubble = row.findViewById(R.id.message_bubble);
			LinearLayout container = row.findViewById(R.id.message_row);
			int maxBubbleWidth = (int) (getResources().getDisplayMetrics().widthPixels
					/ getResources().getDisplayMetrics().density * 0.82f);
			meta.setMaxWidth(maxBubbleWidth);
			text.setMaxWidth(maxBubbleWidth);
			String clock = timestamp.length() >= 16 ? timestamp.substring(11, 16) : "";
			String metaText = outgoing ? (position == getCount() - 1 ? clock : "") :
				(position == getCount() - 1 ? clock + " • " + sender : sender);
			meta.setText(metaText);
			meta.setVisibility(metaText.isEmpty() ? View.GONE : View.VISIBLE);
			text.setText(body);
			container.setGravity(outgoing ? Gravity.END : Gravity.START);
			bubble.setBackgroundResource(outgoing ? R.drawable.bg_message_outgoing : R.drawable.bg_message_incoming);
			meta.setTextColor(outgoing ? getColor(R.color.or_outgoing_meta) : getColor(R.color.message_incoming_meta));
			text.setTextColor(getColor(outgoing ? R.color.black : R.color.white));
			return row;
		}
	}


	private final int permissionID = 1;
	private final int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
	private final int sampleSize = 2;
	private TextView status;
	private AudioRecord audioRecord;
	private AudioTrack audioTrack;
	private int noiseSymbols;
	private int recordRate;
	private int outputRate;
	private int recordChannel;
	private int outputChannel;
	private int audioSource;
	private int carrierFrequency;
	private int recordCount;
	private short[] recordBuffer;
	private short[] outputBuffer;
	private Menu menu;
	private Handler handler;
			private byte[] payload;
	private ArrayAdapter<String> messages;
	private float[] stagedCFO;
	private int[] stagedMode;
	private byte[] stagedCall;
	private String callSign;
	private String draftText;
	private boolean vibrationEnabled = true;
	private int vibrationDuration = 180;
	private int vibrationPause = 120;
	private int vibrationRepeats = 2;

	private native boolean createEncoder(int sampleRate);

	private native void configureEncoder(byte[] payload, byte[] callSign, int carrierFrequency, int noiseSymbols);


	private native boolean produceEncoder(short[] audioBuffer, int channelSelect);

	private native void destroyEncoder();

	private final AudioTrack.OnPlaybackPositionUpdateListener outputListener = new AudioTrack.OnPlaybackPositionUpdateListener() {
		@Override
		public void onMarkerReached(AudioTrack ignore) {

		}

		@Override
		public void onPeriodicNotification(AudioTrack audioTrack) {
			if (produceEncoder(outputBuffer, outputChannel)) {
				audioTrack.write(outputBuffer, 0, outputBuffer.length);
			} else {
				audioTrack.stop();
				handler.postDelayed(() -> startListening(), 1000);
			}
		}
	};

	private void initAudioTrack() {
		if (audioTrack != null) {
			boolean rateChanged = audioTrack.getSampleRate() != outputRate;
			boolean channelChanged = audioTrack.getChannelCount() != (outputChannel == 0 ? 1 : 2);
			if (!rateChanged && !channelChanged)
				return;
			audioTrack.stop();
			audioTrack.release();
		}
		int channelConfig = AudioFormat.CHANNEL_OUT_MONO;
		int channelCount = 1;
		if (outputChannel != 0) {
			channelCount = 2;
			channelConfig = AudioFormat.CHANNEL_OUT_STEREO;
		}
		int symbolLength = (1280 * outputRate) / 8000;
		int guardLength = symbolLength / 8;
		int extendedLength = symbolLength + guardLength;
		int bufferSize = 5 * extendedLength * sampleSize * channelCount;
		audioTrack = new AudioTrack(AudioManager.STREAM_MUSIC, outputRate, channelConfig, audioFormat, bufferSize, AudioTrack.MODE_STREAM);
		outputBuffer = new short[extendedLength * channelCount];
		audioTrack.setPlaybackPositionUpdateListener(outputListener);
		audioTrack.setPositionNotificationPeriod(extendedLength);
		if (!createEncoder(outputRate))
			setStatus(getString(R.string.heap_error));
	}

	private native boolean feedDecoder(short[] audioBuffer, int sampleCount, int channelSelect);

	private native int processDecoder();


	private native void stagedDecoder(float[] carrierFrequencyOffset, int[] operationMode, byte[] callSign);

	private native int fetchDecoder(byte[] payload);

	private native boolean createDecoder(int sampleRate);

	private native void destroyDecoder();

	private final AudioRecord.OnRecordPositionUpdateListener recordListener = new AudioRecord.OnRecordPositionUpdateListener() {
		@Override
		public void onMarkerReached(AudioRecord ignore) {

		}

		@Override
		public void onPeriodicNotification(AudioRecord audioRecord) {
			audioRecord.read(recordBuffer, 0, recordBuffer.length);
			if (!feedDecoder(recordBuffer, recordCount, recordChannel))
				return;
			int status = processDecoder();
			}
			final int STATUS_OKAY = 0;
			final int STATUS_FAIL = 1;
			final int STATUS_SYNC = 2;
			final int STATUS_DONE = 3;
			final int STATUS_HEAP = 4;
			final int STATUS_NOPE = 5;
			final int STATUS_PING = 6;
			switch (status) {
				case STATUS_OKAY:
					break;
				case STATUS_FAIL:
					handler.post(() -> setStatus(getString(R.string.preamble_fail), true));
					break;
				case STATUS_NOPE:
					stagedDecoder(stagedCFO, stagedMode, stagedCall);
					final String unsupportedSender = new String(stagedCall).trim();
					final String unsupportedInfo = getString(R.string.preamble_nope, stagedMode[0]);
					handler.post(() -> addLine(unsupportedSender, unsupportedInfo));
					break;
				case STATUS_PING:
					stagedDecoder(stagedCFO, stagedMode, stagedCall);
					final String pingSender = new String(stagedCall).trim();
					handler.post(() -> addLine(pingSender, getString(R.string.preamble_ping)));
					break;
				case STATUS_HEAP:
					handler.post(() -> setStatus(getString(R.string.heap_error)));
					try { audioRecord.stop(); } catch (IllegalStateException ignored) { }
					break;
				case STATUS_SYNC:
					stagedDecoder(stagedCFO, stagedMode, stagedCall);
					break;
				case STATUS_DONE:
					int result = fetchDecoder(payload);
					if (result < 0) {
						final String failedSender = new String(stagedCall).trim();
						handler.post(() -> addLine(failedSender, getString(R.string.decoding_failed)));
						handler.post(() -> setStatus(getResources().getQuantityString(R.plurals.bits_flipped, result, result), true));
						} else {
						final String receivedSender = new String(stagedCall).trim();
						final String receivedText = new String(payload).trim();
						handler.post(() -> {
							setStatus(getResources().getQuantityString(R.plurals.bits_flipped, result, result), true);
							addMessage(receivedSender, getString(R.string.received), receivedText);
						});
					}
					break;
			}
		}
	};

	private void setStatus(String str, boolean tmp) { }

	private void setStatus(String str) {
		setStatus(str, false);
	}

	private void fromStatus() { }

	private byte[] callTerm() {
		return Arrays.copyOf(callSign.getBytes(StandardCharsets.US_ASCII), callSign.length() + 1);
	}

	private String currentTime() {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
	}

	private void vibrateForMessage() {
		if (!vibrationEnabled) return;
		try {
			Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
			if (vibrator == null || !vibrator.hasVibrator()) return;
			int repeats = Math.max(1, Math.min(5, vibrationRepeats));
			int duration = Math.max(100, Math.min(1000, vibrationDuration));
			int pause = Math.max(100, Math.min(1000, vibrationPause));
			long[] pattern = new long[repeats * 2 + 1];
			for (int i = 0; i < repeats; i++) {
				pattern[i * 2 + 1] = duration;
				if (i < repeats - 1) pattern[i * 2 + 2] = pause;
			}
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
				vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
			else
				vibrator.vibrate(pattern, -1);
		} catch (SecurityException | IllegalArgumentException ignored) {
			// A vibration failure must never terminate radio reception or the UI.
		}
	}

	private void showVibrationSettings() {
		LinearLayout panel = new LinearLayout(this);
		panel.setOrientation(LinearLayout.VERTICAL);
		panel.setPadding(24, 8, 24, 8);
		CheckBox enabled = new CheckBox(this);
		enabled.setText(R.string.vibration_enabled);
		enabled.setTextColor(getColor(R.color.white));
		enabled.setChecked(vibrationEnabled);
		panel.addView(enabled);
		TextView durationLabel = new TextView(this);
		durationLabel.setText(getString(R.string.vibration_length, vibrationDuration));
		durationLabel.setTextColor(getColor(R.color.white));
		panel.addView(durationLabel);
		SeekBar duration = new SeekBar(this);
		duration.setMax(900); duration.setProgress(vibrationDuration - 100);
		panel.addView(duration);
		TextView pauseLabel = new TextView(this);
		pauseLabel.setText(getString(R.string.vibration_pause, vibrationPause));
		pauseLabel.setTextColor(getColor(R.color.white));
		panel.addView(pauseLabel);
		SeekBar pause = new SeekBar(this);
		pause.setMax(900); pause.setProgress(vibrationPause - 100);
		panel.addView(pause);
		TextView repeatLabel = new TextView(this);
		repeatLabel.setText(getString(R.string.vibration_repeats, vibrationRepeats));
		repeatLabel.setTextColor(getColor(R.color.white));
		panel.addView(repeatLabel);
		SeekBar repeats = new SeekBar(this);
		repeats.setMax(4); repeats.setProgress(vibrationRepeats - 1);
		panel.addView(repeats);
		duration.setOnSeekBarChangeListener(simpleSeekBar(value -> durationLabel.setText(getString(R.string.vibration_length, value + 100))));
		pause.setOnSeekBarChangeListener(simpleSeekBar(value -> pauseLabel.setText(getString(R.string.vibration_pause, value + 100))));
		repeats.setOnSeekBarChangeListener(simpleSeekBar(value -> repeatLabel.setText(getString(R.string.vibration_repeats, value + 1))));
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.vibration_settings).setView(panel)
			.setPositiveButton(R.string.okay, (dialog, which) -> {
				vibrationEnabled = enabled.isChecked();
				vibrationDuration = duration.getProgress() + 100;
				vibrationPause = pause.getProgress() + 100;
				vibrationRepeats = repeats.getProgress() + 1;
				storeSettings();
				vibrateForMessage();
			}).setNegativeButton(R.string.cancel, null).show();
	}

	private interface ProgressListener { void onProgress(int value); }

	private SeekBar.OnSeekBarChangeListener simpleSeekBar(ProgressListener listener) {
		return new SeekBar.OnSeekBarChangeListener() {
			@Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { listener.onProgress(progress); }
			@Override public void onStartTrackingTouch(SeekBar seekBar) { }
			@Override public void onStopTrackingTouch(SeekBar seekBar) { }
		};
	}

	private boolean isOutgoingInfo(String info) {
		return getString(R.string.transmitted).equals(info) || getString(R.string.sent_ping).equals(info);
	}

	private void addLine(String call, String info) {
		addString(getString(R.string.title_line, currentTime(), call, info), isOutgoingInfo(info));
		if (!isOutgoingInfo(info) && (info.equals(getString(R.string.preamble_ping)) || info.equals(getString(R.string.received)))) vibrateForMessage();
	}

	private void addMessage(String call, String info, String mesg) {
		addString(getString(R.string.title_message, currentTime(), call, info, mesg), isOutgoingInfo(info));
		if (!isOutgoingInfo(info)) vibrateForMessage();
	}

	private void addString(String str) {
		addString(str, false);
	}

	private void addString(String str, boolean outgoing) {
		int count = 100;
		if (messages.getCount() >= count)
			messages.remove(messages.getItem(0));
		messages.add((outgoing ? OUTGOING_MARKER : "") + str);
		storeSettings();
	}

	private void startListening() {
		if (audioRecord != null) {
			try {
				if (audioRecord.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
					audioRecord.startRecording();
					if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING)
						audioRecord.read(recordBuffer, 0, recordBuffer.length);
				}
				if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING)
					setStatus(getString(R.string.listening));
				else
					setStatus(getString(R.string.audio_recording_error));
			} catch (IllegalStateException e) {
				setStatus(getString(R.string.audio_recording_error));
			}
		}
	}

	private void stopListening() {
		if (audioRecord != null)
			audioRecord.stop();
	}

	private void initAudioRecord(boolean restart) {
		if (audioRecord != null) {
			boolean rateChanged = audioRecord.getSampleRate() != recordRate;
			boolean channelChanged = audioRecord.getChannelCount() != (recordChannel == 0 ? 1 : 2);
			boolean sourceChanged = audioRecord.getAudioSource() != audioSource;
			if (!rateChanged && !channelChanged && !sourceChanged)
				return;
			stopListening();
			audioRecord.release();
			audioRecord = null;
		}
		int channelConfig = AudioFormat.CHANNEL_IN_MONO;
		int channelCount = 1;
		if (recordChannel != 0) {
			channelCount = 2;
			channelConfig = AudioFormat.CHANNEL_IN_STEREO;
		}
		int frameSize = sampleSize * channelCount;
		int bufferSize = 2 * Integer.highestOneBit(3 * recordRate) * frameSize;
		try {
			AudioRecord testAudioRecord = new AudioRecord(audioSource, recordRate, channelConfig, audioFormat, bufferSize);
			if (testAudioRecord.getState() == AudioRecord.STATE_INITIALIZED) {
				if (createDecoder(recordRate)) {
					audioRecord = testAudioRecord;
					recordCount = recordRate / 50;
					recordBuffer = new short[recordCount * channelCount];
					audioRecord.setRecordPositionUpdateListener(recordListener);
					audioRecord.setPositionNotificationPeriod(recordCount);
					if (restart)
						startListening();
				} else {
					testAudioRecord.release();
					setStatus(getString(R.string.heap_error));
				}
			} else {
				testAudioRecord.release();
				setStatus(getString(R.string.audio_init_failed));
			}
		} catch (IllegalArgumentException e) {
			setStatus(getString(R.string.audio_setup_failed));
		} catch (SecurityException e) {
			setStatus(getString(R.string.audio_permission_denied));
		}
	}

	private void startBackgroundReception() {
		if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
			return;
		BackgroundReceptionService.retainActivity(this);
		Intent serviceIntent = new Intent(this, BackgroundReceptionService.class);
		try {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
				ContextCompat.startForegroundService(this, serviceIntent);
			else
				startService(serviceIntent);
		} catch (RuntimeException e) {
			setStatus(getString(R.string.background_reception_unavailable));
		}
	}

	void onBackgroundReceptionStopped() {
		stopListening();
	}

	private void setRecordChannel(int newChannelSelect) {
		if (recordChannel == newChannelSelect)
			return;
		recordChannel = newChannelSelect;
		updateRecordChannelMenu();
		initAudioRecord(true);
	}

	private void setAudioSource(int newAudioSource) {
		if (audioSource == newAudioSource)
			return;
		audioSource = newAudioSource;
		updateAudioSourceMenu();
		initAudioRecord(true);
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode != permissionID)
			return;
		for (int i = 0; i < permissions.length; ++i)
			if (permissions[i].equals(Manifest.permission.RECORD_AUDIO) && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
				initAudioRecord(false);
				startBackgroundReception();
			}
	}

	@Override
	protected void onSaveInstanceState(@NonNull Bundle state) {
		state.putInt("nightMode", AppCompatDelegate.getDefaultNightMode());
		state.putInt("outputRate", outputRate);
		state.putInt("outputChannel", outputChannel);
		state.putInt("recordChannel", recordChannel);
		state.putInt("audioSource", audioSource);
		state.putInt("carrierFrequency", carrierFrequency);
		state.putInt("noiseSymbols", noiseSymbols);
		state.putString("callSign", callSign);
		state.putString("draftText", draftText);
		for (int i = 0; i < messages.getCount(); ++i)
			state.putString("m" + i, messages.getItem(i));
		super.onSaveInstanceState(state);
	}

	private void storeSettings() {
		SharedPreferences pref = getPreferences(Context.MODE_PRIVATE);
		SharedPreferences.Editor edit = pref.edit();
		edit.putInt("nightMode", AppCompatDelegate.getDefaultNightMode());
		edit.putInt("outputRate", outputRate);
		edit.putInt("outputChannel", outputChannel);
		edit.putInt("recordChannel", recordChannel);
		edit.putInt("audioSource", audioSource);
		edit.putInt("carrierFrequency", carrierFrequency);
		edit.putInt("noiseSymbols", noiseSymbols);
		edit.putString("callSign", callSign);
		edit.putBoolean("vibrationEnabled", vibrationEnabled);
		edit.putInt("vibrationDuration", vibrationDuration);
		edit.putInt("vibrationPause", vibrationPause);
		edit.putInt("vibrationRepeats", vibrationRepeats);
		edit.putString("draftText", draftText);
		for (int i = 0; i < messages.getCount(); ++i)
			edit.putString("m" + i, messages.getItem(i));
		edit.apply();
	}

	@Override
	protected void onCreate(Bundle state) {
		messages = new MessageAdapter(this);
		final int defaultSampleRate = 8000;
		final int defaultChannelSelect = 0;
		final int defaultAudioSource = MediaRecorder.AudioSource.DEFAULT;
		final int defaultCarrierFrequency = 1500;
		final int defaultNoiseSymbols = 6;
		final String defaultCallSign = "ANONYMOUS";
		final String defaultDraftText = "";
		if (state == null) {
			SharedPreferences pref = getPreferences(Context.MODE_PRIVATE);
			AppCompatDelegate.setDefaultNightMode(pref.getInt("nightMode", AppCompatDelegate.MODE_NIGHT_YES));
			outputRate = pref.getInt("outputRate", defaultSampleRate);
			if (outputRate != 8000 && outputRate != 16000 && outputRate != 32000) outputRate = defaultSampleRate;
			outputChannel = pref.getInt("outputChannel", defaultChannelSelect);
			recordRate = outputRate;
			recordChannel = pref.getInt("recordChannel", defaultChannelSelect);
			audioSource = pref.getInt("audioSource", defaultAudioSource);
			carrierFrequency = pref.getInt("carrierFrequency", defaultCarrierFrequency);
			noiseSymbols = pref.getInt("noiseSymbols", defaultNoiseSymbols);
			callSign = pref.getString("callSign", defaultCallSign);
			vibrationEnabled = pref.getBoolean("vibrationEnabled", true);
			vibrationDuration = pref.getInt("vibrationDuration", 180);
			vibrationPause = pref.getInt("vibrationPause", 120);
			vibrationRepeats = pref.getInt("vibrationRepeats", 2);
			draftText = pref.getString("draftText", defaultDraftText);
			for (int i = 99; i >= 0; --i) {
				String mesg = pref.getString("m" + i, null);
				if (mesg != null)
					messages.add(mesg);
			}
		} else {
			AppCompatDelegate.setDefaultNightMode(state.getInt("nightMode", AppCompatDelegate.getDefaultNightMode()));
			outputRate = state.getInt("outputRate", defaultSampleRate);
			if (outputRate != 8000 && outputRate != 16000 && outputRate != 32000) outputRate = defaultSampleRate;
			outputChannel = state.getInt("outputChannel", defaultChannelSelect);
			recordRate = outputRate;
			recordChannel = state.getInt("recordChannel", defaultChannelSelect);
			audioSource = state.getInt("audioSource", defaultAudioSource);
			carrierFrequency = state.getInt("carrierFrequency", defaultCarrierFrequency);
			noiseSymbols = state.getInt("noiseSymbols", defaultNoiseSymbols);
			callSign = state.getString("callSign", defaultCallSign);
			draftText = state.getString("draftText", defaultDraftText);
			for (int i = 0; i < 100; ++i) {
				String mesg = state.getString("m" + i, null);
				if (mesg != null)
					messages.add(mesg);
			}
		}
		super.onCreate(state);
		EdgeToEdge.enable(this);
		binding = ActivityMainBinding.inflate(getLayoutInflater());
		status = binding.status;
		handler = new Handler(getMainLooper());
		setContentView(binding.getRoot());
		if (getSupportActionBar() != null) {
			getSupportActionBar().setDisplayShowHomeEnabled(true);
			getSupportActionBar().setDisplayUseLogoEnabled(true);
			getSupportActionBar().setLogo(R.drawable.or_launcher);
			getSupportActionBar().setTitle(R.string.app_name);
		}
		binding.callsignInput.setText(callSign);
		TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(binding.callsignInput, 9, 17, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
		binding.callsignInput.setSelection(binding.callsignInput.getText().length());
		binding.callsignInput.addTextChangedListener(new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
			@Override public void onTextChanged(CharSequence value, int start, int before, int count) {
				String normalized = value.toString().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9/]", "");
				if (!normalized.equals(value.toString())) {
					binding.callsignInput.setText(normalized);
					binding.callsignInput.setSelection(normalized.length());
					return;
				}
				callSign = normalized;
				storeSettings();
			}
			@Override public void afterTextChanged(Editable value) { }
		});
		handleInsets();
		stagedCFO = new float[1];
		stagedMode = new int[1];
		stagedCall = new byte[10];
		payload = new byte[170];
		binding.messages.setAdapter(messages);
		binding.messageInput.setText(draftText);
		binding.messageInput.addTextChangedListener(new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
			@Override public void onTextChanged(CharSequence s, int start, int before, int count) { draftText = s.toString(); updateMessageCapacity(binding.messageCapacity, draftText); storeSettings(); }
			@Override public void afterTextChanged(Editable s) { }
		});
		binding.sendMessage.setOnClickListener(v -> { String text = binding.messageInput.getText().toString().trim(); if (!text.isEmpty() && text.getBytes(StandardCharsets.UTF_8).length <= 170) { transmitMessage(text); binding.messageInput.setText(""); } });
		updateMessageCapacity(binding.messageCapacity, draftText);
		initAudioTrack();

		List<String> permissions = new ArrayList<>();
		if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
			permissions.add(Manifest.permission.RECORD_AUDIO);
			setStatus(getString(R.string.audio_permission_denied));
		} else {
			initAudioRecord(false);
			startBackgroundReception();
		}
		if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
			permissions.add(Manifest.permission.POST_NOTIFICATIONS);
		if (!permissions.isEmpty())
			ActivityCompat.requestPermissions(this, permissions.toArray(new String[0]), permissionID);

		String message = extractIntent(getIntent());
		if (message != null)
			binding.messageInput.setText(message);
	}

	private void handleInsets() {
		ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
			Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
			v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
			return insets;
		});
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		String message = extractIntent(intent);
		if (message != null)
			binding.messageInput.setText(message);
	}

	private String extractIntent(Intent intent) {
		String action = intent.getAction();
		if (action == null)
			return null;
		if (!action.equals(Intent.ACTION_SEND))
			return null;
		String type = intent.getType();
		if (type == null)
			return null;
		if (!type.equals("text/plain"))
			return null;
		return intent.getStringExtra(Intent.EXTRA_TEXT);
	}

	private void setNoiseSymbols(int newNoiseSymbols) {
		if (noiseSymbols == newNoiseSymbols)
			return;
		noiseSymbols = newNoiseSymbols;
		updateNoiseSymbolsMenu();
	}

	private void updateNoiseSymbolsMenu() {
		switch (noiseSymbols) {
			case 0:
				menu.findItem(R.id.action_disable_noise).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_noise_quarter_second).setChecked(true);
				break;
			case 3:
				menu.findItem(R.id.action_set_noise_half_second).setChecked(true);
				break;
			case 6:
				menu.findItem(R.id.action_set_noise_one_second).setChecked(true);
				break;
			case 11:
				menu.findItem(R.id.action_set_noise_two_seconds).setChecked(true);
				break;
			case 22:
				menu.findItem(R.id.action_set_noise_four_seconds).setChecked(true);
				break;
		}
	}

	private void setOutputRate(int newSampleRate) {
		if (audioTrack != null && audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) return;
		outputRate = newSampleRate;
		recordRate = newSampleRate;
		updateOutputRateMenu();
		initAudioTrack();
		initAudioRecord(true);
	}

	private void updateOutputRateMenu() {
		switch (outputRate) {
			case 8000:
				menu.findItem(R.id.action_set_output_rate_8000).setChecked(true);
				break;
			case 16000:
				menu.findItem(R.id.action_set_output_rate_16000).setChecked(true);
				break;
			case 32000:
				menu.findItem(R.id.action_set_output_rate_32000).setChecked(true);
				break;
		}
	}

	private void updateRecordChannelMenu() {
		switch (recordChannel) {
			case 0:
				menu.findItem(R.id.action_set_record_channel_default).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_record_channel_first).setChecked(true);
				break;
			case 2:
				menu.findItem(R.id.action_set_record_channel_second).setChecked(true);
				break;
			case 3:
				menu.findItem(R.id.action_set_record_channel_summation).setChecked(true);
				break;
			case 4:
				menu.findItem(R.id.action_set_record_channel_analytic).setChecked(true);
				break;
		}
	}

	private void updateAudioSourceMenu() {
		switch (audioSource) {
			case MediaRecorder.AudioSource.DEFAULT:
				menu.findItem(R.id.action_set_source_default).setChecked(true);
				break;
			case MediaRecorder.AudioSource.MIC:
				menu.findItem(R.id.action_set_source_microphone).setChecked(true);
				break;
			case MediaRecorder.AudioSource.CAMCORDER:
				menu.findItem(R.id.action_set_source_camcorder).setChecked(true);
				break;
			case MediaRecorder.AudioSource.VOICE_RECOGNITION:
				menu.findItem(R.id.action_set_source_voice_recognition).setChecked(true);
				break;
			case MediaRecorder.AudioSource.UNPROCESSED:
				menu.findItem(R.id.action_set_source_unprocessed).setChecked(true);
				break;
		}
	}

	private void setOutputChannel(int newChannelSelect) {
		if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
			return;
		if (outputChannel == newChannelSelect)
			return;
		outputChannel = newChannelSelect;
		updateOutputChannelMenu();
		initAudioTrack();
	}

	private void updateOutputChannelMenu() {
		switch (outputChannel) {
			case 0:
				menu.findItem(R.id.action_set_output_channel_default).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_output_channel_first).setChecked(true);
				break;
			case 2:
				menu.findItem(R.id.action_set_output_channel_second).setChecked(true);
				break;
			case 4:
				menu.findItem(R.id.action_set_output_channel_analytic).setChecked(true);
				break;
		}
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		getMenuInflater().inflate(R.menu.menu_main, menu);
		menu.findItem(R.id.action_set_source_unprocessed).setEnabled(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N);
		this.menu = menu;
		updateOutputRateMenu();
		updateOutputChannelMenu();
		updateRecordChannelMenu();
		updateAudioSourceMenu();
		updateNoiseSymbolsMenu();
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		int id = item.getItemId();
		if (id == R.id.action_delete_messages) {
			deleteMessages();
			return true;
		}
		if (id == R.id.action_vibration_settings) {
			showVibrationSettings();
			return true;
		}
		if (id == R.id.action_set_output_rate_8000) {
			setOutputRate(8000);
			return true;
		}
		if (id == R.id.action_set_output_rate_16000) {
			setOutputRate(16000);
			return true;
		}
		if (id == R.id.action_set_output_rate_32000) {
			setOutputRate(32000);
			return true;
		}
		if (id == R.id.action_set_output_channel_default) {
			setOutputChannel(0);
			return true;
		}
		if (id == R.id.action_set_output_channel_first) {
			setOutputChannel(1);
			return true;
		}
		if (id == R.id.action_set_output_channel_second) {
			setOutputChannel(2);
			return true;
		}
		if (id == R.id.action_set_output_channel_analytic) {
			setOutputChannel(4);
			return true;
		}
		if (id == R.id.action_set_record_channel_default) {
			setRecordChannel(0);
			return true;
		}
		if (id == R.id.action_set_record_channel_first) {
			setRecordChannel(1);
			return true;
		}
		if (id == R.id.action_set_record_channel_second) {
			setRecordChannel(2);
			return true;
		}
		if (id == R.id.action_set_record_channel_summation) {
			setRecordChannel(3);
			return true;
		}
		if (id == R.id.action_set_record_channel_analytic) {
			setRecordChannel(4);
			return true;
		}
		if (id == R.id.action_set_source_default) {
			setAudioSource(MediaRecorder.AudioSource.DEFAULT);
			return true;
		}
		if (id == R.id.action_set_source_microphone) {
			setAudioSource(MediaRecorder.AudioSource.MIC);
			return true;
		}
		if (id == R.id.action_set_source_camcorder) {
			setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
			return true;
		}
		if (id == R.id.action_set_source_voice_recognition) {
			setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION);
			return true;
		}
		if (id == R.id.action_set_source_unprocessed) {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
				setAudioSource(MediaRecorder.AudioSource.UNPROCESSED);
				return true;
			}
			return false;
		}
		if (id == R.id.action_edit_call_sign) {
			editCallSign();
			return true;
		}
		if (id == R.id.action_set_carrier_frequency) {
			setCarrierFrequency();
			return true;
		}
		if (id == R.id.action_disable_noise) {
			setNoiseSymbols(0);
			return true;
		}
		if (id == R.id.action_set_noise_quarter_second) {
			setNoiseSymbols(1);
			return true;
		}
		if (id == R.id.action_set_noise_half_second) {
			setNoiseSymbols(3);
			return true;
		}
		if (id == R.id.action_set_noise_one_second) {
			setNoiseSymbols(6);
			return true;
		}
		if (id == R.id.action_set_noise_two_seconds) {
			setNoiseSymbols(11);
			return true;
		}
		if (id == R.id.action_set_noise_four_seconds) {
			setNoiseSymbols(22);
			return true;
		}
		if (id == R.id.action_enable_night_mode) {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
			return true;
		}
		if (id == R.id.action_disable_night_mode) {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
			return true;
		}
		if (id == R.id.action_privacy_policy) {
			showTextPage(getString(R.string.privacy_policy), getString(R.string.privacy_policy_text));
			return true;
		}
		if (id == R.id.action_about) {
			showTextPage(getString(R.string.about), getString(R.string.about_text, getVersionString()));
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	@Nullable
	private String getVersionString() {
		String version;
		try {
			PackageInfo packageInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
			version = packageInfo.versionName;
		} catch (PackageManager.NameNotFoundException ignored) {
			version = "N/A";
		}
		return version;
	}

	private void deleteMessages() {
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.delete_messages)
			.setMessage(R.string.delete_messages_prompt)
			.setPositiveButton(R.string.delete, (dialog, which) -> {
				messages.clear();
				SharedPreferences pref = getPreferences(Context.MODE_PRIVATE);
				SharedPreferences.Editor editor = pref.edit();
				for (int i = 0; i < 100; ++i)
					editor.remove("m" + i);
				editor.apply();
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void forcedQuit() {
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.force_quit)
			.setMessage(R.string.force_quit_prompt)
			.setPositiveButton(R.string.quit, (dialog, which) -> {
				storeSettings();
				System.exit(0);
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void updateMessageCapacity(TextView view, String text) { int bytes = text.getBytes(StandardCharsets.UTF_8).length; view.setText(getString(R.string.bytes_remaining, Math.max(0, 170 - bytes))); view.setTextColor(getColor(bytes > 170 ? android.R.color.holo_red_light : R.color.or_text_secondary)); }

	private void transmitMessage(String message) {
		if (message.getBytes(StandardCharsets.UTF_8).length > 170) return;
		stopListening();
		byte[] mesg = Arrays.copyOf(message.getBytes(StandardCharsets.UTF_8), payload.length);
		if (message.length() == 0)
			addLine(callSign.trim(), getString(R.string.sent_ping));
		else
			addMessage(callSign.trim(), getString(R.string.transmitted), new String(mesg).trim());
		for (int i = 0; i < 5; ++i) {
			produceEncoder(outputBuffer, outputChannel);
			audioTrack.write(outputBuffer, 0, outputBuffer.length);
		}
		audioTrack.play();
		setStatus(getString(R.string.transmitting));
	}

	private void setInputType(ViewGroup np, int it) {
		int count = np.getChildCount();
		for (int i = 0; i < count; i++) {
			final View child = np.getChildAt(i);
			if (child instanceof ViewGroup) {
				setInputType((ViewGroup) child, it);
			} else if (child instanceof EditText) {
				EditText et = (EditText) child;
				et.setInputType(it);
				break;
			}
		}
	}

	private String[] carrierValues(int minCarrierFrequency, int maxCarrierFrequency) {
		int count = (maxCarrierFrequency - minCarrierFrequency) / 50 + 1;
		String[] values = new String[count];
		for (int i = 0; i < count; ++i)
			values[i] = String.format(Locale.US, "%d", i * 50 + minCarrierFrequency);
		return values;
	}

	private void setCarrierFrequency() {
		View view = getLayoutInflater().inflate(R.layout.carrier_frequency, null);
		NumberPicker picker = view.findViewById(R.id.carrier);
		int maxCarrierFrequency = 3000;
		int minCarrierFrequency = outputChannel == 4 ? -maxCarrierFrequency : 1000;
		if (carrierFrequency < minCarrierFrequency || carrierFrequency > maxCarrierFrequency)
			carrierFrequency = 1500;
		picker.setMinValue(0);
		picker.setDisplayedValues(null);
		picker.setMaxValue((maxCarrierFrequency - minCarrierFrequency) / 50);
		picker.setValue((carrierFrequency - minCarrierFrequency) / 50);
		picker.setDisplayedValues(carrierValues(minCarrierFrequency, maxCarrierFrequency));
		setInputType(picker, InputType.TYPE_CLASS_NUMBER);
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.carrier_frequency);
		builder.setView(view);
		builder.setNegativeButton(R.string.cancel, null);
		builder.setPositiveButton(R.string.okay, (dialogInterface, i) -> carrierFrequency = picker.getValue() * 50 + minCarrierFrequency);
		builder.show();
	}

	private void editCallSign() {
		View view = getLayoutInflater().inflate(R.layout.call_sign, null);
		EditText edit = view.findViewById(R.id.call);
		edit.setText(callSign);
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.call_sign);
		builder.setView(view);
		builder.setNegativeButton(R.string.cancel, null);
		builder.setPositiveButton(R.string.okay, (dialogInterface, i) -> callSign = edit.getText().toString());
		builder.show();
	}

	private void showTextPage(String title, String message) {
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setNeutralButton(R.string.close, null);
		builder.setTitle(title);
		builder.setMessage(message);
		builder.show();
	}

	@Override
	protected void onResume() {
		if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
				&& !BackgroundReceptionService.isRunning())
			startBackgroundReception();
		startListening();
		super.onResume();
	}

	@Override
	protected void onPause() {
		// The foreground microphone service keeps reception active while the UI is hidden.
		storeSettings();
		super.onPause();
	}

	@Override
	protected void onDestroy() {
		if (!BackgroundReceptionService.isRunning()) {
			if (audioRecord != null) {
				if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING)
					audioRecord.stop();
				audioRecord.release();
				audioRecord = null;
			}
			if (audioTrack != null) {
				if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
					audioTrack.stop();
				audioTrack.release();
				audioTrack = null;
			}
			destroyEncoder();
			destroyDecoder();
		}
		super.onDestroy();
	}
}
