<%@ page import="org.compiere.model.MSysConfig,org.compiere.model.SystemProperties,org.compiere.util.DB,org.osgi.framework.Bundle,org.osgi.framework.FrameworkUtil" %>
<%!
    // Never resolve a session, tenant, role or user on this public route.
    private String systemTheme() {
        try {
            if (FrameworkUtil.getBundle(DB.class) != null) {
                String theme = SystemProperties.getZkTheme();
                if (theme == null || theme.isEmpty())
                    theme = MSysConfig.getValue(MSysConfig.ZK_THEME, "", 0, 0);
                if ("prim".equals(theme) || "lirion".equals(theme)) return theme;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // Keep the installed fallback while the System configuration is unavailable.
        }
        return "";
    }

    // Only replace the shipped defaults in this response. Prop is shared by all requests.
    private String brandedHome(String html, String theme) {
        boolean lirion = "lirion".equals(theme);
        if (!lirion && !"prim".equals(theme)) return html;
        String from = lirion ? "Primware" : "Lirion";
        String to = lirion ? "Lirion" : "Primware";
        String oldKey = from.toLowerCase(java.util.Locale.ROOT);
        String newKey = to.toLowerCase(java.util.Locale.ROOT);
        String oldPath = "/resources/templates/cds-" + oldKey + "/";
        String newPath = "/resources/templates/cds-" + newKey + "/";
        return html.replace("href=\"" + oldPath, "href=\"" + newPath)
            .replace("src=\"" + oldPath, "src=\"" + newPath)
            .replace("<title>" + from + " | Inicio</title>", "<title>" + to + " | Inicio</title>")
            .replace("<span class=\"fs-4\">" + from + "</span>", "<span class=\"fs-4\">" + to + "</span>")
            .replace("aria-current=\"page\" href=\"https://" + oldKey + ".net/\"",
                     "aria-current=\"page\" href=\"https://" + newKey + ".net/\"")
            .replace("href=\"https://" + oldKey + ".net/#contact\" target=\"_blank\" class=\"btn bg-button secondary-button",
                     "href=\"https://" + newKey + ".net/#contact\" target=\"_blank\" class=\"btn bg-button secondary-button");
    }

    private boolean globalDark(String theme) {
        if (theme.isEmpty()) return false;
        try {
            Bundle core = FrameworkUtil.getBundle(DB.class);
            if (core == null || core.getBundleContext() == null) return false;
            for (Bundle bundle : core.getBundleContext().getBundles()) {
                if ("org.adempiere.ui.zk".equals(bundle.getSymbolicName())
                        && bundle.getState() == Bundle.ACTIVE
                        && bundle.getResource("web/theme/" + theme + "/css/modern-dark.css.dsp") != null) {
                    return "/css/modern-dark.css.dsp".equals(DB.getSQLValueStringEx(null,
                        "SELECT Stylesheet FROM AD_UserDef_Theme WHERE IsActive='Y' AND Theme=?"
                        + " AND AD_Client_ID=0 AND AD_Org_ID=0"
                        + " AND COALESCE(AD_Role_ID,0)=0 AND COALESCE(AD_User_ID,0)=0", theme));
                }
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // The public landing page must also work during application startup.
        }
        return false;
    }
%>
<%
    // Let the installed release render all markup, including escaped customer overrides.
    javax.servlet.jsp.tagext.BodyContent buffer = pageContext.pushBody();
    out = buffer;
    String activeTheme = systemTheme();
    String markup;
    try {
%><%@ include file="idempiere-13.jsp" %><%
        markup = brandedHome(buffer.getString(), activeTheme);
    } finally {
        out = pageContext.popBody();
    }
    int head = markup.indexOf("</head>");
    if (head < 0) {
        out.write(markup);
    } else {
        out.write(markup, 0, head);
%><script src="/resources/templates/cds-home-mode.js" data-global-dark="<%=globalDark(activeTheme)%>"></script>
<%
        out.write(markup, head, markup.length() - head);
    }
%>
