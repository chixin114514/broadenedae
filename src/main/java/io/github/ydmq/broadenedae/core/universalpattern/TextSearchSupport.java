package io.github.ydmq.broadenedae.core.universalpattern;

import java.lang.Character.UnicodeScript;
import java.lang.reflect.Method;
import java.util.Locale;

public final class TextSearchSupport {
    private static final SearchBackend DEFAULT_BACKEND = JeCharactersPinyinBackend.tryCreate();

    private TextSearchSupport() {
    }

    public static SearchKey compile(String text) {
        return compile(text, DEFAULT_BACKEND);
    }

    static SearchKey compile(String text, SearchBackend backend) {
        String source = text == null ? "" : text;
        return new SearchKey(source, normalize(source), containsHan(source),
                backend == null ? SearchBackend.NONE : backend);
    }

    static boolean defaultBackendAvailable() {
        return DEFAULT_BACKEND != SearchBackend.NONE;
    }

    static String normalize(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        StringBuilder builder = new StringBuilder(text.length());
        text.codePoints().forEach(codePoint -> {
            if (Character.isLetterOrDigit(codePoint)) {
                builder.appendCodePoint(Character.toLowerCase(codePoint));
                return;
            }

            switch (codePoint) {
                case 'ü', 'ǖ', 'ǘ', 'ǚ', 'ǜ', 'Ü', 'Ǖ', 'Ǘ', 'Ǚ', 'Ǜ' -> builder.append('v');
                default -> {
                }
            }
        });
        return builder.toString();
    }

    private static boolean containsHan(String text) {
        return text != null && text.codePoints()
                .anyMatch(codePoint -> UnicodeScript.of(codePoint) == UnicodeScript.HAN);
    }

    public static final class SearchKey {
        private final String sourceText;
        private final String normalizedText;
        private final boolean hasHan;
        private final SearchBackend backend;

        private SearchKey(String sourceText, String normalizedText, boolean hasHan, SearchBackend backend) {
            this.sourceText = sourceText;
            this.normalizedText = normalizedText;
            this.hasHan = hasHan;
            this.backend = backend;
        }

        public boolean matches(String query) {
            String normalizedQuery = normalize(query);
            if (normalizedQuery.isEmpty()) {
                return true;
            }
            if (this.normalizedText.contains(normalizedQuery)) {
                return true;
            }
            return this.hasHan && this.backend.matches(this.sourceText, normalizedQuery);
        }
    }

    interface SearchBackend {
        SearchBackend NONE = (sourceText, normalizedQuery) -> false;

        boolean matches(String sourceText, String normalizedQuery);
    }

    private static final class JeCharactersPinyinBackend implements SearchBackend {
        private final Object pinIn;
        private final Method containsMethod;
        private volatile boolean broken;

        private JeCharactersPinyinBackend(Object pinIn, Method containsMethod) {
            this.pinIn = pinIn;
            this.containsMethod = containsMethod;
        }

        static SearchBackend tryCreate() {
            try {
                ClassLoader loader = TextSearchSupport.class.getClassLoader();
                Class<?> pinInClass = Class.forName("me.towdium.pinin.PinIn", false, loader);
                Method containsMethod = pinInClass.getMethod("contains", String.class, String.class);
                Object pinIn = pinInClass.getConstructor().newInstance();
                return new JeCharactersPinyinBackend(pinIn, containsMethod);
            } catch (Throwable ignored) {
                return SearchBackend.NONE;
            }
        }

        @Override
        public boolean matches(String sourceText, String normalizedQuery) {
            if (this.broken || sourceText == null || sourceText.isBlank() || normalizedQuery.isBlank()) {
                return false;
            }

            try {
                Object matched = this.containsMethod.invoke(this.pinIn, sourceText, normalizedQuery.toLowerCase(Locale.ROOT));
                return Boolean.TRUE.equals(matched);
            } catch (Throwable ignored) {
                this.broken = true;
                return false;
            }
        }
    }
}
