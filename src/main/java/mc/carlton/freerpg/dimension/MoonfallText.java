package mc.carlton.freerpg.dimension;

import java.util.Locale;
import mc.carlton.freerpg.config.ConfigLoad;
import mc.carlton.freerpg.utils.game.LanguageSelector;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Texts of Moonfall for players, read from languages.yml (keys starting with "moonfall"). Texts use
 * &amp; color codes and {name} placeholders; a value that starts with "@" is itself a text key.
 * Answers to admin commands and the console stay English.
 */
final class MoonfallText {

  private MoonfallText() {
  }

  /** The colored text for a player (their language). A null player gets English. */
  static String text(Player p, String key, Object... keyValues) {
    return text(p == null ? "enUs" : new LanguageSelector(p).getLanguage(), key, keyValues);
  }

  /** The text in the language of the server, for names everybody sees (mobs, the boss bar). */
  static String server(String key, Object... keyValues) {
    return text(new ConfigLoad().getDefaultLanguage(), key, keyValues);
  }

  private static String text(String language, String key, Object... keyValues) {
    return fill(LanguageSelector.getString(key, language), language, keyValues);
  }

  private static String fill(String raw, String language, Object... keyValues) {
    for (int i = 0; i + 1 < keyValues.length; i += 2) {
      String value = String.valueOf(keyValues[i + 1]);
      if (value.startsWith("@")) {
        value = text(language, value.substring(1));
      }
      raw = raw.replace("{" + keyValues[i] + "}", value);
    }
    return ChatColor.translateAlternateColorCodes('&', raw);
  }

  /** Sends a text with the [Moonfall] prefix. */
  static void send(Player p, String key, Object... keyValues) {
    raw(p, text(p, key, keyValues));
  }

  /** Sends a finished text with the prefix; null sends nothing. */
  static void raw(Player p, String text) {
    if (text != null) {
      p.sendMessage(text(p, "moonfallPrefix") + text);
    }
  }

  /** An item name people can read: ECHO_SHARD becomes "Echo Shard". */
  static String item(Material material) {
    return words(material.name());
  }

  /** A biome key like "moonfall:gloam_marsh" becomes "Gloam Marsh" (biome names are not translated). */
  static String biome(String key) {
    return words(key.substring(key.indexOf(':') + 1));
  }

  private static String words(String id) {
    StringBuilder out = new StringBuilder();
    for (String word : id.toLowerCase(Locale.ROOT).split("_")) {
      if (!word.isEmpty()) {
        out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0)))
            .append(word.substring(1));
      }
    }
    return out.toString();
  }
}
