package com.jordynz.jordyclient.util;

import java.text.DecimalFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MoneyParser {
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kKmMbBtT])?");
    private static final DecimalFormat DEC = new DecimalFormat("#,##0.##");

    public static double parseAmount(String raw) {
        if (raw == null || raw.isBlank()) return -1.0;
        String clean = stripFormatting(raw).trim();
        Matcher m = AMOUNT_PATTERN.matcher(clean);
        if (!m.find()) return -1.0;

        String numPart = m.group(1).replace(",", "");
        String suffix = m.group(2);
        try {
            double val = Double.parseDouble(numPart);
            if (suffix != null) {
                switch (suffix.toUpperCase(Locale.ROOT)) {
                    case "K" -> val *= 1_000.0;
                    case "M" -> val *= 1_000_000.0;
                    case "B" -> val *= 1_000_000_000.0;
                    case "T" -> val *= 1_000_000_000_000.0;
                }
            }
            return val;
        } catch (NumberFormatException e) {
            return -1.0;
        }
    }

    public static String formatShort(double amount) {
        if (Double.isNaN(amount) || amount < 0) return "$0";
        double abs = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (abs >= 1_000_000_000_000.0) return sign + "$" + DEC.format(abs / 1_000_000_000_000.0) + "T";
        if (abs >= 1_000_000_000.0) return sign + "$" + DEC.format(abs / 1_000_000_000.0) + "B";
        if (abs >= 1_000_000.0) return sign + "$" + DEC.format(abs / 1_000_000.0) + "M";
        if (abs >= 1_000.0) return sign + "$" + DEC.format(abs / 1_000.0) + "K";
        return sign + "$" + DEC.format(abs);
    }

    public static String formatSignedShort(double delta) {
        if (Math.abs(delta) < 0.01) return "$0";
        return (delta > 0 ? "+" : "-") + formatShort(Math.abs(delta));
    }

    public static String stripFormatting(String s) {
        if (s == null) return "";
        return s.replaceAll("§[0-9a-fA-Fk-oK-OrRxX]", "");
    }
}
