# Liga Rassvet: premios configurables en el juego

Enfoque híbrido: BATTLE_ENDED de RCT (RctBattleMedalListener -> TrainerRewardService.won) + `config/zianrct-rewards.json`.

- [x] 1. Copias (10 últimas), deshacer y registro de cambios para zianrct-rewards.json (acción `undo_reward` con confirmación)
- [x] 2. [ZIAN-AUDIT] también en rechazos (result=REJECTED)
- [x] 3. Formato v3 y premios de ejemplo (LeagueRewardDefaults, solo AveCoins coppercoin, UNIQUE)
- [ ] 4. Sección «Liga Rassvet» en /zianrct npc (modo LEAGUE, protocolo npc11)
- [ ] 5. Pruebas unitarias
