package magicwandslite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** One wand, three spells. */
public final class MagicWandsLite extends JavaPlugin {
    /** A cooldown: when it ends and how long it was, in ticks. */
    private record Wait(long until, long total) {}

    final List<Bolt> bolts = new ArrayList<>();
    private final Map<UUID, Spell> selected = new HashMap<>();
    private final Map<UUID, Map<Spell, Wait>> cooldowns = new HashMap<>();
    private final Map<UUID, Long> shields = new HashMap<>();
    /** Until when a message stays above the hotbar. */
    private final Map<UUID, Long> messages = new HashMap<>();
    private final List<TextDisplay> texts = new ArrayList<>();
    private NamespacedKey key;
    /** Counted in ticks, so nobody gains an advantage when the server lags. */
    private long now;

    /** A spell is hitting somebody right now; the listener then tells whether the hit was allowed. */
    boolean hitting;
    boolean allowed;

    @Override public void onEnable() {
        if (getServer().getPluginManager().getPlugin("MagicWands") != null) {
            getLogger().info("MagicWands is installed, so the Lite version stays off. Wands from Lite work there too.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        key = new NamespacedKey(this, "wand");
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(new WandListener(this), this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 1, 1);
    }

    @Override public void onDisable() {
        texts.forEach(Entity::remove);
        if (key != null) getServer().removeRecipe(key);
    }

    private void load() {
        reloadConfig();
        Fx.density = Math.max(0.1, Math.min(1, getConfig().getDouble("effect-density")));
        getServer().removeRecipe(key);
        if (!getConfig().getBoolean("crafting")) return;
        ShapedRecipe recipe = new ShapedRecipe(key, wand());
        recipe.shape("a", "s", "g");
        recipe.setIngredient('a', Material.AMETHYST_SHARD);
        recipe.setIngredient('s', Material.STICK);
        recipe.setIngredient('g', Material.GOLD_NUGGET);
        getServer().addRecipe(recipe);
    }

    // ---------- the command ----------

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            load();
            tell(sender, "reloaded", "");
            return true;
        }
        if (args.length == 0 && !(sender instanceof Player)) {
            tell(sender, "only-player", "");
            return true;
        }
        Player p = args.length == 0 ? (Player) sender : getServer().getPlayerExact(args[0]);
        if (p == null) {
            tell(sender, "not-online", args[0]);
            return true;
        }
        p.getInventory().addItem(wand()).values().forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
        tell(p, "given", "");
        if (p != sender) tell(sender, "given-to", p.getName());
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) return List.of();
        List<String> all = new ArrayList<>(List.of("reload"));
        getServer().getOnlinePlayers().forEach(p -> all.add(p.getName()));
        String typed = args[0].toLowerCase(Locale.ROOT);
        all.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(typed));
        return all;
    }

    private String message(String id) {
        return Text.color(getConfig().getString("messages." + id, ""));
    }

    private void tell(CommandSender to, String id, String player) {
        String text = message(id).replace("{player}", player);
        if (!text.isEmpty()) to.sendMessage(text);
    }

    // ---------- the wand ----------

    ItemStack wand() {
        ItemStack stack = new ItemStack(Material.STICK);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(Text.shine("Apprentice Wand", 0xD8B4FF));
        List<String> lore = new ArrayList<>();
        for (Spell s : Spell.values()) lore.add(Text.rgb(s.color) + s.title + ChatColor.GRAY + " – " + s.about);
        lore.add("");
        lore.add(ChatColor.GRAY + "» Left-click casts, right-click changes the spell");
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, UUID.randomUUID().toString());
        // The same data as MagicWands writes, so nobody loses the wand when the server moves to it.
        String source = UUID.randomUUID().toString().substring(0, 8);
        mark(meta, "data", "birch;unicorn;;" + source + ";11.0;2;Apprentice Wand;;;;;;0.0;;");
        mark(meta, "serial", UUID.randomUUID().toString());
        stack.setItemMeta(meta);
        return stack;
    }

    private static void mark(ItemMeta meta, String name, String value) {
        meta.getPersistentDataContainer().set(NamespacedKey.fromString("magicwands:" + name), PersistentDataType.STRING, value);
    }

    boolean isWand(ItemStack stack) {
        return stack != null && stack.getType() == Material.STICK && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    boolean holds(Player p) {
        return isWand(p.getInventory().getItemInMainHand());
    }

    // ---------- casting ----------

    private List<Spell> spells() {
        return Arrays.stream(Spell.values()).filter(s -> getConfig().getBoolean(s.path("enabled"), true)).toList();
    }

    private Spell selected(Player p) {
        List<Spell> all = spells();
        Spell s = selected.get(p.getUniqueId());
        return all.contains(s) ? s : all.isEmpty() ? null : all.get(0);
    }

    void change(Player p) {
        List<Spell> all = spells();
        if (all.isEmpty()) return;
        Spell s = all.get((all.indexOf(selected(p)) + 1) % all.size());
        selected.put(p.getUniqueId(), s);
        messages.remove(p.getUniqueId());
        p.playSound(p.getLocation(), "block.amethyst_block.chime", 0.6f, 1.4f);
        Fx.disc(Fx.wandTip(p), p.getEyeLocation().getDirection(), 0.18, s.color, 8, 0.5);
        hud(p);
    }

    void cast(Player p) {
        Spell s = selected(p);
        if (s == null || p.isDead() || p.getGameMode() == GameMode.SPECTATOR) return;
        if (!p.hasPermission("magicwandslite.use")) {
            say(p, message("no-permission"));
            return;
        }
        if (getConfig().getStringList("disabled-worlds").contains(p.getWorld().getName())) {
            say(p, message("disabled-world"));
            return;
        }
        // The action bar already shows how long is left.
        if (left(p, s) > 0) return;
        if (s == Spell.AEGIDA) {
            shields.put(p.getUniqueId(), now + ticks(s, "duration"));
            Fx.sound(p.getLocation(), "block.beacon.activate", 1.8);
            wave(p.getLocation().add(0, 0.1, 0), s, 2.2);
        } else {
            // Attacking drops your own shield, so nobody can safely shoot from behind it.
            if (shielded(p)) Fx.sound(p.getLocation(), "block.beacon.deactivate", 1.8);
            shields.remove(p.getUniqueId());
            Fx.sound(p.getLocation(), s == Spell.FULGORA ? "entity.firework_rocket.launch" : "entity.ender_dragon.flap", 1.35);
            bolts.add(new Bolt(this, p, s));
        }
        if (getConfig().getBoolean("show-incantation") && !p.isInvisible()) speech(p, s);
        long wait = Math.max(1, ticks(s, "cooldown"));
        cooldowns.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Spell.class)).put(s, new Wait(now + wait, wait));
    }

    private long ticks(Spell s, String setting) {
        return Math.round(getConfig().getDouble(s.path(setting)) * 20);
    }

    private long left(Player p, Spell s) {
        Wait w = cooldowns.getOrDefault(p.getUniqueId(), Map.of()).get(s);
        return w == null ? 0 : w.until - now;
    }

    // ---------- hits ----------

    boolean isTarget(Player caster, Entity e) {
        if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e.isDead() || e.equals(caster)) return false;
        return !(e instanceof Player p) || p.getGameMode() != GameMode.SPECTATOR && getConfig().getBoolean("pvp");
    }

    /** A hit is ordinary damage, so protections can cancel it; then the target is not pushed either. */
    void hit(Player caster, LivingEntity target, Spell s) {
        hitting = true;
        allowed = false;
        try {
            target.setNoDamageTicks(0);
            target.damage(getConfig().getDouble(s.path("damage")), caster);
        } finally {
            hitting = false;
        }
        if (!allowed) return;
        if (target instanceof Player victim) {
            caster.playSound(caster.getLocation(), "entity.arrow.hit_player", 0.6f, 1.2f);
            say(victim, ChatColor.GRAY + caster.getName() + ": " + Text.rgb(s.color) + s.title);
        }
        if (target.isDead()) return;
        Vector away = target.getLocation().toVector().subtract(caster.getLocation().toVector()).setY(0);
        if (away.lengthSquared() > 1.0E-4) away.normalize();
        target.setVelocity(away.multiply(s == Spell.PROPELLO ? 1.9 : 0.9).setY(0.4));
        if (s == Spell.FULGORA) {
            PotionEffectType slowness = PotionEffectType.getByKey(NamespacedKey.minecraft("slowness"));
            target.addPotionEffect(new PotionEffect(slowness, (int) Math.max(1, ticks(s, "duration")), 2, false, false, true));
        }
    }

    boolean shielded(Player p) {
        return shields.getOrDefault(p.getUniqueId(), 0L) > now;
    }

    /** A ripple where the shield caught something. */
    void shieldHit(Player p, Location at) {
        Location middle = p.getLocation().add(0, 1, 0);
        Fx.sound(at, "item.shield.block", 1.5);
        Fx.burst(at, Fx.SPARK, 12, 0.2, 0.1);
        Vector out = at.toVector().subtract(middle.toVector());
        Vector normal = out.lengthSquared() < 0.01 ? new Vector(0, 1, 0) : out.normalize();
        Location wall = middle.add(normal.clone().multiply(1.6));
        animate(6, n -> Fx.disc(wall, normal, 0.2 + n * 0.2, n % 2 == 0 ? Fx.WHITE : Spell.AEGIDA.color, 10 + n * 4, 0.9));
    }

    // ---------- every tick ----------

    private void tick() {
        now++;
        for (Bolt b : List.copyOf(bolts)) if (!b.over) b.tick();
        bolts.removeIf(b -> b.over);
        for (Player p : getServer().getOnlinePlayers()) {
            if (now % 3 == 0 && shielded(p) && !p.isDead()) Fx.sphere(p.getLocation().add(0, 1, 0), 1.6, Spell.AEGIDA.color, 60, 1, now * 0.05);
            if (now % 5 == 0) hud(p);
        }
    }

    private void hud(Player p) {
        if (messages.getOrDefault(p.getUniqueId(), 0L) > now || !holds(p)) return;
        Spell s = selected(p);
        if (s == null) return;
        long left = left(p, s);
        Text.actionBar(p, left <= 0 ? Text.shine("✦ " + s.title + " ✦", s.color)
                : Text.rgb(Text.darker(s.color)) + s.title + " " + Text.bar(1 - left / (double) cooldowns.get(p.getUniqueId()).get(s).total, 10, s.color)
                        + ChatColor.GRAY + String.format(Locale.ROOT, " %.1f s", left / 20.0));
    }

    private void say(Player p, String text) {
        if (text.isEmpty()) return;
        messages.put(p.getUniqueId(), now + 30);
        Text.actionBar(p, text);
    }

    /** Cooldowns stay so that they cannot be avoided by reconnecting. */
    void forget(Player p) {
        messages.remove(p.getUniqueId());
        shields.remove(p.getUniqueId());
        cooldowns.values().forEach(m -> m.values().removeIf(w -> w.until <= now));
        cooldowns.values().removeIf(Map::isEmpty);
    }

    // ---------- effects ----------

    void animate(int frames, IntConsumer draw) {
        new BukkitRunnable() {
            int n;

            @Override public void run() {
                if (n >= frames) cancel();
                else draw.accept(n++);
            }
        }.runTaskTimer(this, 0, 1);
    }

    /** A ring spreading over the ground. */
    void wave(Location at, Spell s, double radius) {
        Location center = at.clone();
        animate(6, n -> Fx.ring(center, radius * (n + 1) / 6, s.color, 12 + n * 4));
    }

    /** The name of the spell above the head. The entity is not saved, so none is left after a crash. */
    private void speech(Player p, Spell s) {
        Location at = p.getLocation().add(0, 2.5, 0);
        TextDisplay text = p.getWorld().spawn(at, TextDisplay.class);
        text.setPersistent(false);
        text.setText(Text.shine(s.title + "!", s.color));
        text.setBillboard(Display.Billboard.CENTER);
        text.setViewRange(0.4f);
        texts.add(text);
        getServer().getScheduler().runTaskLater(this, () -> {
            text.remove();
            texts.remove(text);
        }, 22);
    }
}
