package com.crownandblade.world;

import java.util.Random;

/**
 * Place and person names from syllables.
 *
 * A message that says "Harrowmere has surrendered" is news; "village 3 has
 * surrendered" is a log line. Names cost a dozen strings and make every
 * village a place.
 */
public final class Names {

    private static final String[] VILLAGE_HEAD = {"Ash", "Bram", "Cold", "Dun", "Elm", "Fen",
        "Gale", "Hollow", "Iron", "Kings", "Lark", "Marsh", "Nether", "Oak", "Pike", "Raven",
        "Stone", "Thorn", "Wolf", "Yew", "Barrow", "Heath", "Mill", "Wick"};
    private static final String[] VILLAGE_TAIL = {"ford", "mere", "by", "wick", "ham", "stead",
        "holm", "ton", "dale", "moor", "field", "brook", "well", "cross"};
    private static final String[] CAPTAIN_FIRST = {"Aldric", "Bertil", "Cedric", "Dagmar",
        "Edwin", "Godric", "Harald", "Ivar", "Leofric", "Morcar", "Osric", "Ragnar", "Sigurd",
        "Ulric", "Wulfstan"};
    private static final String[] CAPTAIN_EPITHET = {"the Grim", "the Red", "Ironhand",
        "the Bold", "Blackcloak", "the Cruel", "Longspear", "the Wolf"};

    private Names() {
    }

    public static String village(Random rng) {
        return VILLAGE_HEAD[rng.nextInt(VILLAGE_HEAD.length)]
                + VILLAGE_TAIL[rng.nextInt(VILLAGE_TAIL.length)];
    }

    private static final String[] RIVER = {"Avon", "Brent", "Colne", "Darent", "Esk", "Frome",
        "Glaze", "Hodder", "Isbourne", "Kennet", "Lune", "Medway", "Nidd", "Ouse", "Rother",
        "Severn", "Tamar", "Ure", "Wye", "Yare"};

    public static String river(Random rng) {
        return RIVER[rng.nextInt(RIVER.length)];
    }

    public static String captain(Random rng) {
        return CAPTAIN_FIRST[rng.nextInt(CAPTAIN_FIRST.length)] + " "
                + CAPTAIN_EPITHET[rng.nextInt(CAPTAIN_EPITHET.length)];
    }
}
