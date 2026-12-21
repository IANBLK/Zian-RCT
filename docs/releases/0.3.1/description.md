# Zian RCT

**Requires Zian Core** (`ziancore`) on client and server. / **Requiere Zian Core** en cliente y servidor.

**Language notice:** The current in-game interface, preset dialogues and administrator messages are primarily Spanish. English localization is incomplete. The English guide explains the controls and includes their Spanish button names. Changing Minecraft to English does not translate administrator-written NPC names, dialogues or configuration text.

[English user and administrator guide](https://github.com/IANBLK/Zian-RCT/blob/main/docs/GUIDE.md) · [Guía en español](https://github.com/IANBLK/Zian-RCT/blob/main/docs/GUIA_ES.md)

**Requires RCT API, not RCTMod.** Do not install RCTMod alongside Zian RCT.

**Requiere RCT API; no necesita RCTMod.** No instales RCTMod junto con Zian RCT.

Create custom trainer NPCs, teams, progression chains, level caps, medals and rewards through native administrative menus.

Supported settings include single/double battles, repeat conditions, cooldowns and unique or timed rewards. Legendary trials can require a qualifying boss victory and reserve a specific result before delivery. Durable receipts and administrative recovery protect unfinished operations.

The responsive medal case shows earned and locked medals with progression details. Trainer dialogue uses a consistent visual style.

Install matching client/server versions with Minecraft 1.21.1, Java 21, NeoForge 21.1.x, Cobblemon 1.8.2, RCT API 0.16.2-beta, Architectury API 13.x and Kotlin for Forge 5.13.x. RCT API is a separate required dependency. Do not install RCTMod alongside this standalone trainer implementation.

AVECOINS 2.3/2.4/2.5 is optional for currency rewards. LuckPerms is optional for permission management, including compatible Youer/Bukkit environments.

Compatibility note: Legendary Monuments 8.2 victory callbacks can fail when they assume native NPC entities. Our test server uses a local callback guard, which is not included in this mod. That combination needs the corresponding fix.

Back up the world before upgrades or migration. Uncertain deliveries require administrative review instead of an automatic retry.

## Español

Cree entrenadores, equipos, progresión, level cap y medallas. Incluye combates dobles, recompensas únicas o por tiempo y pruebas legendarias. Requiere RCT API 0.16.2-beta por separado; no instale RCTMod junto a esta implementación.

## Public battles
Battle invitations are public player actions and do not require LuckPerms. Progression and safety checks still apply; trainer configuration is restricted to administrators.

## Skin credits
The maintainer identifies https://es.namemc.com/ as the source of the 27 additional skins and states they are publicly distributed. Original artwork rights remain with their respective creators; Zian does not relicense these skins as MIT.


## Latest update — 0.3.1

`/zianstorage` is now unified across Zian mods: each mod checks its own permission (`zianrct.admin.storage`) and a player without permission no longer sees the command. Without LuckPerms, OP level 3 is required. Updating all Zian mods at once is recommended (with mixed versions, an admin who only has the LuckPerms node may not get in). Backups are now made when saving custom trainers and their options, and the `capUnlocked` message is shown when the level cap rises.

## Novedades — Español

`/zianstorage` queda unificado entre los mods Zian: cada mod comprueba su propio permiso (`zianrct.admin.storage`) y un jugador sin permiso ya no ve el comando. Sin LuckPerms hace falta OP 3. Se recomienda actualizar todos los mods Zian a la vez (con versiones mezcladas, un admin con solo el nodo de LuckPerms puede no entrar). Se hacen copias de seguridad al guardar entrenadores personalizados y sus opciones, y se muestra el mensaje `capUnlocked` al subir el tope de nivel.

Minecraft 1.21.1 · NeoForge · Java 21. Install the same mod version on client and server. Back up your world before upgrading; replace the old JAR instead of keeping both copies.
