package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The weather where the user lives (off unless switched on, and only with the name of a town that the user has typed): when it rains they hold umbrellas, when it is cold they put on scarves.
 * Asked twice an hour at open-meteo.com (no key, no account; weather data CC BY 4.0, places by GeoNames). Nothing else is sent than the name of the town and then its coordinates.
 */
final class Weather {
    private Weather() {}
    private static final Logger log = Logger.getLogger(Weather.class.getName());
    /** Tests: a server of their own. */
    static String places = System.getProperty("neuro.placesApi", "https://geocoding-api.open-meteo.com/v1/search"), api = System.getProperty("neuro.weatherApi", "https://api.open-meteo.com/v1/forecast");
    static volatile long EVERY_MS = 30 * 60000L, AGAIN_MS = 8 * 60000L, FIRST_MS = 25000;
    static volatile java.util.function.Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); java.util.function.Consumer<String> c = told; if (c != null) c.accept(s); }

    static final String RAIN = "rain", SNOW = "snow", DRY = "dry";
    static final class Now { final String sky; final double degrees; Now(String sky, double degrees) { this.sky = sky; this.degrees = degrees; } }
    private static volatile Now now = null; private static volatile String trouble = "", town = "", known = ""; private static double lat, lon;
    private static volatile long next = 0, since = 0; private static volatile boolean asking = false;
    /** What was said last: rain, snow, cold, or nothing. */
    private static volatile String said = "", due = ""; private static volatile long dueAt = 0;
    /** The user has put it up or away in the menu: until the weather changes. */
    private static volatile Boolean own = null;

    static boolean on() { return NeuroCfg.on("Weather") && !NeuroCfg.get("WeatherTown").trim().isEmpty(); }
    static boolean umbrella() { Boolean b = own; if (b != null) return b; Now n = now; return n != null && on() && n.sky.equals(RAIN); }
    static boolean cold() { Now n = now; return n != null && on() && (n.sky.equals(SNOW) || n.degrees <= NeuroCfg.d("WeatherCold")); }
    static void umbrella(boolean up) { own = up; Smooth.refresh(); }

    static String sky(int code) { return code >= 51 && code <= 67 || code >= 80 && code <= 82 || code >= 95 ? RAIN : code >= 71 && code <= 77 || code == 85 || code == 86 ? SNOW : DRY; }

    /** Once in a second. */
    static void tick(long t) {
        if (since == 0) since = t;
        if (!on()) { if (now != null) { now = null; said = due = ""; own = null; Smooth.refresh(); } known = trouble = ""; next = 0; return; }
        String w = NeuroCfg.get("WeatherTown").trim(); if (!w.equals(known) && !known.isEmpty() && !asking) next = 0;
        if (!asking && t >= next && (next != 0 || t - since > FIRST_MS || !known.isEmpty()) && !Desktop.locked()) { asking = true; Thread x = new Thread(() -> { boolean ok = false; try { ok = ask(w); } finally { next = System.currentTimeMillis() + (ok ? EVERY_MS : AGAIN_MS); asking = false; } }, "NeuroWeather"); x.setDaemon(true); x.start(); }
        if (due.isEmpty() || t < dueAt) return;
        if (t - dueAt > 20 * 60000L) { due = ""; return; }
        if (Brain.quiet() || Brain.gameMode() || Focus.on() || Desktop.foregroundFullscreen() || Songs.on() || Brain.floorTaken() || NewYear.close() || Party.busy() || Desktop.idleMillis() > 2 * 60000L) return;
        List<Mascot> l = new ArrayList<Mascot>(); for (Mascot m : Brain.mascots()) if (Roles.girl(m) && !Clones.isClone(m) && !Hide.in(m)) l.add(m); if (l.isEmpty()) return;
        String what = due; due = ""; tell("says " + what); Brain.sayCategory(l.get(Brain.rnd.nextInt(l.size())), "weather." + what, true);
    }

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    /** The number of a field; from {@code after} on. */
    private static Double number(String json, String field, int after) { int i = json.indexOf("\"" + field + "\"", Math.max(0, after)); if (i < 0) return null; Matcher m = NUMBER.matcher(json); int c = json.indexOf(':', i); return c > 0 && m.find(c) && json.substring(c + 1, m.start()).trim().isEmpty() ? Double.valueOf(m.group()) : null; }
    private static String text(String json, String field) { Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json); return m.find() ? m.group(1) : ""; }

    private static boolean ask(String w) {
        try {
            if (!w.equals(town)) {
                String j = null; for (String l : new String[]{"zh", "en"}) { Http.Resp r = Http.request("GET", places + "?name=" + URLEncoder.encode(l.equals("zh") ? w : S2T.convert(w), "UTF-8") + "&count=1&format=json&language=" + l, null, 6000, 8000); j = r.code == 200 ? r.text() : null; if (j != null && number(j, "latitude", 0) != null) break; }
                if (j == null) { trouble = "天氣網站沒有回應"; tell("trouble"); return false; }
                Double a = number(j, "latitude", 0), o = number(j, "longitude", 0); if (a == null || o == null) { known = w; trouble = "找不到這個地方，換個寫法試試，例如 Taipei"; tell("nowhere"); return false; }
                lat = a; lon = o; town = w; now = null; place = text(j, "name") + (text(j, "country").isEmpty() ? "" : "，" + text(j, "country"));
            }
            known = w;
            Http.Resp r = Http.request("GET", api + "?latitude=" + String.format(java.util.Locale.ROOT, "%.2f", lat) + "&longitude=" + String.format(java.util.Locale.ROOT, "%.2f", lon) + "&current=temperature_2m,weather_code", null, 6000, 8000);
            String j = r.code == 200 ? r.text() : ""; int at = j.indexOf("\"current\""); Double c = number(j, "weather_code", at), d = number(j, "temperature_2m", at);
            if (at < 0 || c == null || d == null) { trouble = "天氣網站沒有回應"; tell("trouble"); return false; }
            trouble = ""; came(new Now(sky((int) Math.round(c)), d)); return true;
        } catch (Throwable t) { log.log(Level.FINE, "weather", t); trouble = "連不上天氣網站"; tell("trouble"); return false; }
    }
    private static volatile String place = "";
    private static void came(Now n) {
        Now was = now; now = n; tell("now " + n.sky + " " + n.degrees); if (was == null || !was.sky.equals(n.sky)) own = null;
        String s = n.sky.equals(RAIN) ? "rain" : n.sky.equals(SNOW) ? "snow" : cold() ? "cold" : "";
        if (!s.equals(said)) { due = !s.isEmpty() ? s.equals("cold") && said.matches("rain|snow") ? "fine" : s : said.equals("rain") ? "fine" : ""; dueAt = System.currentTimeMillis() + 1500; said = s; }
        Smooth.refresh();
    }
    /** For the settings page. */
    static String status() {
        if (!NeuroCfg.on("Weather")) return "關著"; if (!on()) return "還沒填城市"; if (!trouble.isEmpty()) return trouble; Now n = now; if (n == null) return "還在查";
        return place + "　" + Math.round(n.degrees) + "°C　" + Lang.t(n.sky.equals(RAIN) ? "下雨" : n.sky.equals(SNOW) ? "下雪" : "沒有下雨");
    }
    /** For the tests. */
    static void reset() { now = null; town = known = trouble = said = due = ""; next = 0; own = null; since = 1; }
}
