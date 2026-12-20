# Zian RCT 0.3.0 — 2026-12-19

Reward journal migrated to a per-player v3 format with warnings to OPs at 50% and 80%; the minimum REPEAT delay is now 10 minutes, and combats are blocked safely if the reward journal cannot start. New Rassvet League section in `/zianrct npc` to tune rewards without a loaded NPC, with backups, undo and a change log. Corrupt player files only block trial editing. `/zianrct reload` is all-or-nothing, the medal screen opens only with `/medallas`, and all texts are translatable. AveCoins adapter tolerant of versions 3.0 and 4.1+. Kotlin for Forge 5.13.0 and Architectury 13.0.12. Compatible with Cobblemon 1.8.4.

Requires **Zian Core** (`ziancore`) on client and server: it provides the SQLite driver, so the jar is much smaller. Built for NeoForge 21.1.268 with updated dependencies.

## Español

El diario de premios pasa a formato v3 por jugador, con avisos a los OP al 50% y 80%; la espera mínima de REPEAT sube a 10 minutos y los combates se bloquean con seguridad si el diario no arranca. Nueva sección de la Liga Rassvet en `/zianrct npc` para ajustar premios sin NPC cargado, con copias, deshacer y registro. Un archivo de jugador corrupto solo bloquea la edición de pruebas. `/zianrct reload` es de todo o nada, el medallero se abre solo con `/medallas` y todos los textos son traducibles. Adaptador de AveCoins tolerante con las versiones 3.0 y 4.1+. Kotlin for Forge 5.13.0 y Architectury 13.0.12. Compatible con Cobblemon 1.8.4.

Requiere **Zian Core** (`ziancore`) en cliente y servidor: aporta el driver SQLite y el jar pesa mucho menos. Compilado para NeoForge 21.1.268 con dependencias actualizadas.

## Installation / Instalación

Minecraft 1.21.1 · NeoForge 21.1.268 · Java 21. Install the same mod version on client and server, together with Zian Core (required on both sides). Back up your world before upgrading; replace the old JAR instead of keeping both copies.

Instala la misma versión en cliente y servidor, junto con Zian Core (obligatorio en ambos). Haz copia del mundo antes de actualizar; sustituye el JAR antiguo en vez de conservar ambos.

---

# Zian RCT 0.2.4 — 2026-10-19

Players can interact with league and independent trainer challenges, including legendary trials, and accept/reject their own battle invitations without permission grants or a LuckPerms lookup. Progression, level caps, invitation owner/trainer matching, expiry, distance and native battle eligibility remain enforced. Administrative commands remain protected. Includes the recent compact medal case, next-medal guidance, owner-bound reward references, searchable completion and 27 additional named NPC skins with classic/slim arm models (33 total). Existing appearance indices and league identities are preserved. Client/server NPC protocol npc9.

## Español

Los jugadores pueden iniciar desafíos y aceptar/rechazar sus invitaciones sin permisos de LuckPerms. Se mantienen progresión, level cap, distancia, caducidad y titularidad de la invitación. La administración sigue protegida. Incluye medallero compacto, indicación de siguiente medalla, referencias personales de premios y 27 skins adicionales con brazos clásicos/delgados.

## Installation / Instalación

Minecraft 1.21.1 · NeoForge · Java 21. Install the same mod version on client and server. Back up your world before upgrading; replace the old JAR instead of keeping both copies.
