package ke.kigo.rill;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Turns a release's notes into what the update sheet shows: one short summary and a few short
 * points. Install instructions are dropped (the sheet installs for you) and long points are cut
 * to their first sentence, with the full notes a tap away.
 */
final class ReleaseNotes {
    static final int MAX_POINTS = 4;
    private static final int MAX_POINT = 90;
    private static final Pattern BOILERPLATE = Pattern.compile(
            "(?i)download rill-|open it to install|install this one by hand|installing over|offers this update|updates itself");

    record Notes(String summary, List<String> points, boolean more) {}

    private ReleaseNotes() {}

    static Notes parse(String text) {
        List<String> points = new ArrayList<>();
        String summary = null;
        boolean more = false;
        if (text == null) return new Notes(null, points, false);
        for (String paragraph : text.replace("\r", "").split("\n\\s*\n")) {
            for (String raw : paragraph.split("\n")) {
                String line = clean(raw);
                if (line.isEmpty()) continue;
                if (BOILERPLATE.matcher(line).find()) continue;
                boolean bullet = raw.strip().matches("^[-*•]\\s+.*");
                if (!bullet) {
                    if (summary == null) {
                        String first = firstSentence(line);
                        if (!first.equals(line)) more = true;
                        summary = first;
                    } else {
                        more = true;
                    }
                    continue;
                }
                if (points.size() >= MAX_POINTS) { more = true; continue; }
                String point = firstSentence(line.replaceFirst("^[-*•]\\s+", ""));
                if (!point.equals(line.replaceFirst("^[-*•]\\s+", ""))) more = true;
                points.add(point);
            }
        }
        return new Notes(summary, points, more);
    }

    private static String clean(String line) {
        return line.strip().replaceAll("^#+\\s*", "").replace("**", "").replace("__", "").replaceAll("`", "");
    }

    /** The first sentence, or the text cut at a word boundary if that's still long. */
    static String firstSentence(String text) {
        String sentence = text;
        int end = -1;
        for (int i = 0; i < text.length() - 1; i++) {
            char c = text.charAt(i);
            if ((c == '.' || c == '!' || c == '?') && text.charAt(i + 1) == ' ') { end = i + 1; break; }
        }
        if (end > 0) sentence = text.substring(0, end);
        if (sentence.length() > MAX_POINT) {
            int cut = sentence.lastIndexOf(' ', MAX_POINT - 1);
            sentence = sentence.substring(0, cut > 40 ? cut : MAX_POINT - 1).replaceAll("[,;:·-]+$", "") + "…";
        }
        return sentence.strip();
    }
}
