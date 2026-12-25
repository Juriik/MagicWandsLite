# MagicWands Lite

One wand and three spells for Spigot and Paper. Put the jar in, type `/wand` and cast.

![A spell hits a shield, turns around and strikes the one who cast it](grafika/stranka/02-shield.gif)

| Spell | What it does |
| --- | --- |
| **Fulgora** | stuns and knocks back |
| **Propello** | throws the target about ten blocks away |
| **Aegida** | a shield for three seconds: sends spells back, stops arrows, halves other hits |

Left-click casts, right-click changes the spell. Spells fly, so you can step aside, and two of them cancel each other when they meet.

- **Server:** Spigot or Paper 1.20.1 or newer, Java 17+. Tested on 1.20.1 and 26.4.1. Folia is not supported.
- **Players** install nothing.

## Commands and permissions

| Command | What it does |
| --- | --- |
| `/wand` | gives you the wand |
| `/wand <player>` | gives it to a player, also from the console |
| `/wand reload` | reloads `plugins/MagicWandsLite/config.yml` |

| Permission | Default |
| --- | --- |
| `magicwandslite.use` – casting | everybody |
| `magicwandslite.craft` – crafting the wand | everybody |
| `magicwandslite.admin` – the `/wand` command | operators |

The wand is crafted from an amethyst shard, a stick and a gold nugget, one below the other.

## Build

```
mvn package
```

You need JDK 17 or newer. The jar will be in `target`.

| File | Contents |
| --- | --- |
| `MagicWandsLite.java` | the command, the wand, casting and hits |
| `Bolt.java` | a flying spell: hits, the shield, two spells that meet |
| `WandListener.java` | clicks, the shield against ordinary attacks, crafting |
| `Fx.java`, `Text.java` | particles and colored texts |
| `Spell.java` | the three spells; their numbers are in `config.yml` |

## Bugs

Open an issue with your server version (`/version`) and the whole error from the console.

## License

You may read the code, change it and use it on your own server. Please do not upload it elsewhere or sell it, changed or not.

Lite is a small free taste of MagicWands, a paid plugin. Its code is not in this repository.
Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
