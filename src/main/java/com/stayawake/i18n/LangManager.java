package com.stayawake.i18n;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LangManager {
	private static final Logger logger = LoggerFactory.getLogger(LangManager.class);
	public static final String DEFAULT_LOCALE = "en_US";

	private static final Map<String, String> SUPPORTED_LOCALES = createSupportedLocales();

	private record LocaleBundle(String locale, Map<String, String> entries) {
	}

	private final Map<String, String> fallbackEntries;
	private volatile LocaleBundle currentBundle;

	public LangManager(String initialLocale) {
		this.fallbackEntries = loadLangResource(DEFAULT_LOCALE);
		this.currentBundle = new LocaleBundle(DEFAULT_LOCALE, fallbackEntries);
		setLocale(initialLocale);
	}

	private static Map<String, String> createSupportedLocales() {
		Map<String, String> map = new LinkedHashMap<>();
		map.put("en_US", "English (US)");
		map.put("ko_KR", "한국어 (KR)");
		return Collections.unmodifiableMap(map);
	}

	public static Map<String, String> getSupportedLocales() {
		return SUPPORTED_LOCALES;
	}

	public static String detectDefaultLocale() {
		Locale sys = Locale.getDefault();
		String exact = sys.getLanguage() + "_" + sys.getCountry();
		if (SUPPORTED_LOCALES.containsKey(exact)) {
			return exact;
		}
		for (String key : SUPPORTED_LOCALES.keySet()) {
			if (key.startsWith(sys.getLanguage() + "_")) {
				return key;
			}
		}
		return DEFAULT_LOCALE;
	}

	public synchronized void setLocale(String localeCode) {
		String target = (localeCode == null || localeCode.isBlank()) ? DEFAULT_LOCALE : localeCode.trim();
		if (DEFAULT_LOCALE.equals(target)) {
			this.currentBundle = new LocaleBundle(DEFAULT_LOCALE, fallbackEntries);
			return;
		}
		Map<String, String> loaded = loadLangResource(target);
		if (loaded.isEmpty()) {
			logger.warn("Locale resource missing, applying fallback: requested={}, fallback={}", target,
					DEFAULT_LOCALE);
			this.currentBundle = new LocaleBundle(DEFAULT_LOCALE, fallbackEntries);
		} else {
			this.currentBundle = new LocaleBundle(target, loaded);
			logger.info("Locale loaded: locale={}, entryCount={}", target, loaded.size());
		}
	}

	public String getCurrentLocale() {
		return currentBundle.locale();
	}

	public String get(String key, Object... args) {
		LocaleBundle bundle = this.currentBundle;
		String template = bundle.entries().get(key);
		if (template == null) {
			template = fallbackEntries.get(key);
			if (template != null && !DEFAULT_LOCALE.equals(bundle.locale())) {
				logger.warn("Missing translation key, using fallback: locale={}, key={}", bundle.locale(), key);
			}
		}
		if (template == null) {
			logger.warn("Translation key not found in any bundle: locale={}, key={}", bundle.locale(), key);
			return key;
		}
		if (args == null || args.length == 0) {
			return template;
		}
		try {
			return MessageFormat.format(template, args);
		} catch (IllegalArgumentException e) {
			logger.warn("Message formatting failed: key={}, pattern={}", key, template, e);
			return template;
		}
	}

	private Map<String, String> loadLangResource(String localeCode) {
		String resourcePath = "/lang/" + localeCode + ".lang";
		Map<String, String> parsed = new LinkedHashMap<>();
		try (InputStream is = LangManager.class.getResourceAsStream(resourcePath)) {
			if (is == null) {
				logger.warn("Lang resource not found on classpath: path={}", resourcePath);
				return Collections.emptyMap();
			}
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
				String line;
				int lineNumber = 0;
				while ((line = reader.readLine()) != null) {
					lineNumber++;
					String trimmed = line.trim();
					if (trimmed.isEmpty() || trimmed.startsWith("#")) {
						continue;
					}
					int eqIndex = line.indexOf('=');
					if (eqIndex <= 0) {
						logger.warn("Malformed lang entry ignored: path={}, line={}", resourcePath, lineNumber);
						continue;
					}
					String key = line.substring(0, eqIndex).trim();
					String value = line.substring(eqIndex + 1).replace("\\n", "\n");
					parsed.put(key, value);
				}
			}
		} catch (IOException e) {
			logger.error("Failed reading lang resource: path={}", resourcePath, e);
			return Collections.emptyMap();
		}
		return Map.copyOf(parsed);
	}

	public static List<String> getSupportedLocaleCodes() {
		return List.copyOf(SUPPORTED_LOCALES.keySet());
	}
}