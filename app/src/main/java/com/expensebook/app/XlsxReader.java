package com.expensebook.app;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads every sheet of an .xlsx (or a .csv) as rows of text. Numbers come back as plain text
 * ("60", "1726.74"); dates stored as Excel serial numbers come back as the serial.
 */
public final class XlsxReader {
    private XlsxReader() {}

    public static Map<String, List<List<String>>> read(byte[] data) throws Exception {
        if (data.length >= 2 && data[0] == 'P' && data[1] == 'K') return readXlsx(data);
        Map<String, List<List<String>>> one = new LinkedHashMap<>();
        one.put("csv", readCsv(new String(data, StandardCharsets.UTF_8)));
        return one;
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- xlsx

    private static Map<String, List<List<String>>> readXlsx(byte[] data) throws Exception {
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName();
                if (name.startsWith("/")) name = name.substring(1);
                if (name.startsWith("xl/")) files.put(name, readAllNoClose(zip));
            }
        }
        List<String> shared = sharedStrings(files.get("xl/sharedStrings.xml"));

        // Sheet name -> file, via workbook.xml and its relationships.
        Map<String, String> rels = new HashMap<>();
        XmlPullParser p = parser(files.get("xl/_rels/workbook.xml.rels"));
        if (p != null) {
            for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
                if (ev == XmlPullParser.START_TAG && "Relationship".equals(p.getName())) {
                    String target = attr(p, "Target");
                    if (target.startsWith("/")) target = target.substring(1);
                    else if (!target.startsWith("xl/")) target = "xl/" + target;
                    rels.put(attr(p, "Id"), target);
                }
            }
        }
        Map<String, List<List<String>>> out = new LinkedHashMap<>();
        p = parser(files.get("xl/workbook.xml"));
        if (p == null) throw new IOException("Not an Excel file");
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            if (ev == XmlPullParser.START_TAG && "sheet".equals(p.getName())) {
                String name = attr(p, "name");
                String rid = "";
                for (int i = 0; i < p.getAttributeCount(); i++) {
                    if (p.getAttributeName(i).endsWith("id") && !"sheetId".equals(p.getAttributeName(i))) {
                        rid = p.getAttributeValue(i);
                    }
                }
                byte[] sheet = files.get(rels.get(rid));
                if (sheet != null) out.put(name, sheetRows(sheet, shared));
            }
        }
        return out;
    }

    private static List<String> sharedStrings(byte[] xml) throws Exception {
        List<String> out = new ArrayList<>();
        XmlPullParser p = parser(xml);
        if (p == null) return out;
        StringBuilder cur = null;
        boolean inT = false;
        int phonetic = 0;
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            if (ev == XmlPullParser.START_TAG) {
                if ("si".equals(p.getName())) cur = new StringBuilder();
                else if ("rPh".equals(p.getName())) phonetic++;
                else if ("t".equals(p.getName())) inT = true;
            } else if (ev == XmlPullParser.END_TAG) {
                if ("si".equals(p.getName())) { out.add(cur == null ? "" : cur.toString()); cur = null; }
                else if ("rPh".equals(p.getName())) phonetic--;
                else if ("t".equals(p.getName())) inT = false;
            } else if (ev == XmlPullParser.TEXT && inT && cur != null && phonetic == 0) {
                cur.append(p.getText());
            }
        }
        return out;
    }

    private static List<List<String>> sheetRows(byte[] xml, List<String> shared) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        XmlPullParser p = parser(xml);
        int rowIndex = -1, col = 0;
        String type = "";
        StringBuilder value = null;
        boolean inValue = false;
        List<String> row = null;
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("row".equals(n)) {
                    String r = attr(p, "r");
                    rowIndex = r.isEmpty() ? rowIndex + 1 : Integer.parseInt(r) - 1;
                    while (rows.size() <= rowIndex) rows.add(new ArrayList<>());
                    row = rows.get(rowIndex);
                    col = 0;
                } else if ("c".equals(n)) {
                    String ref = attr(p, "r");
                    if (!ref.isEmpty()) col = columnOf(ref);
                    type = attr(p, "t");
                    value = new StringBuilder();
                } else if (("v".equals(n) || "t".equals(n)) && value != null) {
                    inValue = true;
                }
            } else if (ev == XmlPullParser.TEXT && inValue && value != null) {
                value.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                String n = p.getName();
                if ("v".equals(n) || "t".equals(n)) inValue = false;
                else if ("c".equals(n) && row != null && value != null) {
                    String v = value.toString();
                    if ("s".equals(type)) {
                        try { v = shared.get(Integer.parseInt(v.trim())); } catch (Exception e) { v = ""; }
                    } else if ("b".equals(type)) {
                        v = "1".equals(v) ? "TRUE" : "FALSE";
                    } else if (!"str".equals(type) && !"inlineStr".equals(type)) {
                        v = cleanNumber(v);
                    }
                    while (row.size() <= col) row.add("");
                    row.set(col, v);
                    col++;
                    value = null;
                }
            }
        }
        return rows;
    }

    /** "60.0" -> "60", "1726.7399999999998" -> "1726.74". */
    static String cleanNumber(String v) {
        v = v.trim();
        try {
            double d = Double.parseDouble(v);
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
            String s = String.format(java.util.Locale.ROOT, "%.6f", d).replaceAll("0+$", "");
            return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
        } catch (NumberFormatException e) {
            return v;
        }
    }

    static int columnOf(String ref) {
        int c = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = ref.charAt(i);
            if (ch < 'A' || ch > 'Z') break;
            c = c * 26 + (ch - 'A' + 1);
        }
        return c - 1;
    }

    private static XmlPullParser parser(byte[] xml) throws Exception {
        if (xml == null) return null;
        XmlPullParserFactory f = XmlPullParserFactory.newInstance();
        f.setNamespaceAware(false);
        XmlPullParser p = f.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        return p;
    }

    private static String attr(XmlPullParser p, String name) {
        String v = p.getAttributeValue(null, name);
        return v == null ? "" : v;
    }

    private static byte[] readAllNoClose(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- csv

    static List<List<String>> readCsv(String text) {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else quoted = false;
                } else cell.append(c);
            } else if (c == '"') quoted = true;
            else if (c == ',') { row.add(cell.toString()); cell.setLength(0); }
            else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); cell.setLength(0);
                rows.add(row); row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); rows.add(row); }
        return rows;
    }
}
