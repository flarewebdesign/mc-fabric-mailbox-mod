package com.flarewebdesign.overworldpost;

import java.util.ArrayList;
import java.util.List;

/** Text rules shared by the dialog and the server's final delivery check. */
public final class MailText {
    static final int MAX_SUBJECT = 60;
    static final int MAX_BODY = 960;
    static final int BEDROCK_FIELD = 100;

    private MailText() {}

    public static boolean plain(String value) {
        return value.indexOf('\u00a7') < 0;
    }

    static String display(String value) {
        return value.replace("\u00a7", "");
    }

    static boolean valid(String subject, String body) {
        return plain(subject)
                && plain(body)
                && subject.length() <= MAX_SUBJECT
                && body.length() <= MAX_BODY
                && !subject.contains("\n")
                && !subject.contains("\r");
    }

    static List<String> bedrockParts(String body) {
        if (body.length() > MAX_BODY) throw new IllegalArgumentException("Letter too long");
        // Bedrock stops accepting text at 100 UTF-16 units per form input.
        int count = Math.ceilDiv(MAX_BODY, BEDROCK_FIELD);
        var parts = new ArrayList<String>(count);
        int start = 0;
        for (int i = 0; i < count; i++) {
            int end = Math.min(body.length(), start + BEDROCK_FIELD);
            if (end < body.length() && Character.isHighSurrogate(body.charAt(end - 1))) end--;
            parts.add(body.substring(start, end));
            start = end;
        }
        return List.copyOf(parts);
    }

    static String subject(String message) {
        return display(message).lines().findFirst().orElse("Letter");
    }

    static String replySubject(String message) {
        String title = subject(message);
        return shorten(title.startsWith("Re: ") ? title : "Re: " + title, MAX_SUBJECT);
    }

    static String shorten(String text, int max) {
        if (max < 1) throw new IllegalArgumentException("Expected a positive text limit");
        if (text.length() <= max) return text;
        // Vanilla counts UTF-16 units. Keep surrogate pairs intact before the ellipsis.
        int end = max - 1;
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end) + "…";
    }

    static boolean matchesRecipient(String name, String prefix) {
        // Floodgate's leading dot is optional when searching, never when addressing.
        return name.regionMatches(true, 0, prefix, 0, prefix.length())
                || name.startsWith(".") && name.regionMatches(true, 1, prefix, 0, prefix.length());
    }
}
