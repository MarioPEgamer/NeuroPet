package com.group_finity.mascot.neuro;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads JSON: Map, List, String, Double, Boolean, null. */
final class Json {
    private final String s; private int i;
    private Json(String s) { this.s = s; }

    static Object read(String text) {
        Json j = new Json(text);
        Object o = j.value(0);
        j.blank();
        if (j.i < text.length()) throw j.bad();
        return o;
    }

    private RuntimeException bad() { return new IllegalArgumentException("JSON, place " + i); }
    private void blank() { while (i < s.length() && s.charAt(i) <= ' ') i++; }
    private char next() { blank(); if (i >= s.length()) throw bad(); return s.charAt(i); }

    private Object value(int deep) {
        if (deep > 60) throw bad();
        char c = next();
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            i++;
            if (next() == '}') { i++; return m; }
            while (true) {
                if (next() != '"') throw bad();
                String k = string();
                if (next() != ':') throw bad();
                i++;
                m.put(k, value(deep + 1));
                c = next(); i++;
                if (c == '}') return m;
                if (c != ',') throw bad();
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<Object>();
            i++;
            if (next() == ']') { i++; return l; }
            while (true) {
                l.add(value(deep + 1));
                c = next(); i++;
                if (c == ']') return l;
                if (c != ',') throw bad();
            }
        }
        if (c == '"') return string();
        int a = i;
        while (i < s.length() && ",]} \r\n\t".indexOf(s.charAt(i)) < 0) i++;
        String w = s.substring(a, i);
        if (w.equals("null")) return null;
        if (w.equals("true") || w.equals("false")) return Boolean.valueOf(w);
        try { return Double.valueOf(w); } catch (NumberFormatException e) { throw bad(); }
    }

    private String string() {
        int a = i++;
        for (; ; i++) { if (i >= s.length()) throw bad(); char c = s.charAt(i); if (c == '\\') i++; else if (c == '"') break; }
        i++;
        return Http.readString(s, a);
    }

    // ------------------------------------------------------------ what is in it, whatever it is

    @SuppressWarnings("unchecked") static Map<String, Object> map(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<String, Object>(); }
    @SuppressWarnings("unchecked") static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : new ArrayList<Object>(); }
    static String text(Object o) { return o instanceof String && !((String) o).trim().isEmpty() && !o.equals("null") ? ((String) o).trim() : null; }
    static double number(Object o) { return o instanceof Double ? (Double) o : 0; }
}
