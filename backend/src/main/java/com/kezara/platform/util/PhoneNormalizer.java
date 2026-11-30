package com.kezara.platform.util;

/** Normalises Kenyan mobile numbers to +2547XXXXXXXX / +2541XXXXXXXX. */
public final class PhoneNormalizer {
    private PhoneNormalizer() {}

    /** Returns the normalised number, or null if the input is not a valid Kenyan mobile number. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.startsWith("254")) {
            digits = digits.substring(3);
        } else if (digits.startsWith("0")) {
            digits = digits.substring(1);
        } else {
            return null;
        }
        if (!digits.matches("[17]\\d{8}")) return null;
        return "+254" + digits;
    }
}
