package magicwandslite;

import java.util.Locale;

/** The three spells. Numbers are in config.yml. */
enum Spell {
    FULGORA("Fulgora", 0xFF2A2A, "stuns and knocks back"),
    PROPELLO("Propello", 0x9FC5FF, "throws the target far away"),
    AEGIDA("Aegida", 0x6FC8FF, "a shield that reflects spells");

    final String title;
    final int color;
    final String about;

    Spell(String title, int color, String about) {
        this.title = title;
        this.color = color;
        this.about = about;
    }

    String path(String key) {
        return "spells." + name().toLowerCase(Locale.ROOT) + "." + key;
    }
}
