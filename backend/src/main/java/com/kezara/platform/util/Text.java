package com.kezara.platform.util;

/** Small string helpers shared by the services. */
public final class Text {
    private Text() {}

    /** Trims; blank becomes null. */
    public static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /** Escapes LIKE wildcards (SQL Server treats % _ and [ specially). Use with escape character '\'. */
    public static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_").replace("[", "\\[");
    }

    /**
     * If the search text looks like a phone number, returns its digits in the stored 254... form
     * (so staff can type 0712 345 678 and still match +254712345678); otherwise null.
     */
    public static String phoneFragment(String q) {
        String t = q.trim();
        if (!t.matches("[0-9+ \\-]{4,}")) return null;
        String digits = t.replaceAll("[^0-9]", "");
        if (digits.startsWith("0")) digits = "254" + digits.substring(1);
        return digits;
    }
}
