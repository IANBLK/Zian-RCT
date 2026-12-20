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


## Latest update — 0.3.0

Reward journal migrated to a per-player v3 format with warnings to OPs at 50% and 80%; the minimum REPEAT delay is now 10 minutes, and combats are blocked safely if the reward journal cannot start. New Rassvet League section in `/zianrct npc` to tune rewards without a loaded NPC, with backups, undo and a change log. Corrupt player files only block trial editing. `/zianrct reload` is all-or-nothing, the medal screen opens only with `/medallas`, and all texts are translatable. AveCoins adapter tolerant of versions 3.0 and 4.1+. Kotlin for Forge 5.13.0 and Architectury 13.0.12.

Requires **Zian Core** (`ziancore`) on client and server: it provides the SQLite driver, so the jar is much smaller. Built for NeoForge 21.1.268 with updated dependencies.

## Novedades — Español

El diario de premios pasa a formato v3 por jugador, con avisos a los OP al 50% y 80 %; la espera mínima de REPEAT sube a 10 minutos y los combates se bloquean con seguridad si el diario no arranca. Nueva sección de la Liga Rassvet en `/zianrct npc` para ajustar premios sin NPC cargado, con copias, deshacer y registro. Un archivo de jugador corrupto solo bloquea la edición de pruebas. `/zianrct reload` es de todo o nada, el medallero se abre solo con `/medallas` y todos los textos son traducibles. Adaptador de AveCoins tolerante con las versiones 3.0 y 4.1+. Kotlin for Forge 5.13.0 y Architectury 13.0.12.

Requiere **Zian Core** (`ziancore`) en cliente y servidor: aporta el driver SQLite y el jar pesa mucho menos. Compilado para NeoForge 21.1.268 con dependencias actualizadas.

Minecraft 1.21.1 · NeoForge · Java 21. Install the same mod version on client and server. Back up your world before upgrading; replace the old JAR instead of keeping both copies.
