package com.achour.navigation;

import android.content.Context;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.osmand.PlatformUtil;
import net.osmand.plus.OsmandApplication;
import net.osmand.plus.settings.backend.ApplicationMode;

import org.apache.commons.logging.Log;

import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.Set;

/**
 * Persists and applies the user's chosen Android TextToSpeech voice (Male / Female,
 * Offline / Online) for real turn-by-turn guidance inside JsTtsCommandPlayer.
 *
 * Ensures that switching between male and female voices takes effect immediately on the
 * active JsTtsCommandPlayer TextToSpeech instance without calling setLanguage() after setVoice().
 */
public final class AchourVoiceHelper {

	private static final Log LOG = PlatformUtil.getLog(AchourVoiceHelper.class);

	public static final String PREFS_NAME = "achour_voice_prefs";
	private static final String KEY_PREFIX = "selected_tts_voice_";
	private static final String KEY_GLOBAL_FALLBACK = "selected_tts_voice_global";
	private static final String KEY_GUIDANCE_VOLUME = "guidance_tts_volume";
	private static final String KEY_GUIDANCE_MUTED = "guidance_tts_muted";

	public static final String GENDER_FEMALE = "female";
	public static final String GENDER_MALE = "male";
	public static final String GENDER_UNKNOWN = "unknown";

	private static volatile WeakReference<TextToSpeech> activeTtsRef = new WeakReference<>(null);
	private static volatile String activeTtsLang = "de";
	private static volatile String lastAppliedVoiceName = null;

	private AchourVoiceHelper() {
	}

	public static void saveSelectedVoice(
			@NonNull Context context,
			@NonNull String langCode,
			@NonNull String voiceName
	) {
		String normLang = normalizeLang(langCode);
		SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
		prefs.edit()
				.putString(KEY_PREFIX + normLang, voiceName)
				.putString(KEY_GLOBAL_FALLBACK, voiceName)
				.commit();

		// Force re-application on next guidance utterance or immediately if active TTS matches language.
		lastAppliedVoiceName = null;
		TextToSpeech activeTts = activeTtsRef.get();
		if (activeTts != null && normLang.equals(activeTtsLang)) {
			applyVoiceByName(activeTts, normLang, voiceName);
		}
	}

	@Nullable
	public static String getSelectedVoiceName(@NonNull Context context, @NonNull String langCode) {
		SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
		return prefs.getString(KEY_PREFIX + normalizeLang(langCode), null);
	}

	public static void clearSelectedVoice(@NonNull Context context, @NonNull String langCode) {
		context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.edit()
				.remove(KEY_PREFIX + normalizeLang(langCode))
				.apply();
		lastAppliedVoiceName = null;
	}

	private static final String KEY_PROVIDER_PREFIX = "selected_osmand_provider_";

	public static void saveSelectedProvider(
			@NonNull Context context,
			@NonNull String langCode,
			@NonNull String providerDirName
	) {
		context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.edit()
				.putString(KEY_PROVIDER_PREFIX + normalizeLang(langCode), providerDirName)
				.apply();
	}

	@Nullable
	public static String getSelectedProvider(@NonNull Context context, @NonNull String langCode) {
		return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.getString(KEY_PROVIDER_PREFIX + normalizeLang(langCode), null);
	}

	public static void clearSelectedProvider(@NonNull Context context, @NonNull String langCode) {
		context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.edit()
				.remove(KEY_PROVIDER_PREFIX + normalizeLang(langCode))
				.apply();
	}

	/**
	 * Independent navigation guidance volume (0.0f .. 1.0f), persisted locally.
	 * Applied directly to Android TTS utterances via KEY_PARAM_VOLUME so device media
	 * and ringtone volumes remain untouched.
	 */
	public static float getGuidanceVolume(@NonNull Context context) {
		float raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.getFloat(KEY_GUIDANCE_VOLUME, 1.0f);
		if (Float.isNaN(raw) || Float.isInfinite(raw)) {
			return 1.0f;
		}
		return Math.max(0.0f, Math.min(1.0f, raw));
	}

	public static void saveGuidanceVolume(@NonNull Context context, float volume) {
		float clamped = Math.max(0.0f, Math.min(1.0f, volume));
		context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.edit()
				.putFloat(KEY_GUIDANCE_VOLUME, clamped)
				.commit();
	}

	public static boolean isGuidanceMuted(@NonNull Context context) {
		return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.getBoolean(KEY_GUIDANCE_MUTED, false);
	}

	public static void setGuidanceMuted(@NonNull OsmandApplication app, boolean muted) {
		app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.edit()
				.putBoolean(KEY_GUIDANCE_MUTED, muted)
				.commit();
		try {
			ApplicationMode active = app.getSettings().getApplicationMode();
			if (active != null) {
				app.getSettings().VOICE_MUTE.setModeValue(active, muted);
			}
			app.getSettings().VOICE_MUTE.setModeValue(ApplicationMode.CAR, muted);
			app.getSettings().VOICE_MUTE.setModeValue(ApplicationMode.DEFAULT, muted);
			app.getRoutingHelper().getVoiceRouter().setMute(muted);
		} catch (Throwable t) {
			LOG.warn("Failed syncing navigation mute state to OsmAnd VoiceRouter", t);
		}
	}

	public static void applySavedMuteState(@NonNull OsmandApplication app) {
		boolean muted = isGuidanceMuted(app);
		try {
			ApplicationMode active = app.getSettings().getApplicationMode();
			if (active != null) {
				app.getSettings().VOICE_MUTE.setModeValue(active, muted);
			}
			app.getRoutingHelper().getVoiceRouter().setMute(muted);
		} catch (Throwable t) {
			LOG.warn("Failed applying saved navigation mute state", t);
		}
	}

	/**
	 * Invoked via guarded reflection from JsTtsCommandPlayer.onSuccessfulTtsInit().
	 */
	public static void applySavedVoiceIfAvailable(
			@NonNull OsmandApplication app,
			@NonNull TextToSpeech tts,
			@NonNull Locale targetLocale
	) {
		try {
			String lang = normalizeLang(targetLocale.getLanguage());
			activeTtsRef = new WeakReference<>(tts);
			activeTtsLang = lang;
			String savedName = getSelectedVoiceName(app, lang);
			if (savedName == null || savedName.isEmpty()) {
				return;
			}
			applyVoiceByName(tts, lang, savedName);
		} catch (Throwable t) {
			LOG.warn("Could not apply saved Achour TTS voice", t);
		}
	}

	/**
	 * Invoked via guarded reflection from JsTtsCommandPlayer.playCommands() so runtime
	 * changes in AchourVoiceSettingsActivity update the active guidance voice immediately.
	 */
	public static void ensureActiveVoice(
			@NonNull OsmandApplication app,
			@NonNull TextToSpeech tts
	) {
		try {
			activeTtsRef = new WeakReference<>(tts);
			Voice current = tts.getVoice();
			String lang = current != null && current.getLocale() != null
					? normalizeLang(current.getLocale().getLanguage())
					: activeTtsLang;
			activeTtsLang = lang;
			String savedName = getSelectedVoiceName(app, lang);
			if (savedName == null || savedName.isEmpty()) {
				return;
			}
			if (current != null && savedName.equals(current.getName()) && savedName.equals(lastAppliedVoiceName)) {
				return;
			}
			applyVoiceByName(tts, lang, savedName);
		} catch (Throwable t) {
			LOG.warn("Could not ensure active Achour TTS voice", t);
		}
	}

	private static void applyVoiceByName(
			@NonNull TextToSpeech tts,
			@NonNull String lang,
			@NonNull String savedName
	) {
		Set<Voice> voices = tts.getVoices();
		if (voices == null || voices.isEmpty()) {
			return;
		}
		for (Voice voice : voices) {
			if (savedName.equals(voice.getName())) {
				Locale voiceLocale = voice.getLocale();
				if (voiceLocale != null && normalizeLang(voiceLocale.getLanguage()).equals(lang)) {
					int result = tts.setVoice(voice);
					if (result == TextToSpeech.SUCCESS) {
						lastAppliedVoiceName = savedName;
					}
					LOG.info("Applied Achour TTS voice '" + savedName + "' (result=" + result
							+ ", offline=" + !voice.isNetworkConnectionRequired() + ")");
				}
				return;
			}
		}
	}

	/**
	 * Honest best-effort gender classification from real Android TTS Voice metadata.
	 * Returns GENDER_UNKNOWN when the engine does not publish a reliable gender hint
	 * rather than fabricating fake gender labels.
	 */
	@NonNull
	public static String classifyGender(@NonNull Voice voice) {
		String name = voice.getName() != null ? voice.getName().toLowerCase(Locale.ROOT) : "";
		if (name.contains("female") || name.contains("#female") || name.contains("-f-") || name.endsWith("-f")) {
			return GENDER_FEMALE;
		}
		if (name.contains("male") || name.contains("#male") || name.contains("-m-") || name.endsWith("-m")) {
			return GENDER_MALE;
		}
		Set<String> features = voice.getFeatures();
		if (features != null) {
			for (String feat : features) {
				String f = feat.toLowerCase(Locale.ROOT);
				if (f.contains("female")) {
					return GENDER_FEMALE;
				}
				if (f.contains("male")) {
					return GENDER_MALE;
				}
			}
		}
		// Known Google Speech Services voice codes (actual device voices only).
		if (name.matches(".*-x-(deb|dea|nfh|ar[ade]|en[acd]|gba|gbb|gbc|sfg|tpc|ama|efu|iog).*")) {
			return GENDER_FEMALE;
		}
		if (name.matches(".*-x-(deg|deh|dec|ded|arb|arc|en[bd]|gbd|rjs|iol|iob|iom|tpd|mfm).*")) {
			return GENDER_MALE;
		}
		return GENDER_UNKNOWN;
	}

	/**
	 * Provides a human-friendly label for known Google TTS / device voices while preserving
	 * the exact underlying Android Voice ID. Never invents voices that are not installed.
	 */
	@NonNull
	public static String getFriendlyVoiceTitle(@NonNull Voice voice) {
		String raw = voice.getName() != null ? voice.getName() : "Voice";
		String n = raw.toLowerCase(Locale.ROOT);

		// German
		if (n.contains("-x-deb")) return "Marina · " + raw;
		if (n.contains("-x-dea")) return "Katja · " + raw;
		if (n.contains("-x-nfh")) return "Vicki · " + raw;
		if (n.contains("-x-deg")) return "Thomas · " + raw;
		if (n.contains("-x-deh")) return "Andreas · " + raw;
		if (n.contains("-x-dec") || n.contains("-x-ded")) return "Stefan · " + raw;

		// Arabic
		if (n.contains("-x-ara")) return "Salma (سلمى) · " + raw;
		if (n.contains("-x-ard")) return "Amira (أميرة) · " + raw;
		if (n.contains("-x-are")) return "Laila (ليلى) · " + raw;
		if (n.contains("-x-arb")) return "Tariq (طارق) · " + raw;
		if (n.contains("-x-arc")) return "Hamed (حامد) · " + raw;

		// Turkish
		if (n.contains("-x-tpc") || n.contains("-x-ama")) return "Emel · " + raw;
		if (n.contains("-x-efu")) return "Seda · " + raw;
		if (n.contains("-x-tpd")) return "Ahmet · " + raw;
		if (n.contains("-x-mfm")) return "Tolga · " + raw;

		// English
		if (n.contains("-x-gba") || n.contains("-x-gbb")) return "Sonia · " + raw;
		if (n.contains("-x-gbc")) return "Libby · " + raw;
		if (n.contains("-x-gbd")) return "Oliver · " + raw;
		if (n.contains("-x-rjs")) return "Daniel · " + raw;
		if (n.contains("-x-sfg")) return "Samantha · " + raw;
		if (n.contains("-x-iob") || n.contains("-x-iol")) return "Arthur · " + raw;

		return raw;
	}

	public static boolean isOfflineVoice(@NonNull Voice voice) {
		return !voice.isNetworkConnectionRequired();
	}

	@NonNull
	public static String getSamplePhrase(@NonNull String langCode) {
		switch (normalizeLang(langCode)) {
			case "de":
				return "In 400 Metern rechts auf die A3 Richtung Mannheim abbiegen.";
			case "ar":
				return "بعد أربعمئة متر، اتجه يميناً إلى الطريق السريع باتجاه مانهايم.";
			case "tr":
				return "400 metre sonra sağa dönerek Mannheim yönünde A3 otoyoluna girin.";
			case "en":
			default:
				return "In 400 meters, take the exit on the right onto motorway A3 toward Mannheim.";
		}
	}

	@NonNull
	public static Locale localeForLang(@NonNull String langCode) {
		switch (normalizeLang(langCode)) {
			case "de":
				return Locale.GERMAN;
			case "ar":
				return new Locale("ar");
			case "tr":
				return new Locale("tr", "TR");
			case "en":
			default:
				return Locale.UK;
		}
	}

	@NonNull
	public static String normalizeLang(@Nullable String lang) {
		if (lang == null) {
			return "en";
		}
		String lower = lang.toLowerCase(Locale.ROOT);
		if (lower.startsWith("de")) {
			return "de";
		}
		if (lower.startsWith("ar")) {
			return "ar";
		}
		if (lower.startsWith("tr")) {
			return "tr";
		}
		return "en";
	}
}
