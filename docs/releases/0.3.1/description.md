# Zian RCT

A full trainer league for Cobblemon: leaders, level caps, medals, prizes and custom trainers. / Una liga de entrenadores completa: líderes, tope de nivel, medallas, premios y entrenadores propios.

## 📖 Guide / Guía

**Full guide with installation, commands, permissions and configuration:** [English](https://ianblk.github.io/Zian-Docs/en/rct/) · [Español](https://ianblk.github.io/Zian-Docs/rct/)

All Zian mods: [ianblk.github.io/Zian-Docs/en](https://ianblk.github.io/Zian-Docs/en/) · [ianblk.github.io/Zian-Docs](https://ianblk.github.io/Zian-Docs/)

> **Requires RCT API, not RCTMod.** Do not install RCTMod alongside Zian RCT. / **Requiere RCT API; no instales RCTMod** junto con Zian RCT.

## What it does

- A **league** of ten leaders and one master that players defeat in order. Each win raises their **level cap**, awards a **medal** for the **Medal Case** and can pay a **prize** (AVECOINS coins and items).
- **NPC manager** in game to place, move and delete trainers and adjust their prizes.
- **Custom trainer editor** to create your own trainers with their team, dialogues, single or double battles, repeat rules, cooldowns and, if you want, a **legendary trial**.
- Durable receipts and admin recovery protect unfinished deliveries; uncertain deliveries go to review instead of being retried automatically.
- Battle invitations are public player actions; trainer configuration is admin-only. Optional SQLite storage through Zian Core.

## Requirements

Install on **client and server**:

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.268 |
| Java | 21 |
| Cobblemon | 1.8.4 (1.8.x) |
| **RCT API** | 0.16.2-beta (required) |
| Architectury API | 13.0.12 (13.x) |
| Kotlin for Forge | 5.13 (5.12 or newer 5.x) |
| **Zian Core** | 1.0.0 or newer (required) |
| AVECOINS | 3.0, optional (coin prizes) |
| LuckPerms | optional |

**RCTMod is incompatible.**

Compatibility note: Legendary Monuments 8.2 victory callbacks can fail when they assume native NPC entities. That combination needs a separate fix, which is not included in this mod.

**Language notice:** most in-game texts are written in Spanish first; English translations exist, but trainer names and dialogues written by the administrator are never translated.

## Español

- **Liga** de diez líderes y un maestro: cada victoria sube el **tope de nivel**, da una **medalla** para el **Medallero** y puede dar un **premio** (monedas de AVECOINS y objetos).
- **Gestor de NPC** y **editor de entrenadores propios** en el juego, con combates dobles, esperas, repeticiones y **pruebas legendarias**.
- Requisitos: Minecraft 1.21.1, NeoForge 21.1.268, Java 21, Cobblemon 1.8.4, **RCT API 0.16.2-beta**, Architectury 13, Kotlin for Forge 5.13 y **Zian Core**. AVECOINS 3.0 opcional. **No instales RCTMod.**
- **Guía completa:** [ianblk.github.io/Zian-Docs/rct](https://ianblk.github.io/Zian-Docs/rct/)

## Skin credits

The maintainer identifies https://es.namemc.com/ as the source of the 27 additional skins and states they are publicly distributed. Original artwork rights remain with their respective creators; Zian does not relicense these skins as MIT.

## Latest update — 0.3.1

`/zianstorage` is now unified across Zian mods: each mod checks its own permission (`zianrct.admin.storage`) and a player without permission no longer sees the command. Without LuckPerms, OP level 3 is required. Updating all Zian mods at once is recommended (with mixed versions, an admin who only has the LuckPerms node may not get in). Backups are now made when saving custom trainers and their options, and the `capUnlocked` message is shown when the level cap rises.

## Novedades — Español

`/zianstorage` queda unificado entre los mods Zian: cada mod comprueba su propio permiso (`zianrct.admin.storage`) y un jugador sin permiso ya no ve el comando. Sin LuckPerms hace falta OP 3. Se recomienda actualizar todos los mods Zian a la vez (con versiones mezcladas, un admin con solo el nodo de LuckPerms puede no entrar). Se hacen copias de seguridad al guardar entrenadores personalizados y sus opciones, y se muestra el mensaje `capUnlocked` al subir el tope de nivel.

Minecraft 1.21.1 · NeoForge · Java 21. Install the same mod version on client and server. Back up your world before upgrading; replace the old JAR instead of keeping both copies.
