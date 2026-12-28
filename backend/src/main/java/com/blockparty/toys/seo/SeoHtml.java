package com.blockparty.toys.seo;

import java.util.regex.Pattern;

/**
 * Puts the right title, description, link-preview (WhatsApp / Facebook) tags and Google product data
 * into the shop's index.html before it is sent, so search engines and chat apps see them without running JavaScript.
 * Plain Java, no Spring, so it is easy to test.
 */
public final class SeoHtml {
    private SeoHtml() {}

    /** Everything one page needs in its <head>. Leave a field null to skip it. */
    public static final class Page {
        public String title;
        public String description;
        public String canonical;     // full https address of this page
        public String image;         // full address of the preview picture
        public String type = "website";
        public boolean noindex;      // true for cart, login, admin, search results ...
        public String jsonLd;        // ready JSON (an object or an array) for Google; may be null
        public String noscript;      // short plain-text body for crawlers without JavaScript (already safe HTML); may be null
    }

    private static final Pattern[] OLD_TAGS = {
        Pattern.compile("(?is)<title>.*?</title>"),
        Pattern.compile("(?is)<meta\\s+name=\"description\"[^>]*>"),
        Pattern.compile("(?is)<meta\\s+name=\"robots\"[^>]*>"),
        Pattern.compile("(?is)<meta\\s+property=\"og:[a-z_:]+\"[^>]*>"),
        Pattern.compile("(?is)<meta\\s+name=\"twitter:[a-z_:]+\"[^>]*>"),
        Pattern.compile("(?is)<link\\s+rel=\"canonical\"[^>]*>"),
    };
    private static final Pattern EMPTY_ROOT = Pattern.compile("(?is)<div\\s+id=\"root\"\\s*>\\s*</div>");

    /** Returns the page html with its old title/description/preview tags replaced by this page's. */
    public static String inject(String html, Page p) {
        String out = html;
        for (Pattern r : OLD_TAGS) out = r.matcher(out).replaceAll("");

        StringBuilder h = new StringBuilder("\n");
        if (p.title != null) h.append("<title>").append(esc(p.title)).append("</title>\n");
        if (p.description != null) h.append("<meta name=\"description\" content=\"").append(esc(p.description)).append("\">\n");
        h.append("<meta name=\"robots\" content=\"").append(p.noindex ? "noindex,nofollow" : "index,follow,max-image-preview:large").append("\">\n");
        if (p.canonical != null && !p.noindex) h.append("<link rel=\"canonical\" href=\"").append(esc(p.canonical)).append("\">\n");
        h.append("<meta property=\"og:site_name\" content=\"ZuzuKidsClub\">\n");
        h.append("<meta property=\"og:type\" content=\"").append(esc(p.type)).append("\">\n");
        if (p.title != null) h.append("<meta property=\"og:title\" content=\"").append(esc(p.title)).append("\">\n");
        if (p.description != null) h.append("<meta property=\"og:description\" content=\"").append(esc(p.description)).append("\">\n");
        if (p.canonical != null) h.append("<meta property=\"og:url\" content=\"").append(esc(p.canonical)).append("\">\n");
        if (p.image != null) {
            h.append("<meta property=\"og:image\" content=\"").append(esc(p.image)).append("\">\n");
            h.append("<meta name=\"twitter:card\" content=\"summary_large_image\">\n");
            h.append("<meta name=\"twitter:image\" content=\"").append(esc(p.image)).append("\">\n");
        }
        if (p.jsonLd != null && !p.jsonLd.isBlank())
            h.append("<script type=\"application/ld+json\">").append(p.jsonLd.replace("</", "<\\/")).append("</script>\n");

        int at = indexOfIgnoreCase(out, "</head>");
        out = at >= 0 ? out.substring(0, at) + h + out.substring(at) : h + out;

        if (p.noscript != null) out = EMPTY_ROOT.matcher(out).replaceFirst(java.util.regex.Matcher.quoteReplacement(
            "<div id=\"root\"><noscript>" + p.noscript + "</noscript></div>"));
        return out;
    }

    private static int indexOfIgnoreCase(String s, String find) {
        return s.toLowerCase(java.util.Locale.ROOT).indexOf(find.toLowerCase(java.util.Locale.ROOT));
    }

    /** Makes text safe inside HTML text or an attribute. */
    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(c);
            }
        }
        return b.toString();
    }

    /** Text as a JSON string including the quotes. */
    public static String json(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '<' -> b.append("\\u003c");
                case '>' -> b.append("\\u003e");
                case '&' -> b.append("\\u0026");
                default -> { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }

    /** Collapses spaces/new lines and cuts to at most n characters (at a word end when possible). */
    public static String clip(String s, int n) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.length() <= n) return t;
        String cut = t.substring(0, n - 1);
        int sp = cut.lastIndexOf(' ');
        if (sp > n / 2) cut = cut.substring(0, sp);
        return cut + "…";
    }
}
