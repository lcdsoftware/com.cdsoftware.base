// SPDX-License-Identifier: GPL-2.0-or-later
package com.cdsoftware.lirionizer.process;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** Publishes bundled assets and an adapter without replacing either native JSP. */
final class HomeTheme {
	private static final List<String> BRANDS = List.of("lirion", "primware");
	private static final String TEMPLATES = "resources/templates/";
	private static final String NATIVE = "idempiere-13";
	// The two native JSPs are release-13 resources, not daily-build-specific.
	// Verified against upstream release-13 through c4fceddbd21472217ba6294c6b597922c878f191
	// (2026-12-20) and the unmodified Oct 1, Nov 18 and Dec 1 distributions.
	// Never restore another release or overwrite an unrecognized custom page.
	private static final String RECOVERY_PAYLOAD = "13.0.0.202612011317";
	private static final List<String> LEGACY_DISPATCHERS = List.of(
			"c55f26592fa5906d4060f936b67e9a3b93c24c96e23659820394e3e00e6a641f",
			"d8f76042ee938a7f7532498bf81d3369a2bb717441b2382306bb97926e0d4532");

	private HomeTheme() {
	}

	static synchronized String install(String prefix, Path server, Path config) throws IOException {
		return install(prefix, server, config, null);
	}

	static synchronized String install(String prefix, Path server, Path config, String build) throws IOException {
		String brand = prefix == null ? "" : prefix.strip().toLowerCase(Locale.ROOT);
		if (!BRANDS.contains(brand))
			throw new IllegalArgumentException("Seleccione Lirion o Primware.");
		Path templates = server.resolve(TEMPLATES);
		Path original = templates.resolve(NATIVE);
		if (Files.isSymbolicLink(config))
			config = config.toRealPath();
		if (!Files.isRegularFile(server.resolve(NATIVE + ".jsp"))
				|| !Files.isRegularFile(server.resolve("idempiere.jsp"))
				|| !Files.readString(server.resolve("idempiere.jsp")).contains("Prop.HOMEPAGE")) {
			// Verify all assets before changing the live landing page.
			for (String candidate : BRANDS)
				loadAssets(candidate, original);
			restoreKnownLegacy(server, config, build);
		}

		Properties current = new Properties();
		boolean existing = Files.exists(config);
		if (existing) {
			try (InputStream in = Files.newInputStream(config)) {
				current.load(in);
			}
		}
		Properties settings = defaults(brand);
		String name = settings.getProperty("ClientName");
		mergeOverrides(current, settings, server);
		String template = "cds-" + brand;
		settings.setProperty("TemplateName", template);

		// A System brand change must work on the next request without running the process again.
		Map<Path, byte[]> assets = new LinkedHashMap<>();
		for (String candidate : BRANDS) {
			Path directory = templates.resolve("cds-" + candidate);
			for (var asset : loadAssets(candidate, original).entrySet())
				assets.put(directory.resolve(asset.getKey()), asset.getValue());
		}
		byte[] mode = resource("mode.js");
		byte[] adapter = resource("cds-home.jsp");
		for (String candidate : BRANDS) {
			Path root = templates.resolve("cds-" + candidate);
			for (Path directory : List.of(root, root.resolve("images"), root.resolve("styles"))) {
				if (Files.isSymbolicLink(directory))
					throw new IOException("Directorio de tema no válido: " + directory);
				Files.createDirectories(directory);
			}
		}
		for (var asset : assets.entrySet())
			publish(asset.getKey(), asset.getValue());
		publish(templates.resolve("cds-home-mode.js"), mode);
		publish(server.resolve("cds-home.jsp"), adapter);

		if (!settings.equals(current)) {
			Path backup = config.resolveSibling(config.getFileName() + ".pre-lirionizer");
			if (existing && !Files.exists(backup))
				Files.copy(config, backup);
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			settings.store(bytes, "iDempiere 13 - " + name);
			publish(config, bytes.toByteArray());
		}
		return name;
	}

	/**
	 * Repairs only the byte-for-byte copies shipped by the previous Lirionizer.
	 * The backup is outside the public bundle and is written before either JSP.
	 */
	private static void restoreKnownLegacy(Path server, Path config, String build) throws IOException {
		Path dispatcher = server.resolve("idempiere.jsp");
		Path nativePage = server.resolve(NATIVE + ".jsp");
		if (!isRecoveryRelease(build))
			throw recoveryRequired("Versión de iDempiere no compatible con estos JSP: " + build);
		if (!Files.isRegularFile(dispatcher) || Files.isSymbolicLink(dispatcher) || Files.isSymbolicLink(nativePage))
			throw recoveryRequired("El dispatcher falta o alguno de los JSP no es un archivo ordinario.");
		byte[] oldDispatcher = Files.readAllBytes(dispatcher);
		byte[] originalDispatcher = resource("native/" + RECOVERY_PAYLOAD + "/idempiere.jsp");
		byte[] originalPage = resource("native/" + RECOVERY_PAYLOAD + "/idempiere-13.jsp");
		String dispatcherHash = sha256(oldDispatcher);
		boolean legacy = LEGACY_DISPATCHERS.contains(dispatcherHash);
		boolean nativeDispatcher = MessageDigest.isEqual(oldDispatcher, originalDispatcher);
		if (!legacy && !nativeDispatcher)
			throw recoveryRequired("Dispatcher personalizado/no reconocido; SHA-256: " + dispatcherHash);
		boolean missingPage = !Files.exists(nativePage);
		if (!missingPage && (!Files.isRegularFile(nativePage)
				|| !MessageDigest.isEqual(Files.readAllBytes(nativePage), originalPage)))
			throw recoveryRequired("idempiere-13.jsp no coincide con el original verificado.");
		Path backupParent = config.getParent();
		if (backupParent == null || !Files.isDirectory(backupParent)
				|| backupParent.toRealPath().startsWith(server.toRealPath()))
			throw new IOException("No se puede respaldar el inicio fuera del directorio web.");
		Path backup = Files.createTempDirectory(backupParent, "home-jsp-pre-lirionizer-");
		Files.copy(dispatcher, backup.resolve("idempiere.jsp"));
		if (!missingPage)
			Files.copy(nativePage, backup.resolve("idempiere-13.jsp"));
		if (missingPage)
			publish(nativePage, originalPage);
		if (legacy)
			publish(dispatcher, originalDispatcher);
	}

	/** Match the OSGi release, ignoring the daily build qualifier. */
	private static boolean isRecoveryRelease(String build) {
		if (build == null)
			return false;
		try {
			org.osgi.framework.Version version = org.osgi.framework.Version.parseVersion(build);
			return version.getMajor() == 13 && version.getMinor() == 0 && version.getMicro() == 0;
		} catch (IllegalArgumentException invalid) {
			return false;
		}
	}

	private static IOException recoveryRequired(String reason) {
		return new IOException("Restaure las páginas originales de iDempiere 13 antes de aplicar el tema. "
				+ "La recuperación automática requiere iDempiere 13.0.0 y una página anterior reconocida. " + reason);
	}

	private static String sha256(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	// Read the complete theme before touching an active installation. Ignore legacy attachments.
	private static Map<String, byte[]> loadAssets(String brand, Path original) throws IOException {
		Map<String, byte[]> assets = new LinkedHashMap<>();
		for (String image : List.of("favicon.ico", "resource.png", "wiki.png", "support.png", "forum.png", "issue.png")) {
			String file = "images/" + image;
			assets.put(file, Files.readAllBytes(original.resolve(file)));
		}
		for (String social : List.of("img_soc5.png", "img_soc6.png", "img_soc7.png")) {
			String file = "images/" + social;
			if (Files.isRegularFile(original.resolve(file)))
				assets.put(file, Files.readAllBytes(original.resolve(file)));
		}
		byte[] logo = resource(brand + ".png");
		assets.put("images/idempiere-logo.png", logo);
		assets.put("images/idempiere-square.png", logo);
		assets.put("images/dashboard.svg", resource("dashboard.svg"));
		ByteArrayOutputStream css = new ByteArrayOutputStream();
		css.write(resource(brand + ".css"));
		css.write(resource("template.css"));
		assets.put("styles/template.css", css.toByteArray());
		return assets;
	}

	private static Properties defaults(String brand) throws IOException {
		Properties properties = new Properties();
		for (String file : List.of("defaults.properties", brand + ".properties")) {
			try (InputStream in = open(file)) {
				properties.load(in);
			}
		}
		return properties;
	}

	private static void mergeOverrides(Properties current, Properties settings, Path server) throws IOException {
		String template = current.getProperty("TemplateName", "");
		boolean legacy = BRANDS.contains(template);
		Properties previous = new Properties();
		Path nativeConfig = server.resolve("org/bmlaurus/home/home.properties");
		if (template.startsWith("cds-") && BRANDS.contains(template.substring(4))) {
			previous = defaults(template.substring(4));
		} else if (Files.isRegularFile(nativeConfig)) {
			try (InputStream in = Files.newInputStream(nativeConfig)) {
				previous.load(in);
			}
		}
		for (String key : current.stringPropertyNames()) {
			String value = current.getProperty(key);
			if (List.of("TemplateName", "TemplatePath", "Homepage").contains(key))
				continue;
			if (settings.containsKey(key) && value.equals(previous.getProperty(key)))
				continue;
			if (legacy && legacyDefault(key, value))
				continue;
			settings.setProperty(key, value);
		}
	}

	// Both v12 ZIPs called their template "lirion". Drop obsolete defaults, not client overrides.
	private static boolean legacyDefault(String key, String value) {
		return switch (key) {
			case "Title", "ClientName" -> value.matches("P&aacute;gina de inicio de (Lirion|Primware)");
			case "Credits" -> value.matches("Bienvenido a (Lirion|Primware)");
			case "iDempiereMonitorText" -> value.matches("Monitor de servidor (Lirion|Primware)");
			case "WebUiText" -> "Login".equals(value);
			case "LocalSupportText" -> "Soporte en linea".equals(value);
			case "ResourceText" -> "Recursos".equals(value);
			case "WikiText" -> "Wiki".equals(value);
			case "SupportRequestText" -> "Web Site".equals(value);
			case "OptionText" -> "involucrarse".equals(value);
			case "FelixText" -> "Consola Felix".equals(value);
			case "ForumsLink" -> "http://groups.google.com/group/idempiere".equals(value);
			case "Copyriright" -> true;
			default -> key.endsWith("Link") && value.matches("(?i)https?://(lirion|primware)\\.net/?(#contact)?");
		};
	}

	private static InputStream open(String file) throws IOException {
		InputStream in = HomeTheme.class.getResourceAsStream("/home/" + file);
		if (in == null)
			throw new IOException("Falta el recurso del tema: " + file);
		return in;
	}

	private static byte[] resource(String file) throws IOException {
		try (InputStream in = open(file)) {
			return in.readAllBytes();
		}
	}

	private static void publish(Path target, byte[] bytes) throws IOException {
		Path staging = Files.createTempFile(target.getParent(), ".lirionizer-", ".tmp");
		try {
			Files.write(staging, bytes);
			Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(staging);
		}
	}
}
