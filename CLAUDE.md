# Zian-RCT

Tope de nivel por entrenador, medallas y Liga Rassvet sobre RCT y RCTAPI (NeoForge 1.21.1). Mod id `zianrct`, paquete `com.ianblk.zianrct`, config `zianrct.json`. Tope inicial 10, +10 por líder hasta 100.

## Reglas fijas (detalle en la skill `zian-mods`)

- Responde y escribe commits y PRs en español. Un hallazgo = un commit con su número; un lote = una rama (`fix/lote-x`) = un PR. Nunca se toca `main`.
- No reformatear líneas que no cambias. No subir jars. No subir dependencias fuera de ramas `chore/*`.
- No cambiar formatos de datos guardados sin migración. Los ids de registro son intocables.
- Todo subcomando admin lleva `.requires` explícito (en Youer olvidarlo lo abre a todos). Lo nuevo no depende de plugins: debe funcionar en NeoForge puro.
- Texto nuevo en `es_es`, `en_us` y `es_mx` con las mismas claves; el `es_es` existente no cambia salvo que Ian lo pida (el hook solo avisa).
- Toda función nueva trae su configuración editable dentro del juego (por ahora solo OP).
- No des nada por terminado sin compilar y probar; si no puedes, dilo.
- Pruebas completas con el banco (`D:\Claude\zian\banco`, skill `zian-banco`) antes de pedir prueba o fusión.

## Compilar y probar (Windows)

- `.\gradlew.bat build`. Para gastar menos tokens usa el resumen de la skill `zian-mods` (sección "Cómo gastar pocos tokens").

## Este repo

- Se hizo con otro flujo (ChatGPT) hasta la Fase 6. Revisa el estado real del código antes de asumir.
- Comandos: `/zianrct` (cap get/set/add/remove, progress, reload), `/medals`, `zianrctbattle`.
- Un duelo de raid no cuenta como combate de líder (filtrar por tipo de batalla).
- Recompensas de la Liga Rassvet (`reward/`): `zianrct-rewards.json` formato v3 con premios de ejemplo (`LeagueRewardDefaults`, solo AveCoins, únicos), copias (10), deshacer y registro; sección «Liga Rassvet» en `/zianrct npc`. Plan: `docs/plan/rct-liga-rassvet.md`.
- La tecla M del medallero se quitó: la pantalla se abre solo con `/medallas` (o `/medals`).
