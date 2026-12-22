// SPDX-License-Identifier: GPL-2.0-or-later
package com.cdsoftware.lirionizer.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.util.zip.ZipInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HomeThemeTest {
	@TempDir Path server;
	private Path config;
	private Path templates;
	private Path original;

	@BeforeEach
	void prepare() throws IOException {
		config = server.resolve("custom home.properties");
		templates = server.resolve("resources/templates");
		original = Files.createDirectories(templates.resolve("idempiere-13/images"));
		Files.writeString(server.resolve("idempiere.jsp"), "Prop.HOMEPAGE");
		Files.writeString(server.resolve("idempiere-13.jsp"), "native page");
		for (String file : List.of("favicon.ico", "resource.png", "wiki.png", "support.png", "forum.png", "issue.png"))
			Files.writeString(original.resolve(file), file);
	}

	@Test
	void usesNativePageAndResourcesForBothThemes() throws IOException {
		Files.writeString(original.resolve("img_soc5.png"), "custom icon");
		for (String brand : List.of("lirion", "primware")) {
			HomeTheme.install(brand, server, config);
			Properties p = settings();
			assertThat(p.getProperty("Homepage")).isEqualTo("cds-home.jsp");
			assertThat(p.getProperty("TemplateName")).isEqualTo("cds-" + brand);
			assertThat(p.getProperty("WebUiLink")).isEqualTo("/webui/index.zul");
			assertThat(p.getProperty("WebUiText")).isEqualTo("Iniciar sesión");
			assertThat(p.getProperty("OptionLink")).isEqualTo("https://" + brand + ".net/");
			Path root = templates.resolve("cds-" + brand);
			assertThat(Files.readString(root.resolve("styles/template.css"))).contains("@media", "dashboard.svg");
			assertThat(Files.readString(root.resolve("images/img_soc5.png"))).isEqualTo("custom icon");
			try (InputStream logo = getClass().getResourceAsStream("/home/" + brand + ".png")) {
				byte[] expected = logo.readAllBytes();
				for (String file : List.of("idempiere-logo.png", "idempiere-square.png"))
					assertThat(Files.readAllBytes(root.resolve("images/" + file))).isEqualTo(expected);
			}
		}
		assertThat(Files.readString(server.resolve("idempiere.jsp"))).isEqualTo("Prop.HOMEPAGE");
		assertThat(Files.readString(server.resolve("idempiere-13.jsp"))).isEqualTo("native page");
	}

	@Test
	void oneRunInstallsBothBrandsAndKeepsTheRequestedFallback() throws IOException {
		HomeTheme.install("primware", server, config);
		assertThat(settings().getProperty("TemplateName")).isEqualTo("cds-primware");
		for (String brand : List.of("lirion", "primware")) {
			Path root = templates.resolve("cds-" + brand);
			assertThat(Files.readString(root.resolve("styles/template.css"))).contains(brand + "-dark");
			try (InputStream logo = getClass().getResourceAsStream("/home/" + brand + ".png")) {
				assertThat(Files.readAllBytes(root.resolve("images/idempiere-logo.png"))).isEqualTo(logo.readAllBytes());
			}
		}
		assertThat(Files.readString(server.resolve("cds-home.jsp")))
				.contains("MSysConfig.getValue(MSysConfig.ZK_THEME, \"\", 0, 0)", "brandedHome(buffer.getString(), activeTheme)")
				.doesNotContain("Prop.setProperty", "PRIM_THEME_BRAND", "PRIM_THEME_DARK_PALETTE");
	}

	@Test
	void upgradesAndRepairsTheNativeAdapterWithoutOverwritingPreferences() throws IOException {
		Files.writeString(config, "Homepage=idempiere-13.jsp\nTemplateName=cds-lirion\nClientName=Original\n");
		HomeTheme.install("lirion", server, config);
		Path mode = templates.resolve("cds-home-mode.js");
		Path adapter = server.resolve("cds-home.jsp");
		assertThat(Files.readString(adapter)).contains("include file=\"idempiere-13.jsp\"", "cds-home-mode.js",
				"AD_Client_ID=0 AND AD_Org_ID=0", "COALESCE(AD_Role_ID,0)=0", "COALESCE(AD_User_ID,0)=0");
		assertThat(Files.readString(mode)).contains("prim.theme.mode", "pageshow", "prefers-color-scheme")
				.doesNotContain("setItem", "removeItem");
		Files.delete(mode);
		Files.delete(adapter);
		HomeTheme.install("primware", server, config);
		assertThat(mode).exists();
		assertThat(adapter).exists();
		assertThat(settings().getProperty("ClientName")).isEqualTo("Original");
	}

	@Test
	void preservesOverridesAndOriginalBackupAcrossSwitches() throws IOException {
		String initial = "WebUiLink=/custom\nSupportLink=https://support.example.org\nClientName=A & B\nSocial5=/social\nExtra=yes\n";
		Files.writeString(config, initial);
		for (String brand : List.of("LIRION", "Primware", "lirion")) {
			HomeTheme.install(brand, server, config);
			Properties p = settings();
			assertThat(p.getProperty("WebUiLink")).isEqualTo("/custom");
			assertThat(p.getProperty("SupportLink")).isEqualTo("https://support.example.org");
			assertThat(p.getProperty("ClientName")).isEqualTo("A & B");
			assertThat(p.getProperty("Social5")).isEqualTo("/social");
			assertThat(p.getProperty("Extra")).isEqualTo("yes");
			assertThat(Files.readString(server.resolve("custom home.properties.pre-lirionizer"))).isEqualTo(initial);
		}
	}

	@Test
	void migratesLegacySharedFolderAndEncodedTitle() throws IOException {
		Files.writeString(config, "TemplateName=lirion\nTemplatePath=file:///old/lirionTemplate/\n"
				+ "Title=P&aacute;gina de inicio de Lirion\nSupportLink=https://Lirion.net/\nWebUiText=Acceder\n");
		HomeTheme.install("primware", server, config);
		Properties p = settings();
		assertThat(p.getProperty("TemplatePath")).isEqualTo("/resources/templates/");
		assertThat(p.getProperty("Title")).isEqualTo("Primware | Inicio");
		assertThat(p.getProperty("SupportLink")).isEqualTo("https://primware.net/#contact");
		assertThat(p.getProperty("WebUiText")).isEqualTo("Acceder");
	}

	@Test
	void recognizesNativeDefaultsAndReinstallsMissingAssets() throws IOException {
		Path stock = Files.createDirectories(server.resolve("org/bmlaurus/home")).resolve("home.properties");
		Files.writeString(stock, "WebUiText=Login\nWebUiLink=/webui/\n");
		Files.copy(stock, config);
		HomeTheme.install("lirion", server, config);
		assertThat(settings().getProperty("WebUiText")).isEqualTo("Iniciar sesión");
		byte[] before = Files.readAllBytes(config);
		Path logo = templates.resolve("cds-lirion/images/idempiere-logo.png");
		Files.delete(logo);
		HomeTheme.install("lirion", server, config);
		assertThat(Files.size(logo)).isPositive();
		assertThat(Files.readAllBytes(config)).isEqualTo(before);
	}

	@Test
	void rejectsEmptyAndUnknownThemes() {
		for (String prefix : new String[] {null, " ", "../lirion", "other"})
			assertThrows(IllegalArgumentException.class, () -> HomeTheme.install(prefix, server, config));
		assertThat(config).doesNotExist();
	}

	@Test
	void failsBeforeChangingActiveConfigurationOrAssets() throws IOException {
		HomeTheme.install("primware", server, config);
		byte[] before = Files.readAllBytes(config);
		Files.delete(original.resolve("issue.png"));
		assertThrows(IOException.class, () -> HomeTheme.install("lirion", server, config));
		assertThat(Files.readAllBytes(config)).isEqualTo(before);
		assertThat(Files.readString(templates.resolve("cds-lirion/images/issue.png"))).isEqualTo("issue.png");
	}

	@Test
	void refusesLegacyDispatcherWithoutReplacingIt() throws IOException {
		Files.writeString(server.resolve("idempiere.jsp"), "legacy");
		assertThrows(IOException.class, () -> HomeTheme.install("lirion", server, config));
		assertThat(Files.readString(server.resolve("idempiere.jsp"))).isEqualTo("legacy");
		assertThat(config).doesNotExist();
	}

	@Test
	void recoversKnownLegacyDispatcherOnlyForTheMatchingRelease() throws IOException {
		assertRecovery("13.0.0.202612011317");
	}

	@Test
	void recoversLegacyDispatcherOnDemoNovemberBuild() throws IOException {
		assertRecovery("13.0.0.202611011238");
	}

	@Test
	void recoversLegacyDispatcherOnVerifiedOctoberBuild() throws IOException {
		assertRecovery("13.0.0.202610011216");
	}

	@Test
	void recoversLegacyDispatcherOnVerifiedNovember18Build() throws IOException {
		assertRecovery("13.0.0.202611181538");
	}

	@Test
	void recoversLegacyDispatcherOnAnotherRelease13DailyWithoutHardcodedQualifier() throws IOException {
		assertRecovery("13.0.0.202612201517");
	}

	private void assertRecovery(String build) throws IOException {
		Path web = Files.createDirectories(server.resolve("runtime"));
		Path nativeImages = Files.createDirectories(web.resolve("resources/templates/idempiere-13/images"));
		for (String name : List.of("favicon.ico", "resource.png", "wiki.png", "support.png", "forum.png", "issue.png"))
			Files.copy(original.resolve(name), nativeImages.resolve(name));
		byte[] legacy;
		try (InputStream in = HomeTheme.class.getResourceAsStream("/META-INF/2Pack_2.0.8.zip")) {
			legacy = zipMember(zipMember(in.readAllBytes(), "com.cdsoftware.base/blobs/13.dat"), "primware.idempiere.jsp");
		}
		Path dispatcher = web.resolve("idempiere.jsp");
		Files.write(dispatcher, legacy);
		assertThrows(IOException.class, () -> HomeTheme.install("primware", web, config, "14.0.0.202612011317"));
		assertThat(Files.readAllBytes(dispatcher)).isEqualTo(legacy);
		assertThat(config).doesNotExist();
		HomeTheme.install("primware", web, config, build);
		try (InputStream in = HomeTheme.class.getResourceAsStream("/home/native/13.0.0.202612011317/idempiere.jsp")) {
			assertThat(Files.readAllBytes(dispatcher)).isEqualTo(in.readAllBytes());
		}
		assertThat(web.resolve("idempiere-13.jsp")).exists();
		try (var dirs = Files.list(server)) {
			Path backup = dirs.filter(path -> path.getFileName().toString().startsWith("home-jsp-pre-lirionizer-"))
					.findFirst().orElseThrow();
			assertThat(Files.readAllBytes(backup.resolve("idempiere.jsp"))).isEqualTo(legacy);
		}
		assertThat(settings().getProperty("Homepage")).isEqualTo("cds-home.jsp");
	}

	@Test
	void refusesUnknownCustomDispatcherEvenOnSupportedBuild() throws IOException {
		Files.writeString(server.resolve("idempiere.jsp"), "custom installation");
		assertThrows(IOException.class, () -> HomeTheme.install("primware", server, config, "13.0.0.202612011317"));
		assertThat(Files.readString(server.resolve("idempiere.jsp"))).isEqualTo("custom installation");
		assertThat(config).doesNotExist();
	}

	private static byte[] zipMember(byte[] archive, String name) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
			for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (name.equals(entry.getName()))
					return zip.readAllBytes();
			}
			throw new IOException("Missing " + name);
		}
	}

	private Properties settings() throws IOException {
		Properties properties = new Properties();
		try (InputStream in = Files.newInputStream(config)) {
			properties.load(in);
		}
		return properties;
	}
}
