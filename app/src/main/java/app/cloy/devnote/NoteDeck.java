package app.cloy.devnote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Shuffled deck helper ensuring zero back-to-back repeats and full cycle before reshuffling.
 */
final class NoteDeck {
    private final String[] items;
    private final List<String> bag = new ArrayList<>();
    private final Random rng = new Random();
    private String last = null;

    NoteDeck(String[] items) {
        this.items = items;
    }

    String next() {
        if (items.length == 0) return "";
        if (bag.isEmpty()) {
            Collections.addAll(bag, items);
            Collections.shuffle(bag, rng);
            if (bag.size() > 1 && bag.get(bag.size() - 1).equals(last)) {
                Collections.swap(bag, 0, bag.size() - 1);
            }
        }
        last = bag.remove(bag.size() - 1);
        return last;
    }
}
