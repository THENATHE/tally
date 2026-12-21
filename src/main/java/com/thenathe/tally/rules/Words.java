package com.thenathe.tally.rules;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Splits text into plain lower-case words and compares words without caring about plurals. */
public final class Words {
    private Words() {
    }

    /** The words of an item id, an item name or a rule: letters and digits, everything else separates. */
    public static List<String> split(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (char character : text.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(character)) {
                word.append(character);
            } else if (character != '\'' && character != '’' && !word.isEmpty()) {
                words.add(word.toString());
                word.setLength(0);
            }
        }
        if (!word.isEmpty()) {
            words.add(word.toString());
        }
        return words;
    }

    /**
     * The word itself and every singular it could be the plural of. English endings are ambiguous (axes: axe or ax;
     * leaves: leave or leaf), so all readings are kept and two words match when they share one.
     */
    public static Set<String> forms(String word) {
        Set<String> forms = new LinkedHashSet<>();
        forms.add(word);
        if (word.length() < 4 || !word.endsWith("s") || word.endsWith("ss")) {
            return forms;
        }
        forms.add(dropEnd(word, 1));
        if (word.endsWith("ies")) {
            forms.add(dropEnd(word, 3) + "y");
        } else if (word.endsWith("ves")) {
            forms.add(dropEnd(word, 3) + "f");
            forms.add(dropEnd(word, 3) + "fe");
        } else if (word.endsWith("es")) {
            forms.add(dropEnd(word, 2));
        }
        return forms;
    }

    public static boolean same(String first, String second) {
        if (first.equals(second)) {
            return true;
        }
        Set<String> secondForms = forms(second);
        return forms(first).stream().anyMatch(secondForms::contains);
    }

    /** Whether both lists hold the same words in the same order, plurals aside. */
    public static boolean samePhrase(List<String> first, List<String> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int index = 0; index < first.size(); index++) {
            if (!same(first.get(index), second.get(index))) {
                return false;
            }
        }
        return true;
    }

    private static String dropEnd(String word, int letters) {
        return word.substring(0, word.length() - letters);
    }
}
