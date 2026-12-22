/**********************************************************************
 * This file is part of iDempiere ERP Open Source                      *
 * http://www.idempiere.org                                            *
 *                                                                     *
 * Copyright (C) Contributors                                          *
 *                                                                     *
 * This program is free software; you can redistribute it and/or       *
 * modify it under the terms of the GNU General Public License         *
 * as published by the Free Software Foundation; either version 2      *
 * of the License, or (at your option) any later version.              *
 *                                                                     *
 * This program is distributed in the hope that it will be useful,     *
 * but WITHOUT ANY WARRANTY; without even the implied warranty of      *
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the        *
 * GNU General Public License for more details.                        *
 *                                                                     *
 * You should have received a copy of the GNU General Public License   *
 * along with this program; if not, write to the Free Software         *
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston,          *
 * MA 02110-1301, USA.                                                 *
 *                                                                     *
 * Contributors:                                                       *
 * - Casa del Software                                                 *
 * - Angel Lara                                                        *
 **********************************************************************/
package com.cdsoftware.lirionizer.process;

import java.nio.file.Path;

import org.adempiere.base.annotation.Process;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.MProcessPara;
import org.compiere.model.SystemProperties;
import org.compiere.process.ProcessInfoParameter;
import org.compiere.util.Ini;
import org.eclipse.core.runtime.FileLocator;
import org.eclipse.core.runtime.Platform;
import org.osgi.framework.Bundle;

import com.cdsoftware.lirionizer.base.CustomProcess;

/** Installs both public landing pages and a fallback without replacing iDempiere's JSPs. */
@Process
public class Lirionizer extends CustomProcess {

	private String prefix;

	@Override
	protected void prepare() {
		for (ProcessInfoParameter parameter : getParameter()) {
			String name = parameter.getParameterName();
			if ("Prefix".equals(name)) {
				prefix = parameter.getParameterAsString();
			} else if (!"jettyPath".equals(name)) {
				// The legacy jettyPath parameter remains in the dictionary for compatibility.
				MProcessPara.validateUnknownParameter(getProcessInfo().getAD_Process_ID(), parameter);
			}
		}
	}

	@Override
	protected String doIt() throws Exception {
		Bundle server = Platform.getBundle("org.adempiere.server");
		if (server == null || server.getVersion().getMajor() != 13)
			throw new AdempiereException("Se requiere org.adempiere.server de iDempiere 13.");
		Path webRoot = FileLocator.getBundleFileLocation(server)
				.orElseThrow(() -> new AdempiereException("No se encontró el directorio del servidor.")).toPath();

		// Follow the same override and home directory as org.bmlaurus.home.Prop.
		String override = SystemProperties.getPropertyHomeFile();
		String home = Ini.getAdempiereHome();
		if (override == null && (home == null || home.isBlank()))
			throw new AdempiereException("No se encontró el directorio de iDempiere.");
		Path configuration = override == null ? Path.of(home, "home.properties") : Path.of(override);
		String brand = HomeTheme.install(prefix, webRoot, configuration.toAbsolutePath(), server.getVersion().toString());
		return "Portadas instaladas. ZK_THEME selecciona prim o lirion. Para los demás temas se usará " + brand + ".";
	}
}
