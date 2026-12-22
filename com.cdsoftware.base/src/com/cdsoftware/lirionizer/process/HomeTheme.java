// SPDX-License-Identifier: GPL-2.0-or-later
package com.cdsoftware.lirionizer.process;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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

	private HomeTheme() {
	}

	static synchronized String install(String prefix, Path server, Path config) throws IOException {
		String brand = prefix == null ? "" : prefix.strip().toLowerCase(Locale.ROOT);
		if (!BRANDS.contains(brand))
			throw new IllegalArgumentException("Seleccione Lirion o Primware.");
		Path templates = server.resolve(TEMPLATES);
		Path original = templates.resolve(NATIVE);
		if (!Files.isRegularFile(server.resolve(NATIVE + ".jsp"))
				|| !Files.readString(server.resolve("idempiere.jsp")).contains("Prop.HOMEPAGE"))
			throw new IOException("Restaure las páginas originales de iDempiere 13 antes de aplicar el tema.");
		if (Files.isSymbolicLink(config))
			config = config.toRealPath();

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
