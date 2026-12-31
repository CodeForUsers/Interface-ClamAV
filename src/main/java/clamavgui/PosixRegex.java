package clamavgui;

final class PosixRegex {
    private PosixRegex() {
    }

    static String escapeLiteral(String value) {
        StringBuilder escaped = new StringBuilder(value.length() * 2);
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (isMetacharacter(character)) {
                escaped.append('\\');
            }
            escaped.append(character);
        }
        return escaped.toString();
    }

    static String anchoredDirectory(String path) {
        return "^" + escapeLiteral(path) + "(/|$)";
    }

    private static boolean isMetacharacter(char character) {
        return switch (character) {
            case '\\', '.', '^', '$', '*', '+', '?', '{', '}', '[', ']', '|', '(', ')' -> true;
            default -> false;
        };
    }
}
